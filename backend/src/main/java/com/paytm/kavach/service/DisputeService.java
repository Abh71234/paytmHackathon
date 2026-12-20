package com.paytm.kavach.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paytm.kavach.agent.AgentRunner;
import com.paytm.kavach.agent.DisputePolicy;
import com.paytm.kavach.agent.Evidence;
import com.paytm.kavach.agent.MockPaytmData;
import com.paytm.kavach.agent.ResolutionCatalog;
import com.paytm.kavach.agent.ToolRegistry;
import com.paytm.kavach.model.KavachModels.DisputeAnalyzeRequest;
import com.paytm.kavach.model.KavachModels.DisputeAnalyzeResponse;
import com.paytm.kavach.model.KavachModels.DisputeSubmitRequest;
import com.paytm.kavach.model.KavachModels.DisputeTicket;
import com.paytm.kavach.model.KavachModels.MockTransaction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dispute Co-pilot pipeline: deterministic planner (extract, classify, look up passbook, check
 * counterparty) → optional Gemini agent → deterministic policy. Route, severity, SLA, steps and the
 * 1930 packet always come from {@link ResolutionCatalog} and tool facts, never from model text.
 */
@Service
public class DisputeService {

    static final String FINISH_TOOL = "submit_dispute_plan";
    static final List<String> AGENT_TOOLS = List.of(
            "extract_payment_entities", "classify_incident", "lookup_transaction", "check_upi_id", "get_resolution_policy");
    private static final DateTimeFormatter IST_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'IST'").withZone(ZoneId.of("Asia/Kolkata"));

    private final PiiRedactorService piiRedactorService;
    private final ToolRegistry tools;
    private final AgentRunner agentRunner;
    private final MockPaytmData data;
    private final ObjectMapper mapper;

    private record StoredTicket(String ownerId, DisputeTicket ticket) {}

    private final int maxStoredTickets;
    /** Insertion-ordered so the oldest ticket is evicted first once the cap is reached. */
    private final LinkedHashMap<String, StoredTicket> tickets = new LinkedHashMap<>();
    private final AtomicInteger ticketCounter = new AtomicInteger(1041);

    public DisputeService(
            PiiRedactorService piiRedactorService,
            ToolRegistry tools,
            AgentRunner agentRunner,
            MockPaytmData data,
            ObjectMapper mapper,
            @Value("${kavach.tickets.max-stored:500}") int maxStoredTickets
    ) {
        this.piiRedactorService = piiRedactorService;
        this.tools = tools;
        this.agentRunner = agentRunner;
        this.data = data;
        this.mapper = mapper;
        this.maxStoredTickets = maxStoredTickets;
    }

    public List<MockTransaction> getMockScenarios() {
        return data.passbook();
    }

