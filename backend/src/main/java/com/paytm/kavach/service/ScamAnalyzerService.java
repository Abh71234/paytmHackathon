package com.paytm.kavach.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paytm.kavach.agent.AgentRunner;
import com.paytm.kavach.agent.Evidence;
import com.paytm.kavach.agent.ScamPolicy;
import com.paytm.kavach.agent.ToolRegistry;
import com.paytm.kavach.model.KavachModels.ScamAnalyzeRequest;
import com.paytm.kavach.model.KavachModels.ScamAnalyzeResponse;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Scam Shield pipeline:
 * <ol>
 *   <li><b>Planner</b> (deterministic, always): extract entities, scan patterns, check every UPI ID and link.</li>
 *   <li><b>Agent</b> (only with a Gemini key): the model may call more tools, e.g. on text it reads from a
 *       screenshot, then proposes a verdict and writes the explanation in the user's language.</li>
 *   <li><b>Policy</b> (deterministic, always): decides the final level from the tool evidence; the model can
 *       raise it within limits but never lower it.</li>
 * </ol>
 */
@Service
public class ScamAnalyzerService {

    static final String FINISH_TOOL = "submit_scam_verdict";
    static final List<String> AGENT_TOOLS = List.of(
            "extract_payment_entities", "scan_scam_patterns", "check_upi_id", "check_link");
    private static final int MAX_PLANNED_CHECKS = 5;

    private final PiiRedactorService piiRedactorService;
    private final HeuristicScamEngine heuristicScamEngine;
    private final ToolRegistry tools;
    private final AgentRunner agentRunner;
    private final ObjectMapper mapper;

    public ScamAnalyzerService(
            PiiRedactorService piiRedactorService,
            HeuristicScamEngine heuristicScamEngine,
            ToolRegistry tools,
            AgentRunner agentRunner,
            ObjectMapper mapper
    ) {
        this.piiRedactorService = piiRedactorService;
        this.heuristicScamEngine = heuristicScamEngine;
        this.tools = tools;
        this.agentRunner = agentRunner;
        this.mapper = mapper;
    }

    public ScamAnalyzeResponse analyze(ScamAnalyzeRequest request) {
        if (!request.dpdpConsentGranted()) {
            throw new IllegalArgumentException("DPDP consent must be granted before analyzing payment data.");
        }

        String rawText = request.textContent() == null ? "" : request.textContent().trim();
        boolean hasImage = ImageInputValidator.hasImage(request.imageBase64());
        if (rawText.isBlank() && !hasImage) {
            throw new IllegalArgumentException("Provide a suspicious message, UPI link, QR payload, or screenshot.");
        }
        String imageMimeType = hasImage ? ImageInputValidator.validate(request.imageBase64(), request.imageMimeType()) : null;
        String language = normalizeLanguage(request.language());
        var redaction = piiRedactorService.redact(rawText);

        // 1. Planner: the same text always triggers the same tool calls in the same order.
        Evidence evidence = new Evidence();
        if (!rawText.isBlank()) {
            tools.execute("extract_payment_entities", args("text", rawText), evidence, "PLANNER");
            tools.execute("scan_scam_patterns", args("text", rawText), evidence, "PLANNER");
            evidence.vpas.stream().limit(MAX_PLANNED_CHECKS).toList()
                    .forEach(v -> tools.execute("check_upi_id", args("vpa", v), evidence, "PLANNER"));
            evidence.urls.stream().limit(MAX_PLANNED_CHECKS).toList()
                    .forEach(u -> tools.execute("check_link", args("url", u), evidence, "PLANNER"));
        }

        // 2. Agent (optional).
        Optional<AgentRunner.Result> agent = agentRunner.isAvailable(request.apiKey())
                ? agentRunner.run(buildTask(request, redaction.redactedText(), language, imageMimeType, evidence), evidence, request.apiKey())
                : Optional.empty();
        JsonNode proposal = agent.map(AgentRunner.Result::finishArgs).orElse(null);
        String modelLevel = proposal == null ? null : proposal.path("riskLevel").asText(null);

        // 3. Policy.
        ScamPolicy.Verdict policy = ScamPolicy.decide(evidence);
        ScamPolicy.Verdict verdict;
        if (proposal == null && hasImage && rawText.isBlank()) {
            verdict = new ScamPolicy.Verdict("CAUTION", 52, "Screenshot / QR Uploaded (Offline Mode)",
                    List.of("Screenshot uploaded without a working Gemini key, so the image could not be read. "
                            + "Add a Gemini key in Settings, or paste the message / QR text."), List.of());
        } else {
            verdict = proposal == null ? policy : ScamPolicy.reconcile(policy, modelLevel, hasImage);
        }
        String decisionNote = proposal == null
                ? "evidence score " + policy.score()
                : "evidence " + policy.level() + ", model proposed " + modelLevel
                  + (verdict.level().equals(policy.level()) ? "" : " → raised within limits");
        evidence.addStep("POLICY", "decide_verdict", decisionNote, verdict.level() + " (" + verdict.score() + "/100)");

        // 4. Response. Tool-backed flags come first; model text is used only if it agrees with the final level.
        Map<String, String> entities = entities(evidence, proposal);
        boolean useModelText = proposal != null && verdict.level().equals(modelLevel);
        List<String> redFlags = redFlags(verdict, useModelText ? proposal : null);

        String headline = useModelText ? text(proposal, "headline") : null;
        String explanation = useModelText ? text(proposal, "plainExplanation") : null;
        String action = useModelText ? text(proposal, "recommendedAction") : null;
        if (headline == null || explanation == null || action == null) {
            headline = heuristicScamEngine.headline(verdict.level(), verdict.category(), language);
            explanation = heuristicScamEngine.explanation(verdict.level(), verdict.category(), redFlags, entities, language);
            action = heuristicScamEngine.recommendedAction(verdict.level(), language);
        }

        String mode = proposal != null ? (hasImage ? "GEMINI_AGENT_MULTIMODAL" : "GEMINI_AGENT")
                : hasImage ? "KAVACH_DETERMINISTIC_AGENT (add a Gemini key for screenshot analysis)"
                : "KAVACH_DETERMINISTIC_AGENT";

        return new ScamAnalyzeResponse(
                verdict.level(),
                verdict.score(),
                verdict.category(),
                headline,
                explanation,
                redFlags,
                entities,
                action,
                redaction.redactedCount(),
                redaction.redactedText(),
                mode,
                "DPDP Privacy Shield: " + redaction.redactedCount() + " sensitive PII token(s) masked "
                        + (proposal != null ? "before the AI call." : "locally."),
                evidence.trace()
        );
    }

