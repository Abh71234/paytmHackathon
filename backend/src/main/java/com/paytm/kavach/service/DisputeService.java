package com.paytm.kavach.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.model.KavachModels.DisputeAnalyzeRequest;
import com.paytm.kavach.model.KavachModels.DisputeAnalyzeResponse;
import com.paytm.kavach.model.KavachModels.DisputeStep;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DisputeService {

    private static final Pattern UTR_PATTERN = Pattern.compile("\\b\\d{12}\\b");
    private static final Pattern VPA_PATTERN = Pattern.compile("\\b[a-zA-Z0-9._-]{2,}@[a-zA-Z0-9]{2,}\\b");
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("(?:₹|rs\\.?|inr)\\s*([0-9,]+(?:\\.\\d{1,2})?)", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter IST_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'IST'").withZone(ZoneId.of("Asia/Kolkata"));

    private static final Set<String> NPCI_CATEGORIES = Set.of(
            "NPCI_UDIR_TECH_DECLINE", "SOCIAL_ENGINEERING_1930", "UNAUTHORIZED_FRAUD_1930",
            "MERCHANT_FAKE_SCREENSHOT", "NPCI_SETTLEMENT_DELAY");
    private static final Set<String> SEVERITIES = Set.of("CRITICAL_GOLDEN_HOUR", "HIGH", "STANDARD");

    private final PiiRedactorService piiRedactorService;
    private final GeminiClientService geminiClientService;
    private record StoredTicket(String ownerId, DisputeTicket ticket) {}

    private final int maxStoredTickets;
    /** Insertion-ordered so the oldest ticket is evicted first once the cap is reached. */
    private final LinkedHashMap<String, StoredTicket> tickets = new LinkedHashMap<>();
    private final AtomicInteger ticketCounter = new AtomicInteger(1041);

    private final List<MockTransaction> mockScenarios = List.of(
            new MockTransaction(
                    "TXN-TECH-001",
                    "Debited but Merchant Didn't Receive",
                    "Shree Ganesh Kirana Store",
                    "paytmqr28100505@paytm",
                    "1,450.00",
                    "635129847102",
                    "16 Dec 2026, 01:12 PM",
                    "PENDING_OR_DEBITED",
                    "NPCI_UDIR_TECH_DECLINE",
                    "Money deducted from my SBI account via Paytm UPI, but merchant Soundbox did not announce and his app shows unpaid."
            ),
            new MockTransaction(
                    "TXN-SCAM-002",
                    "Fake OLX / Refund Collect Scam",
                    "Ramesh Buyer (Impersonator)",
                    "refunddesk99@okaxis",
                    "9,500.00",
                    "635120048891",
                    "16 Dec 2026, 11:40 AM",
                    "SUCCESS_FRAUD_REPORTED",
                    "SOCIAL_ENGINEERING_1930",
                    "Caller asked me to scan QR / enter UPI PIN saying I will receive Rs 9,500 for sofa sale, instead money got debited from my bank."
            ),
            new MockTransaction(
                    "TXN-MERC-003",
                    "Merchant Received Fake Payment Screenshot",
                    "Walk-in Customer (Disputed)",
                    "unknown.sender@ybl",
                    "3,200.00",
                    "635199110022",
                    "16 Dec 2026, 12:35 PM",
                    "NOT_IN_SETTLEMENT",
                    "MERCHANT_FAKE_SCREENSHOT",
                    "Customer showed a Paytm 'Paid Successfully' screenshot and left the shop, but no entry is visible in my Paytm for Business settlement or Soundbox."
            ),
            new MockTransaction(
                    "TXN-UNAUTH-004",
                    "Unauthorized Debit After APK / Screen Share",
                    "Unknown Beneficiary",
                    "fastpay.payout@icici",
                    "18,000.00",
                    "635188451239",
                    "16 Dec 2026, 10:05 AM",
                    "UNAUTHORIZED_DEBIT",
                    "UNAUTHORIZED_FRAUD_1930",
                    "Installed a courier tracking APK from WhatsApp and ₹18,000 got debited without my consent."
            )
    );

    public DisputeService(
            PiiRedactorService piiRedactorService,
            GeminiClientService geminiClientService,
            @Value("${kavach.tickets.max-stored:500}") int maxStoredTickets
    ) {
        this.piiRedactorService = piiRedactorService;
        this.geminiClientService = geminiClientService;
        this.maxStoredTickets = maxStoredTickets;
    }

    public List<MockTransaction> getMockScenarios() {
        return mockScenarios;
    }

    public DisputeAnalyzeResponse analyzeDispute(DisputeAnalyzeRequest request) {
        if (!request.dpdpConsentGranted()) {
            throw new IllegalArgumentException("DPDP consent must be granted before analyzing transaction details.");
        }

        String summary = resolveSummary(request);
        boolean hasImage = ImageInputValidator.hasImage(request.imageBase64());
        if (summary.isBlank() && !hasImage) {
            throw new IllegalArgumentException("Select a scenario or describe your transaction issue.");
        }
        String imageMimeType = hasImage ? ImageInputValidator.validate(request.imageBase64(), request.imageMimeType()) : null;

        var redaction = piiRedactorService.redact(summary);
        Map<String, String> evidence = extractEvidence(request, summary);

        String lang = request.language() == null ? "en" : request.language().trim().toLowerCase(Locale.ROOT);
        Optional<JsonNode> geminiJson = tryGeminiDisputeAnalysis(request, imageMimeType, redaction.redactedText(), evidence, lang);
        if (geminiJson.isPresent()) {
            return mapGeminiDispute(geminiJson.get(), evidence, redaction.redactedCount());
        }

        return buildDeterministicDispute(request, summary, evidence, lang, redaction.redactedCount());
    }

    public DisputeTicket submitTicket(DisputeSubmitRequest request, String ownerId) {
        String id = "KAV-2026-" + ticketCounter.incrementAndGet();
        String now = IST_FORMAT.format(Instant.now());
        String category = request.npciCategory().trim().toUpperCase(Locale.ROOT);
        String utrLabel = request.utr() == null || request.utr().isBlank() ? "pending" : request.utr();

        String status;
        String sla;
        List<String> timeline = new ArrayList<>();
        timeline.add(now + " — Ticket created & evidence packet verified by Kavach AI");
        switch (category) {
            case "NPCI_UDIR_TECH_DECLINE", "NPCI_SETTLEMENT_DELAY" -> {
                status = "SUBMITTED_TO_NPCI_UDIR";
                sla = "NPCI UDIR Auto-Reversal / Remitter Resolution (T+1 to T+5 working days)";
                timeline.add(now + " — Queued to NPCI UPI Dispute Redressal (UDIR) for UTR " + utrLabel);
            }
            case "MERCHANT_FAKE_SCREENSHOT" -> {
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
                request.utr() == null || request.utr().isBlank() ? "NOT_EXTRACTED" : request.utr(),
                request.amountInr() == null || request.amountInr().isBlank() ? "N/A" : request.amountInr(),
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

    private static String normalizeOwner(String ownerId) {
        return ownerId == null || ownerId.isBlank() ? "anonymous" : ownerId.trim();
    }

    private Optional<JsonNode> tryGeminiDisputeAnalysis(
            DisputeAnalyzeRequest request,
            String imageMimeType,
            String redactedSummary,
            Map<String, String> evidence,
            String lang
    ) {
        String langLabel = switch (lang) {
            case "hi-en" -> "natural Hinglish";
            case "hi" -> "simple Hindi";
            case "kn" -> "simple Kannada";
            default -> "plain English";
        };

        String prompt = """
                You are Paytm Kavach AI, an Indian NPCI UPI & RBI ODR/Ombudsman dispute assistant.
                Classify the transaction problem and produce an actionable resolution packet in %s.
                Respond in strict JSON with these exact keys:
                {
                  "npciCategory": "NPCI_UDIR_TECH_DECLINE" | "SOCIAL_ENGINEERING_1930" | "UNAUTHORIZED_FRAUD_1930" | "MERCHANT_FAKE_SCREENSHOT" | "NPCI_SETTLEMENT_DELAY",
                  "regulatoryRoute": short string citing NPCI UDIR / RBI TAT / 1930 / RBI Ombudsman as appropriate,
                  "severity": "CRITICAL_GOLDEN_HOUR" | "HIGH" | "STANDARD",
                  "slaTimeline": concise RBI/NPCI resolution timeline,
                  "plainGuidance": clear 2-3 sentence guidance in %s,
                  "guidedSteps": [{"stepNumber": 1, "title": "...", "detail": "...", "owner": "User | Paytm | Bank/NPCI"}],
                  "npciDisputeDraft": formal short complaint paragraph with UTR/Amount/VPA ready for Paytm/Bank dispute form,
                  "cyber1930Summary": structured incident text ready for helpline 1930 / cybercrime.gov.in (or "Not required for technical decline—auto-reversal applies")
                }
                Pre-extracted evidence: %s
                Incident summary: %s
                """.formatted(langLabel, langLabel, evidence, redactedSummary);

        return geminiClientService.generateJson(
                prompt,
                request.imageBase64(),
                imageMimeType,
                request.apiKey()
        );
    }

    private DisputeAnalyzeResponse mapGeminiDispute(
            JsonNode json,
            Map<String, String> evidence,
            int piiRedactedCount
    ) {
        List<DisputeStep> steps = new ArrayList<>();
        json.path("guidedSteps").forEach(node -> steps.add(new DisputeStep(
                node.path("stepNumber").asInt(steps.size() + 1),
                node.path("title").asText("Action Step"),
                node.path("detail").asText(""),
                node.path("owner").asText("User")
        )));

        return new DisputeAnalyzeResponse(
                oneOf(json.path("npciCategory").asText(""), NPCI_CATEGORIES, "NPCI_UDIR_TECH_DECLINE"),
                json.path("regulatoryRoute").asText("NPCI UDIR / RBI Digital Payment Grievance"),
                oneOf(json.path("severity").asText(""), SEVERITIES, "HIGH"),
                json.path("slaTimeline").asText("T+1 to T+5 working days"),
                json.path("plainGuidance").asText("Follow the guided checklist below."),
                evidence,
                steps,
                json.path("npciDisputeDraft").asText(""),
                json.path("cyber1930Summary").asText(""),
                piiRedactedCount,
                "GEMINI_DISPUTE_COPILOT"
        );
    }

    private DisputeAnalyzeResponse buildDeterministicDispute(
            DisputeAnalyzeRequest request,
            String summary,
            Map<String, String> evidence,
            String lang,
            int piiRedactedCount
    ) {
        String lower = summary.toLowerCase(Locale.ROOT);
        String utr = evidence.getOrDefault("utr", "UNSPECIFIED_UTR");
        String amount = evidence.getOrDefault("amount", "UNSPECIFIED_AMOUNT");
        String vpa = evidence.getOrDefault("vpa", "UNSPECIFIED_VPA");

        String npciCategory;
        String regulatoryRoute;
        String severity;
        String slaTimeline;
        String plainGuidance;
        List<DisputeStep> steps;
        String cyber1930;

        if (isUnauthorizedDebit(lower)) {
            npciCategory = "UNAUTHORIZED_FRAUD_1930";
            regulatoryRoute = "RBI Zero/Limited Liability + National Cybercrime Helpline 1930 + Bank Fraud Desk";
            severity = "CRITICAL_GOLDEN_HOUR";
            slaTimeline = "Report within Golden Hour (< 24 hrs); RBI mandates bank resolution within 90 days (shadow credit within 10 working days where eligible)";
            plainGuidance = localizeGuidance("UNAUTH", lang, amount, utr);
            steps = List.of(
                    new DisputeStep(1, "Freeze & Disconnect Immediately", "Uninstall the suspicious APK/remote-access app, switch off mobile data if screen-sharing is active, and freeze UPI via your bank.", "User"),
                    new DisputeStep(2, "Call 1930 / File on cybercrime.gov.in", "Submit the UTR (" + utr + ") immediately so the cyber cell can place a lien on the beneficiary account before funds are withdrawn.", "User + Cyber Cell"),
                    new DisputeStep(3, "Submit Zero-Liability Bank & Paytm Claim", "File the formal unauthorized transaction dispute inside Paytm Help & your remitter bank within 3 days of notification.", "Paytm + Bank")
            );
            cyber1930 = build1930Text("Unauthorized Debit / Malware APK", utr, amount, vpa, summary);
        } else if (isMerchantFakeScreenshot(lower)) {
            npciCategory = "MERCHANT_FAKE_SCREENSHOT";
            regulatoryRoute = "Paytm for Business Merchant Fraud Desk + Local Police / 1930 Reporting";
            severity = "HIGH";
            slaTimeline = "Instant ledger reconciliation check; preserve CCTV & forged screenshot for police/1930";
            plainGuidance = localizeGuidance("MERCHANT", lang, amount, utr);
            steps = List.of(
                    new DisputeStep(1, "Verify Official Settlement Ledger", "Never trust a buyer's phone screenshot alone—check Paytm for Business app 'Payments' tab or Soundbox alert.", "User"),
                    new DisputeStep(2, "Verify UTR Authenticity", "Check if UTR " + utr + " exists in your Paytm Business passbook. Absent UTR confirms a forged/edited screenshot.", "Paytm"),
                    new DisputeStep(3, "Log Fraud Attempt", "Preserve the customer screenshot/CCTV clip and file a merchant fraud report.", "User + Paytm")
            );
            cyber1930 = build1930Text("Merchant Fake Payment Screenshot Fraud", utr, amount, vpa, summary);
        } else if (isSocialEngineering(lower)) {
            npciCategory = "SOCIAL_ENGINEERING_1930";
            regulatoryRoute = "NPCI Fraud Reporting + National Cybercrime Helpline 1930 (Lien Marking)";
            severity = "CRITICAL_GOLDEN_HOUR";
            slaTimeline = "Report within 1–24 hrs on 1930 for beneficiary bank account freeze; bank response in 5–10 working days";
            plainGuidance = localizeGuidance("SCAM", lang, amount, utr);
            steps = List.of(
                    new DisputeStep(1, "Call 1930 Immediately (Golden Hour)", "Call 1930 or open cybercrime.gov.in with UTR " + utr + " to freeze the recipient's bank balance.", "User"),
                    new DisputeStep(2, "Flag Beneficiary VPA on Paytm", "Report " + vpa + " in Paytm Kavach so NPCI/Paytm risk engines flag the mule handle across the network.", "Paytm"),
                    new DisputeStep(3, "Notify Remitter Bank & Preserve Proof", "Save call logs, WhatsApp chats, and transaction receipt for the cyber acknowledgment number.", "User + Bank")
            );
            cyber1930 = build1930Text("UPI Social Engineering / Collect Scam", utr, amount, vpa, summary);
        } else {
            npciCategory = "NPCI_UDIR_TECH_DECLINE";
            regulatoryRoute = "NPCI UPI Dispute Redressal (UDIR) + RBI Failed Transaction TAT Framework";
            severity = "STANDARD";
            slaTimeline = "Auto-reversal within T+1 working day; ₹100/day RBI compensation if delayed beyond T+1; RBI Ombudsman after 30 days";
            plainGuidance = localizeGuidance("TECH", lang, amount, utr);
            steps = List.of(
                    new DisputeStep(1, "Do Not Retry Payment Immediately", "Avoid paying twice while status is PENDING; wait for T+1 auto-settlement check.", "User"),
                    new DisputeStep(2, "Trigger UDIR Status Check", "Submit UTR " + utr + " to Paytm/NPCI UDIR to fetch real-time beneficiary bank confirmation.", "Paytm + NPCI"),
                    new DisputeStep(3, "Auto-Refund or RBI Ombudsman Escalation", "If neither reversed nor credited after T+1 working day, escalate with bank; after 30 days escalate to RBI CMS Ombudsman.", "Bank + RBI")
            );
            cyber1930 = "Not required for technical/pending UPI decline—eligible for automatic NPCI UDIR reversal within T+1 working day.";
        }

        String draft = """
                Subject: Formal UPI Grievance [%s] | UTR: %s | Amount: %s
                Counterparty VPA: %s
                Regulatory Route: %s
                Summary: %s
                Requested Action: Please process under NPCI UDIR / RBI grievance norms and share the dispute reference number.
                """.formatted(npciCategory, utr, amount, vpa, regulatoryRoute, summary);

        return new DisputeAnalyzeResponse(
                npciCategory,
                regulatoryRoute,
                severity,
                slaTimeline,
                plainGuidance,
                evidence,
                steps,
                draft,
                cyber1930,
                piiRedactedCount,
                "KAVACH_LOCAL_DISPUTE_ENGINE"
        );
    }

    // Order matters: the most specific / most urgent category is checked first. A plain
    // "debited but failed, no refund yet" complaint has none of these signals and falls
    // through to the technical-decline route.
    static boolean isUnauthorizedDebit(String lower) {
        return KeywordMatcher.containsAny(lower, ".apk", "apk", "screen share", "screen sharing", "screenshare",
                "anydesk", "teamviewer", "quicksupport", "rustdesk", "remote access",
                "without my consent", "without my permission", "unauthorized", "unauthorised",
                "did not authorize", "didn't authorize", "did not authorise", "didn't authorise");
    }

    static boolean isMerchantFakeScreenshot(String lower) {
        return KeywordMatcher.containsAny(lower, "screenshot", "screen shot")
                && KeywordMatcher.containsAny(lower, "fake", "edited", "forged", "settlement",
                "soundbox", "shop", "merchant", "paid successfully");
    }

    static boolean isSocialEngineering(String lower) {
        return KeywordMatcher.containsAny(lower, "scam", "scammed", "scammer", "fraud", "fraudster", "cheated",
                "olx", "enter upi pin", "upi pin", "scan qr", "scan the qr", "scanned qr", "caller",
                "called me", "impersonat", "fake buyer", "fake seller", "collect request",
                "lottery", "telegram", "task job", "refund desk");
    }

    private String localizeGuidance(String kind, String lang, String amount, String utr) {
        return switch (lang) {
            case "hi-en" -> switch (kind) {
                case "UNAUTH" -> "Ye unauthorized fraud case hai (" + amount + ", UTR " + utr + "). Turant suspicious app delete karein, bank UPI freeze karein, aur bina der kiye 1930 par report karein taaki scammer ka account freeze ho sake.";
                case "MERCHANT" -> "Customer ne fake/edited screenshot dikhaya lagta hai. Jab tak Paytm for Business app ya Soundbox mein " + amount + " confirm na dikhe, samaan na dein.";
                case "SCAM" -> "Ye social engineering scam hai (" + amount + "). Golden Hour mein 1930 par UTR " + utr + " ke saath complaint karne se paise freeze hone ke chances sabse zyada hote hain.";
                default -> "Ye technical/pending UPI transaction hai (" + amount + ", UTR " + utr + "). RBI rules ke hisaab se T+1 working day mein paisa auto-reverse ho jaata hai—abhi dobara payment na karein.";
            };
            case "hi" -> switch (kind) {
                case "UNAUTH" -> "यह अनधिकृत धोखाधड़ी का मामला है (" + amount + ")। तुरंत संदिग्ध ऐप हटाएं और 1930 पर कॉल करके बैंक खाता फ्रीज करवाएं।";
                case "MERCHANT" -> "जब तक Paytm for Business ऐप या साउंडबॉक्स में भुगतान न दिखे, स्क्रीनशॉट पर भरोसा न करें।";
                case "SCAM" -> "यह UPI धोखाधड़ी है। कृपया तुरंत UTR " + utr + " के साथ 1930 पर रिपोर्ट करें।";
                default -> "यह तकनीकी UPI समस्या है। RBI नियमों के अनुसार T+1 कार्य दिवस में राशि स्वतः वापस आ जाती है।";
            };
            case "kn" -> switch (kind) {
                case "UNAUTH" -> "ಇದು ಅನಧಿಕೃತ ವಂಚನೆ ಪ್ರಕರಣ (" + amount + "). ತಕ್ಷಣ ಅನುಮಾನಾಸ್ಪದ ಆ್ಯಪ್ ಅಳಿಸಿ ಮತ್ತು 1930 ಗೆ ಕರೆ ಮಾಡಿ.";
                case "MERCHANT" -> "Paytm Business ಆ್ಯಪ್ ಅಥವಾ ಸೌಂಡ್‌ಬಾಕ್ಸ್‌ನಲ್ಲಿ ದೃಢೀಕರಣ ಕಾಣುವವರೆಗೆ ಸ್ಕ್ರೀನ್‌ಶಾಟ್ ನಂಬಬೇಡಿ.";
                case "SCAM" -> "ಇದು UPI ವಂಚನೆ. ಹಣ ಫ್ರೀಜ್ ಮಾಡಲು ತಕ್ಷಣ UTR " + utr + " ಜೊತೆಗೆ 1930 ಗೆ ದೂರು ನೀಡಿ.";
                default -> "ಇದು ತಾಂತ್ರಿಕ UPI ಸಮಸ್ಯೆ. RBI ನಿಯಮಗಳ ಪ್ರಕಾರ T+1 ಕೆಲಸದ ದಿನದೊಳಗೆ ಹಣ ಮರಳಿ ಬರುತ್ತದೆ.";
            };
            default -> switch (kind) {
                case "UNAUTH" -> "This is an unauthorized debit incident (" + amount + ", UTR " + utr + "). Remove remote/APK apps immediately, freeze UPI with your bank, and file on 1930 within the Golden Hour.";
                case "MERCHANT" -> "This matches a forged merchant payment screenshot scam. Only release goods once " + amount + " appears inside your Paytm for Business ledger or Soundbox.";
                case "SCAM" -> "This is a UPI social-engineering scam (" + amount + "). Calling 1930 immediately with UTR " + utr + " maximizes the chance of putting a lien on the fraudster's account.";
                default -> "This is a standard pending/technical UPI decline (" + amount + ", UTR " + utr + "). Under RBI/NPCI UDIR norms, funds auto-reverse within T+1 working day—avoid duplicate payment.";
            };
        };
    }

    private String build1930Text(String category, String utr, String amount, String vpa, String summary) {
        return """
                === 1930 / NCRP CYBERCRIME PRE-FILL ===
                Incident Category: %s
                Transaction UTR / Ref: %s
                Amount Lost: %s
                Suspect VPA / Handle: %s
                Reported At: %s
                Brief Description: %s
                """.formatted(category, utr, amount, vpa, IST_FORMAT.format(Instant.now()), summary);
    }

    private String resolveSummary(DisputeAnalyzeRequest request) {
        if (request.incidentSummary() != null && !request.incidentSummary().isBlank()) {
            return request.incidentSummary().trim();
        }
        if (request.scenarioId() != null && !request.scenarioId().isBlank()) {
            return mockScenarios.stream()
                    .filter(s -> s.id().equals(request.scenarioId()))
                    .findFirst()
                    .map(MockTransaction::userNote)
                    .orElse("");
        }
        return "";
    }

    private Map<String, String> extractEvidence(DisputeAnalyzeRequest request, String summary) {
        Map<String, String> evidence = new LinkedHashMap<>();

        MockTransaction matchedScenario = null;
        if (request.scenarioId() != null && !request.scenarioId().isBlank()) {
            matchedScenario = mockScenarios.stream()
                    .filter(s -> s.id().equals(request.scenarioId()))
                    .findFirst()
                    .orElse(null);
        }

        String utr = firstNonBlank(request.utr(),
                matchedScenario != null ? matchedScenario.utr() : null,
                findFirstMatch(UTR_PATTERN, summary));
        if (!utr.isBlank()) {
            evidence.put("utr", utr);
        }

        String amount = firstNonBlank(request.amountInr(),
                matchedScenario != null ? "₹" + matchedScenario.amountInr() : null,
                findAmountMatch(summary));
        if (!amount.isBlank()) {
            evidence.put("amount", amount.startsWith("₹") ? amount : "₹" + amount);
        }

        String vpa = firstNonBlank(request.counterpartyVpa(),
                matchedScenario != null ? matchedScenario.vpa() : null,
                findFirstMatch(VPA_PATTERN, summary));
        if (!vpa.isBlank()) {
            evidence.put("vpa", vpa);
        }

        if (matchedScenario != null) {
            evidence.put("timestamp", matchedScenario.timestamp());
            evidence.put("counterparty", matchedScenario.merchantOrCounterparty());
        } else {
            evidence.put("timestamp", IST_FORMAT.format(Instant.now()));
        }

        return evidence;
    }

    private static String oneOf(String raw, Set<String> allowed, String fallback) {
        String value = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        return allowed.contains(value) ? value : fallback;
    }

    private String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return "";
    }

    private String findFirstMatch(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group() : "";
    }

    private String findAmountMatch(String text) {
        Matcher m = AMOUNT_PATTERN.matcher(text);
        return m.find() ? "₹" + m.group(1) : "";
    }
}