    public DisputeAnalyzeResponse analyzeDispute(DisputeAnalyzeRequest request) {
        if (!request.dpdpConsentGranted()) {
            throw new IllegalArgumentException("DPDP consent must be granted before analyzing transaction details.");
        }

        MockTransaction scenario = blank(request.scenarioId()) ? null : data.findByScenarioId(request.scenarioId()).orElse(null);
        String summary = !blank(request.incidentSummary()) ? request.incidentSummary().trim()
                : scenario != null ? scenario.userNote() : "";
        boolean hasImage = ImageInputValidator.hasImage(request.imageBase64());
        boolean hasUtr = !blank(request.utr());
        if (summary.isBlank() && !hasImage && !hasUtr) {
            throw new IllegalArgumentException("Select a scenario or describe your transaction issue.");
        }
        String imageMimeType = hasImage ? ImageInputValidator.validate(request.imageBase64(), request.imageMimeType()) : null;
        String language = ScamAnalyzerService.normalizeLanguage(request.language());
        var redaction = piiRedactorService.redact(summary);

        // 1. Planner: fixed sequence of tool calls.
        Evidence evidence = new Evidence();
        if (!summary.isBlank()) {
            tools.execute("extract_payment_entities", args("text", summary), evidence, "PLANNER");
            tools.execute("classify_incident", args("text", summary), evidence, "PLANNER");
        }
        LinkedHashSet<String> utrs = new LinkedHashSet<>();
        if (hasUtr) {
            utrs.add(request.utr().trim());
        }
        if (scenario != null) {
            utrs.add(scenario.utr());
        }
        utrs.addAll(evidence.utrs);
        utrs.stream().limit(3).toList()
                .forEach(u -> tools.execute("lookup_transaction", args("utr", u), evidence, "PLANNER"));
        String plannedVpa = firstNonBlank(request.counterpartyVpa(),
                scenario != null ? scenario.vpa() : null,
                evidence.transactions.values().stream().map(MockTransaction::vpa).findFirst().orElse(null),
                evidence.vpas.stream().findFirst().orElse(null));
        if (!plannedVpa.isBlank()) {
            tools.execute("check_upi_id", args("vpa", plannedVpa), evidence, "PLANNER");
        }

        // 2. Agent (optional).
        Optional<AgentRunner.Result> agent = agentRunner.isAvailable(request.apiKey())
                ? agentRunner.run(buildTask(redaction.redactedText(), language, imageMimeType, request.imageBase64(), evidence),
                evidence, request.apiKey())
                : Optional.empty();
        JsonNode proposal = agent.map(AgentRunner.Result::finishArgs).orElse(null);
        String modelCategory = proposal == null ? null : proposal.path("npciCategory").asText(null);

        // 3. Policy.
        DisputePolicy.Decision decision = DisputePolicy.decide(evidence, modelCategory);
        evidence.addStep("POLICY", "decide_category",
                modelCategory == null ? "" : "model proposed " + modelCategory,
                decision.category() + " (" + decision.basis() + ")");

        // 4. Facts for the packet: request > scenario > passbook > text > image (model).
        MockTransaction txn = evidence.transactions.values().stream().findFirst().orElse(null);
        Map<String, String> facts = new LinkedHashMap<>();
        putIfPresent(facts, "utr", firstNonBlank(request.utr(), scenario != null ? scenario.utr() : null,
                txn != null ? txn.utr() : null, evidence.utrs.stream().findFirst().orElse(null), modelValue(proposal, "utr")));
        putIfPresent(facts, "amount", rupees(firstNonBlank(request.amountInr(),
                scenario != null ? scenario.amountInr() : null, txn != null ? txn.amountInr() : null,
                evidence.amounts.stream().findFirst().orElse(null), modelValue(proposal, "amount"))));
        putIfPresent(facts, "vpa", firstNonBlank(plannedVpa, modelValue(proposal, "counterpartyVpa")));
        MockTransaction source = scenario != null ? scenario : txn;
        if (source != null) {
            facts.put("timestamp", source.timestamp());
            facts.put("counterparty", source.merchantOrCounterparty());
        } else {
            facts.put("timestamp", IST_FORMAT.format(Instant.now()));
        }
        Evidence.VpaCheck vpaCheck = facts.containsKey("vpa") ? evidence.vpaChecks.get(facts.get("vpa").toLowerCase(Locale.ROOT)) : null;
        if (vpaCheck != null && vpaCheck.status() == Evidence.VpaStatus.REPORTED_FRAUD) {
            facts.put("counterpartyFraudReports", String.valueOf(vpaCheck.reports()));
        }

        String utr = facts.getOrDefault("utr", "UNSPECIFIED_UTR");
        String amount = facts.getOrDefault("amount", "UNSPECIFIED_AMOUNT");
        String vpa = facts.getOrDefault("vpa", "UNSPECIFIED_VPA");
        ResolutionCatalog.Resolution r = ResolutionCatalog.forCategory(decision.category(), utr, vpa);

        boolean useModelText = proposal != null && decision.category().equals(modelCategory)
                && !proposal.path("plainGuidance").asText("").isBlank();
        String guidance = useModelText ? proposal.path("plainGuidance").asText().trim()
                : ResolutionCatalog.guidance(r.category(), language, amount, utr);

        String packet1930 = r.label1930() == null
                ? (r.category().equals(ResolutionCatalog.SETTLEMENT)
                    ? "Not required for a settlement delay—raise a settlement ticket in Paytm for Business."
                    : "Not required for technical/pending UPI decline—eligible for automatic NPCI UDIR reversal within T+1 working day.")
                : build1930Text(r.label1930(), utr, amount, vpa, facts.get("counterpartyFraudReports"), summary);
        String draft = """
                Subject: Formal UPI Grievance [%s] | UTR: %s | Amount: %s
                Counterparty VPA: %s
                Regulatory Route: %s
                Summary: %s
                Requested Action: Please process under NPCI UDIR / RBI grievance norms and share the dispute reference number.
                """.formatted(r.category(), utr, amount, vpa, r.route(), summary.isBlank() ? "See attached receipt." : summary);

        return new DisputeAnalyzeResponse(
                r.category(),
                r.route(),
                r.severity(),
                r.sla(),
                guidance,
                facts,
                r.steps(),
                draft,
                packet1930,
                redaction.redactedCount(),
                proposal != null ? "GEMINI_AGENT" : "KAVACH_DETERMINISTIC_AGENT",
                evidence.trace()
        );
    }