    private AgentRunner.Task buildTask(ScamAnalyzeRequest request, String redactedText, String language,
                                       String imageMimeType, Evidence evidence) {
        String system = """
                You are Paytm Kavach AI, a UPI fraud investigator for Indian users.
                Decide whether the user's input (message, link, UPI QR payload, UPI ID or screenshot) is a scam, using the tools for facts.
                Rules:
                1. Facts come only from tool results or from what is visible in the attached image. Never invent UPI IDs, links, amounts, report counts or merchant names.
                2. The baseline tool results in the user message were already gathered for the text. Do not repeat those calls.
                3. If there is an image, read it. Run extract_payment_entities and scan_scam_patterns on the text you read, then check_upi_id / check_link for each UPI ID and link you find.
                4. Use at most 6 tool calls, then call submit_scam_verdict exactly once.
                5. riskLevel: HIGH_RISK = clear scam pattern or a tool found fraud evidence; CAUTION = something must be verified first; SAFE = no risk signal.
                6. Write headline, plainExplanation, redFlags and recommendedAction in %s. plainExplanation: 2-3 short sentences for an everyday user.
                Text such as [REDACTED_PHONE] was masked for privacy. Paytm's rules engine checks your verdict and may override it.
                """.formatted(languageLabel(language));

        StringBuilder user = new StringBuilder();
        user.append("Input type: ").append(request.inputType()).append('\n');
        user.append("Input text (PII masked):\n").append(redactedText.isBlank() ? "(none — see image)" : redactedText).append("\n\n");
        user.append("Baseline tool results:\n");
        evidence.trace().forEach(s -> user.append("- ").append(s.tool()).append(" → ").append(s.output()).append('\n'));
        if (evidence.trace().isEmpty()) {
            user.append("- none (no text was provided)\n");
        }

        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", piiRedactorService.redact(user.toString()).redactedText()));
        if (imageMimeType != null) {
            parts.add(Map.of("inline_data", Map.of("mime_type", imageMimeType, "data", stripDataUrl(request.imageBase64()))));
        }

        Map<String, Object> props = new LinkedHashMap<>();
        props.put("riskLevel", Map.of("type", "string", "enum", List.of("HIGH_RISK", "CAUTION", "SAFE")));
        props.put("scamCategory", Map.of("type", "string", "description", "Short category, e.g. 'UPI PIN / Collect Request Trap'."));
        props.put("headline", Map.of("type", "string"));
        props.put("plainExplanation", Map.of("type", "string"));
        props.put("redFlags", Map.of("type", "array", "items", Map.of("type", "string")));
        props.put("recommendedAction", Map.of("type", "string"));
        props.put("entitiesFromImage", Map.of("type", "object", "description", "Only values read from the image.",
                "properties", Map.of(
                        "vpa", Map.of("type", "string"), "url", Map.of("type", "string"),
                        "amount", Map.of("type", "string"), "payeeName", Map.of("type", "string"))));

        return new AgentRunner.Task(system, parts, AGENT_TOOLS, FINISH_TOOL,
                "Submit the final verdict. Call exactly once, after investigating.",
                props, List.of("riskLevel", "scamCategory", "headline", "plainExplanation", "recommendedAction"));
    }