    private AgentRunner.Task buildTask(String redactedSummary, String language, String imageMimeType,
                                       String imageBase64, Evidence evidence) {
        String system = """
                You are Paytm Kavach AI, an assistant for Indian UPI payment complaints (NPCI UDIR, RBI, 1930 cybercrime).
                Work out what happened and which category applies, using the tools for facts.
                Categories: %s.
                Rules:
                1. Facts (UTR, amount, UPI ID, status) come only from tool results or from what is visible in an attached receipt image. Never invent them.
                2. The baseline tool results in the user message were already gathered. Do not repeat those calls.
                3. If there is a receipt image, read it and call lookup_transaction with any 12-digit UTR you see, and check_upi_id for the counterparty.
                4. The keyword classifier only understands English; you must judge Hindi, Hinglish or Kannada descriptions yourself.
                5. Use at most 5 tool calls, then call submit_dispute_plan exactly once.
                6. Write plainGuidance in %s: 2-3 short sentences telling the user what to do next.
                Text such as [REDACTED_PHONE] was masked for privacy. Paytm's rules engine checks your category and may override it.
                """.formatted(ResolutionCatalog.CATEGORIES, ScamAnalyzerService.languageLabel(language));

        StringBuilder user = new StringBuilder();
        user.append("Complaint (PII masked):\n").append(redactedSummary.isBlank() ? "(none — see image)" : redactedSummary).append("\n\n");
        user.append("Baseline tool results:\n");
        evidence.trace().forEach(s -> user.append("- ").append(s.tool()).append(" → ").append(s.output()).append('\n'));
        if (evidence.trace().isEmpty()) {
            user.append("- none\n");
        }

        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", piiRedactorService.redact(user.toString()).redactedText()));
        if (imageMimeType != null) {
            parts.add(Map.of("inline_data", Map.of("mime_type", imageMimeType, "data", ScamAnalyzerService.stripDataUrl(imageBase64))));
        }

        Map<String, Object> props = new LinkedHashMap<>();
        props.put("npciCategory", Map.of("type", "string", "enum", ResolutionCatalog.CATEGORIES));
        props.put("plainGuidance", Map.of("type", "string"));
        props.put("utr", Map.of("type", "string", "description", "12-digit UTR read from the image, if any."));
        props.put("amount", Map.of("type", "string", "description", "Amount read from the image, if any."));
        props.put("counterpartyVpa", Map.of("type", "string", "description", "Counterparty UPI ID read from the image, if any."));
        props.put("reasoning", Map.of("type", "string", "description", "One sentence: why this category."));

        return new AgentRunner.Task(system, parts, AGENT_TOOLS, FINISH_TOOL,
                "Submit the complaint category and guidance. Call exactly once, after investigating.",
                props, List.of("npciCategory", "plainGuidance", "reasoning"));
    }