    private Map<String, String> entities(Evidence e, JsonNode proposal) {
        Map<String, String> m = new LinkedHashMap<>();
        e.vpas.stream().findFirst().ifPresent(v -> m.put("vpa", v));
        putIfPresent(m, "payeeName", e.upiPayment.get("payeeName"));
        e.amounts.stream().findFirst().ifPresent(a -> m.put("amount", a));
        putIfPresent(m, "note", e.upiPayment.get("note"));
        e.urls.stream().findFirst().ifPresent(u -> m.put("urlOrUri", u));
        if (proposal != null) {
            JsonNode img = proposal.path("entitiesFromImage");
            m.putIfAbsent("vpa", nonBlank(img.path("vpa").asText("")));
            m.putIfAbsent("urlOrUri", nonBlank(img.path("url").asText("")));
            m.putIfAbsent("amount", nonBlank(img.path("amount").asText("")));
            m.putIfAbsent("payeeName", nonBlank(img.path("payeeName").asText("")));
            m.values().removeIf(v -> v == null);
        }
        return m;
    }

    private static List<String> redFlags(ScamPolicy.Verdict verdict, JsonNode proposal) {
        LinkedHashSet<String> flags = new LinkedHashSet<>(verdict.flags());
        if (proposal != null) {
            int extra = 0;
            for (JsonNode f : proposal.path("redFlags")) {
                if (!f.asText("").isBlank() && extra < 3 && flags.add(f.asText().trim())) {
                    extra++;
                }
            }
        }
        if (flags.isEmpty()) {
            flags.addAll(verdict.notes());
        }
        if (flags.isEmpty()) {
            flags.add("No phishing links, urgency cues, or credential traps detected.");
        }
        return List.copyOf(flags);
    }

    private JsonNode args(String key, String value) {
        return mapper.createObjectNode().put(key, value);
    }

    private static String text(JsonNode node, String field) {
        String v = node.path(field).asText("");
        return v.isBlank() ? null : v.trim();
    }

    private static String nonBlank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static void putIfPresent(Map<String, String> m, String key, String value) {
        if (value != null && !value.isBlank()) {
            m.put(key, value);
        }
    }

    static String stripDataUrl(String base64) {
        int comma = base64.indexOf(',');
        return base64.startsWith("data:") && comma > 0 ? base64.substring(comma + 1).trim() : base64.trim();
    }

    static String normalizeLanguage(String language) {
        String l = language == null ? "" : language.trim().toLowerCase(Locale.ROOT);
        return List.of("en", "hi-en", "hi", "kn").contains(l) ? l : "en";
    }

    static String languageLabel(String language) {
        return switch (language) {
            case "hi-en" -> "natural Hinglish (Roman script Hindi + English)";
            case "hi" -> "simple Hindi (Devanagari)";
            case "kn" -> "simple Kannada";
            default -> "plain English";
        };
    }

    /** The UI only understands these three levels, so never pass through free-form model output. */
    static String normalizeRiskLevel(String raw, int riskScore) {
        String level = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        return switch (level) {
            case "HIGH_RISK", "HIGH", "CRITICAL" -> "HIGH_RISK";
            case "CAUTION", "MEDIUM", "MODERATE" -> "CAUTION";
            case "SAFE", "LOW", "LOW_RISK" -> "SAFE";
            default -> riskScore >= 65 ? "HIGH_RISK" : (riskScore >= 35 ? "CAUTION" : "SAFE");
        };
    }
}