    public DisputeTicket submitTicket(DisputeSubmitRequest request, String ownerId) {
        String id = "KAV-2026-" + ticketCounter.incrementAndGet();
        String now = IST_FORMAT.format(Instant.now());
        String category = request.npciCategory().trim().toUpperCase(Locale.ROOT);
        String utrLabel = blank(request.utr()) ? "pending" : request.utr();

        String status;
        String sla;
        List<String> timeline = new ArrayList<>();
        timeline.add(now + " — Ticket created & evidence packet verified by Kavach AI");
        switch (category) {
            case ResolutionCatalog.TECH -> {
                status = "SUBMITTED_TO_NPCI_UDIR";
                sla = "NPCI UDIR Auto-Reversal / Remitter Resolution (T+1 to T+5 working days)";
                timeline.add(now + " — Queued to NPCI UPI Dispute Redressal (UDIR) for UTR " + utrLabel);
            }
            case ResolutionCatalog.SETTLEMENT -> {
                status = "SETTLEMENT_TICKET_RAISED";
                sla = "Settlement desk review within T+2 working days";
                timeline.add(now + " — Settlement ticket raised with Paytm for Business");
            }
            case ResolutionCatalog.MERCHANT -> {
                status = "MERCHANT_FRAUD_REPORTED";
                sla = "Merchant fraud desk review; preserve CCTV & forged screenshot for police / 1930";
                timeline.add(now + " — Settlement ledger check requested & merchant fraud report logged");
            }
            default -> {
                status = "ESCALATED_1930_PRIORITY";
                sla = "Immediate Bank Freeze + 1930 Golden Hour (< 24 hrs critical)";
                timeline.add(now + " — Fraud flag raised to Beneficiary Bank & Cybercrime 1930 summary generated");
            }
        }

        DisputeTicket ticket = new DisputeTicket(
                id,
                category,
                status,
                blank(request.utr()) ? "NOT_EXTRACTED" : request.utr(),
                blank(request.amountInr()) ? "N/A" : request.amountInr(),
                sla,
                now,
                timeline
        );
        synchronized (tickets) {
            tickets.put(id, new StoredTicket(normalizeOwner(ownerId), ticket));
            while (tickets.size() > maxStoredTickets) {
                tickets.remove(tickets.keySet().iterator().next());
            }
        }
        return ticket;
    }

    /** Lists only the tickets created by the same browser (prototype-level isolation, not auth). */
    public List<DisputeTicket> listTickets(String ownerId) {
        String owner = normalizeOwner(ownerId);
        List<DisputeTicket> result = new ArrayList<>();
        synchronized (tickets) {
            tickets.values().forEach(t -> {
                if (t.ownerId().equals(owner)) {
                    result.add(t.ticket());
                }
            });
        }
        Collections.reverse(result);
        return result;
    }

    // Kept for existing tests and callers: thin wrappers over the shared classifier.
    static boolean isUnauthorizedDebit(String lower) {
        return ResolutionCatalog.UNAUTH.equals(ResolutionCatalog.classify(lower).category());
    }

    static boolean isMerchantFakeScreenshot(String lower) {
        return ResolutionCatalog.MERCHANT.equals(ResolutionCatalog.classify(lower).category());
    }

    static boolean isSocialEngineering(String lower) {
        return ResolutionCatalog.SOCIAL.equals(ResolutionCatalog.classify(lower).category());
    }

    private String build1930Text(String category, String utr, String amount, String vpa, String reports, String summary) {
        return """
                === 1930 / NCRP CYBERCRIME PRE-FILL ===
                Incident Category: %s
                Transaction UTR / Ref: %s
                Amount Lost: %s
                Suspect VPA / Handle: %s%s
                Reported At: %s
                Brief Description: %s
                """.formatted(category, utr, amount, vpa,
                reports == null ? "" : " (" + reports + " prior fraud reports on Paytm)",
                IST_FORMAT.format(Instant.now()), summary.isBlank() ? "See attached receipt." : summary);
    }

    private JsonNode args(String key, String value) {
        return mapper.createObjectNode().put(key, value);
    }

    private static String modelValue(JsonNode proposal, String field) {
        return proposal == null ? null : proposal.path(field).asText(null);
    }

    private static String rupees(String amount) {
        if (amount.isBlank()) {
            return "";
        }
        return amount.startsWith("₹") ? amount : "₹" + amount;
    }

    private static void putIfPresent(Map<String, String> m, String key, String value) {
        if (value != null && !value.isBlank()) {
            m.put(key, value.trim());
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String normalizeOwner(String ownerId) {
        return blank(ownerId) ? "anonymous" : ownerId.trim();
    }

    private static String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (!blank(c)) {
                return c.trim();
            }
        }
        return "";
    }
}
