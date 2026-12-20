package com.paytm.kavach.service;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic + NLP rule engine that analyzes UPI links, QR payloads, SMS/WhatsApp messages,
 * and suspicious payment descriptions when offline or when no external LLM key is supplied.
 */
@Component
public class HeuristicScamEngine {

    private static final Pattern URL_PATTERN = Pattern.compile("(https?://[^\\s]+|upi://pay\\?[^\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VPA_PATTERN = Pattern.compile("\\b[a-zA-Z0-9._-]{2,}@[a-zA-Z0-9]{2,}\\b");
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("(?:₹|rs\\.?|inr)\\s*([0-9,]+(?:\\.\\d{1,2})?)", Pattern.CASE_INSENSITIVE);

    /** Deterministic result of scanning one piece of text for scam patterns. */
    public record PatternScan(int score, String category, List<String> signals, Map<String, String> entities) {

        public String level() {
            return levelForScore(score);
        }
    }

    public static final String NO_SIGNAL = "No Immediate Fraud Signal";

    public static String levelForScore(int score) {
        return score >= 65 ? "HIGH_RISK" : (score >= 35 ? "CAUTION" : "SAFE");
    }

    private static final String[] PIN_TRAP_PHRASES = {
            "enter upi pin", "enter your upi pin", "enter your pin", "pin daalo", "pin enter", "pin to receive",
            "approve to receive", "paise pane", "claim refund", "cashback receive", "scan to receive"};
    private static final String[] RECEIVE_INTENT = {
            "receive", "cashback", "refund", "prize", "milenge", "aa jayenge", "credit"};
    private static final String[] FEAR_TERMS = {
            "kyc", "account block", "account suspended", "pan update", "sim block", "electricity disconnect", "bijli",
            "customs", "digital arrest", "trai", "police case", "cbi", "will be disconnected", "will be blocked",
            "will be suspended", "will be deactivated"};
    private static final String[] CREDENTIAL_TERMS = {"otp", "cvv", "mpin", "card number", "share code"};
    private static final String[] CREDENTIAL_WARNINGS = {"do not share", "don't share", "dont share", "never share", "never ask", "never asks"};
    private static final String[] REWARD_TERMS = {
            "lottery", "winner", "prize", "lucky draw", "part time job", "task complete", "telegram", "double money"};
    private static final String[] CALL_TO_ACTION = {
            "call", "press", "pay", "fee", "send", "click", "download", "contact", "join", "install", "update"};
    private static final Pattern PHONE_NUMBER = Pattern.compile("(?:\\+91[\\s-]?)?\\b[6-9]\\d{9}\\b");

    /**
     * Scans text for scam patterns. Pure function: the same text always gives the same result.
     * Score starts at 10; each rule adds weight; 65+ is HIGH_RISK, 35+ is CAUTION.
     */
    public PatternScan scan(String rawText) {
        String text = rawText == null ? "" : rawText.trim();
        String lower = text.toLowerCase(Locale.ROOT);

        int score = 10;
        List<String> redFlags = new ArrayList<>();
        Map<String, String> entities = new LinkedHashMap<>();
        String category = NO_SIGNAL;

        extractEntities(text, entities);

        if (lower.contains("upi://pay")) {
            UpiFindings upi = analyzeUpiUri(text, entities, redFlags);
            score = Math.max(score, upi.score());
            category = upi.suspicious() ? "Suspicious UPI Collect / QR Payload" : "Standard UPI Payment Request";
        }

        boolean pinTrap = containsAny(lower, PIN_TRAP_PHRASES)
                || (containsAny(lower, "upi pin") && containsAny(lower, RECEIVE_INTENT));
        if (pinTrap) {
            score += 55;
            category = "UPI PIN / Collect Request Trap";
            redFlags.add("Claims you need to enter UPI PIN or approve a request to RECEIVE money (UPI PIN is only ever needed to SEND money).");
        }

        int fearTerms = countMatches(lower, FEAR_TERMS);
        if (fearTerms > 0) {
            score += 48;
            if (isUnclassified(category)) {
                category = "Urgency & Impersonation Phishing";
            }
            redFlags.add("Uses artificial urgency or fear (KYC block, utility cut-off, or authority impersonation) to force quick action.");
        }
        if (fearTerms >= 2) {
            score += 15;
            redFlags.add("Stacks several threats at once (block, suspension, arrest...), a common pressure tactic.");
        }

        if (containsAny(lower, ".apk", "anydesk", "teamviewer", "quicksupport", "rustdesk", "screen share")) {
            score += 55;
            category = "Remote Access / Malware APK Scam";
            redFlags.add("Mentions remote-access apps or APK downloads—scammers use these to read OTPs and drain bank accounts.");
        }

        if (containsAny(lower, "bit.ly", "tinyurl", "rb.gy", "cutt.ly", ".xyz", ".top", ".click", "paytm-kyc", "paytmrefund", "paytm-help")) {
            score += 40;
            if (isUnclassified(category)) {
                category = "Lookalike / Shortened Phishing Link";
            }
            redFlags.add("Contains shortened or lookalike domain outside official paytm.com / paytm.in infrastructure.");
        }

        // A genuine OTP SMS says "do not share"; a scam asks you to share it.
        if (containsAny(lower, CREDENTIAL_TERMS) && !containsAny(lower, CREDENTIAL_WARNINGS)) {
            score += 38;
            redFlags.add("Requests confidential credentials (OTP, MPIN, or CVV) that genuine Paytm or bank support never asks for.");
        }

        boolean reward = containsAny(lower, REWARD_TERMS);
        if (reward) {
            score += 42;
            category = "Advance-Fee / Task Fraud";
            redFlags.add("Promises guaranteed rewards, job payouts, or lottery winnings—classic advance-fee / Telegram task scam pattern.");
        }

        boolean pressure = fearTerms > 0 || reward;
        boolean demandsAction = containsAny(lower, CALL_TO_ACTION) || PHONE_NUMBER.matcher(text).find()
                || entities.containsKey("urlOrUri");
        if (pressure && demandsAction) {
            score += 15;
            redFlags.add("Pairs the threat or reward with an instruction to act now (call a number, click, pay a fee or install).");
        }

        if (isUnclassified(category) && entities.containsKey("vpa")) {
            String vpa = entities.get("vpa").toLowerCase(Locale.ROOT);
            // VPA handles run words together (e.g. "refunddesk99"), so match substrings here.
            if (containsSubstring(vpa, "refund", "cashback", "kyc", "helpline", "support", "customercare")) {
                score += 45;
                category = "Impersonation UPI Handle";
                redFlags.add("UPI handle (" + entities.get("vpa") + ") impersonates customer support/refunds. Official refunds never arrive via manual support VPAs.");
            }
        }

        score = Math.min(99, Math.max(5, score));
        return new PatternScan(score, category, List.copyOf(redFlags), Map.copyOf(new LinkedHashMap<>(entities)));
    }

    /** Localised headline / explanation / next step for a decided risk level. */
    public String headline(String riskLevel, String category, String language) {
        return buildHeadline(riskLevel, category, normalizeLang(language));
    }

    public String explanation(String riskLevel, String category, List<String> redFlags, Map<String, String> entities, String language) {
        List<String> flags = redFlags.isEmpty() ? List.of("Verify the payee before paying.") : redFlags;
        return buildExplanation(riskLevel, category, flags, entities, normalizeLang(language));
    }

    public String recommendedAction(String riskLevel, String language) {
        return buildRecommendedAction(riskLevel, normalizeLang(language));
    }

    private record UpiFindings(int score, boolean suspicious) {}

    private UpiFindings analyzeUpiUri(String text, Map<String, String> entities, List<String> redFlags) {
        int score = 15;
        boolean suspicious = false;
        Matcher m = URL_PATTERN.matcher(text);
        while (m.find()) {
            String candidate = m.group(1);
            if (!candidate.toLowerCase(Locale.ROOT).startsWith("upi://")) {
                continue;
            }
            try {
                URI uri = URI.create(candidate);
                String query = uri.getRawQuery();
                if (query == null) {
                    continue;
                }
                for (String pair : query.split("&")) {
                    String[] kv = pair.split("=", 2);
                    if (kv.length != 2) {
                        continue;
                    }
                    String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
                    String v = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                    switch (k) {
                        case "pa" -> entities.put("vpa", v);
                        case "pn" -> entities.put("payeeName", v);
                        case "am" -> entities.put("amount", "₹" + v);
                        case "tn" -> entities.put("note", v);
                        default -> { }
                    }
                }
                String note = entities.getOrDefault("note", "").toLowerCase(Locale.ROOT);
                String pn = entities.getOrDefault("payeeName", "").toLowerCase(Locale.ROOT);
                if (containsAny(note, "refund", "cashback", "prize", "kyc", "receive")) {
                    score += 55;
                    suspicious = true;
                    redFlags.add("UPI payment URI carries a misleading note ('" + entities.get("note") + "')—scanning it DEBITS your account instead of crediting money.");
                }
                if (containsAny(pn, "support", "helpline", "paytm kyc", "customer care")) {
                    score += 40;
                    suspicious = true;
                    redFlags.add("Payee name ('" + entities.get("payeeName") + "') impersonates official support.");
                }
                if (entities.containsKey("amount")) {
                    score += 10;
                    redFlags.add("QR/Link pre-fills a fixed debit of " + entities.get("amount") + ". Confirm you intend to PAY this amount.");
                }
            } catch (IllegalArgumentException ignored) {
                score += 25;
                suspicious = true;
                redFlags.add("Malformed UPI URI structure detected.");
            }
        }
        return new UpiFindings(score, suspicious);
    }

    private void extractEntities(String text, Map<String, String> entities) {
        Matcher urlMatcher = URL_PATTERN.matcher(text);
        if (urlMatcher.find()) {
            entities.put("urlOrUri", urlMatcher.group(1));
        }
        Matcher vpaMatcher = VPA_PATTERN.matcher(text);
        if (vpaMatcher.find()) {
            entities.put("vpa", vpaMatcher.group());
        }
        Matcher amountMatcher = AMOUNT_PATTERN.matcher(text);
        if (amountMatcher.find()) {
            entities.put("amount", "₹" + amountMatcher.group(1));
        }
    }

    private String buildHeadline(String riskLevel, String category, String lang) {
        return switch (lang) {
            case "hi-en" -> switch (riskLevel) {
                case "HIGH_RISK" -> "Khatra! Ye Fraud / Scam lag raha hai (" + category + ")";
                case "CAUTION" -> "Savdhaan! Payment karne se pehle verify karein";
                default -> "Abhi tak koi bada scam signal nahi mila";
            };
            case "hi" -> switch (riskLevel) {
                case "HIGH_RISK" -> "खतरा! यह संदिग्ध धोखाधड़ी (Scam) है";
                case "CAUTION" -> "सावधान! भुगतान से पहले जांच करें";
                default -> "कोई स्पष्ट धोखाधड़ी संकेत नहीं मिला";
            };
            case "kn" -> switch (riskLevel) {
                case "HIGH_RISK" -> "ಎಚ್ಚರಿಕೆ! ಇದು ವಂಚನೆ (Scam) ಇರಬಹುದು";
                case "CAUTION" -> "ಜಾಗ್ರತೆ! ಹಣ ಕಳುಹಿಸುವ ಮೊದಲು ಪರಿಶೀಲಿಸಿ";
                default -> "ಯಾವುದೇ ತಕ್ಷಣದ ವಂಚನೆ ಸೂಚನೆ ಕಂಡುಬಂದಿಲ್ಲ";
            };
            default -> switch (riskLevel) {
                case "HIGH_RISK" -> "High Scam Risk Detected: " + category;
                case "CAUTION" -> "Proceed with Caution: Verify Before Paying";
                default -> "Low Risk: No Scam Patterns Detected";
            };
        };
    }

    private String buildExplanation(
            String riskLevel,
            String category,
            List<String> redFlags,
            Map<String, String> entities,
            String lang
    ) {
        String payee = entities.getOrDefault("payeeName", entities.getOrDefault("vpa", "unknown sender"));
        return switch (lang) {
            case "hi-en" -> switch (riskLevel) {
                case "HIGH_RISK" -> "Is message/link (" + payee + ") mein " + category + " ke clear signs hain. Yaad rakhein: paise RECEIVE karne ke liye kabhi UPI PIN ya QR scan nahi karna padta. Apna PIN, OTP ya screen share bilkul mat karein.";
                case "CAUTION" -> "Is request ko verify karna zaroori hai. Agar kisi anjaan vyakti ne link ya screenshot bheja hai, toh pehle Paytm Passbook ya official helpline se confirm karein.";
                default -> "Text mein koi known phishing ya PIN-trap pattern nahi mila. Payment karte waqt screen par dikhne wala receiver name zaroor check karein.";
            };
            case "hi" -> switch (riskLevel) {
                case "HIGH_RISK" -> "इस संदेश या लिंक में धोखाधड़ी (" + category + ") के स्पष्ट संकेत हैं। पैसे प्राप्त करने के लिए कभी भी UPI पिन दर्ज नहीं करना होता। अपना PIN या OTP साझा न करें।";
                case "CAUTION" -> "कृपया भुगतान करने से पहले भेजने वाले की पहचान की पुष्टि करें। अनजान लिंक पर क्लिक न करें।";
                default -> "कोई संदिग्ध लिंक या फिशिंग संकेत नहीं मिला। फिर भी भुगतान करते समय प्राप्तकर्ता का नाम जांचें।";
            };
            case "kn" -> switch (riskLevel) {
                case "HIGH_RISK" -> "ಈ ಸಂದೇಶ ಅಥವಾ ಲಿಂಕ್‌ನಲ್ಲಿ ವಂಚನೆಯ (" + category + ") ಲಕ್ಷಣಗಳಿವೆ. ಹಣ ಸ್ವೀಕರಿಸಲು ಎಂದಿಗೂ UPI PIN ನಮೂದಿಸುವ ಅಗತ್ಯವಿಲ್ಲ. PIN ಅಥವಾ OTP ಹಂಚಿಕೊಳ್ಳಬೇಡಿ.";
                case "CAUTION" -> "ಹಣ ಪಾವತಿಸುವ ಮೊದಲು ಸ್ವೀಕರಿಸುವವರ ಹೆಸರನ್ನು ದೃಢೀಕರಿಸಿ. ಅಪರಿಚಿತ ಲಿಂಕ್‌ಗಳನ್ನು ತೆರೆಯಬೇಡಿ.";
                default -> "ಯಾವುದೇ ತಿಳಿದಿರುವ ಫಿಶಿಂಗ್ ಸೂಚನೆ ಕಂಡುಬಂದಿಲ್ಲ. ಪಾವತಿ ಮಾಡುವಾಗ ಸ್ವೀಕರಿಸುವವರ ಹೆಸರನ್ನು ಪರಿಶೀಲಿಸಿ.";
            };
            default -> switch (riskLevel) {
                case "HIGH_RISK" -> "This input (" + payee + ") strongly matches " + category + ". Entering your UPI PIN or scanning a payment QR always DEBITS money—never credits it. Do not click external links or share OTPs.";
                case "CAUTION" -> "Some details require verification (" + redFlags.get(0) + "). Confirm directly inside the Paytm app before authorizing any transfer.";
                default -> "No phishing links, remote-access traps, or UPI collect-scam cues were found. Always double-check the verified merchant name on the UPI PIN screen.";
            };
        };
    }

    private String buildRecommendedAction(String riskLevel, String lang) {
        return switch (lang) {
            case "hi-en" -> switch (riskLevel) {
                case "HIGH_RISK" -> "Pay mat karein. Sender ko block karein aur agar paisa kat gaya hai toh turant Guided Dispute tab se 1930 Cybercrime report file karein.";
                case "CAUTION" -> "Pehle receiver ko call/Passbook se verify karein. Unverified link se payment na karein.";
                default -> "Verified name match hone par hi UPI PIN daalein.";
            };
            case "hi" -> switch (riskLevel) {
                case "HIGH_RISK" -> "भुगतान न करें। यदि पैसे कट गए हैं, तो तुरंत Guided Dispute टैब से 1930 पर रिपोर्ट करें।";
                case "CAUTION" -> "आगे बढ़ने से पहले प्राप्तकर्ता की पुष्टि करें।";
                default -> "नाम सत्यापित होने पर ही भुगतान करें।";
            };
            case "kn" -> switch (riskLevel) {
                case "HIGH_RISK" -> "ಪಾವತಿಸಬೇಡಿ. ಈಗಾಗಲೇ ಹಣ ಕಡಿತವಾಗಿದ್ದರೆ ತಕ್ಷಣ 1930 ಸೈಬರ್ ಸಹಾಯವಾಣಿಗೆ ದೂರು ನೀಡಿ.";
                case "CAUTION" -> "ಮುಂದುವರಿಯುವ ಮೊದಲು ಸ್ವೀಕರಿಸುವವರನ್ನು ಪರಿಶೀಲಿಸಿ.";
                default -> "ಹೆಸರು ಸರಿಯಾಗಿದ್ದರೆ ಮಾತ್ರ ಪಾವತಿಸಿ.";
            };
            default -> switch (riskLevel) {
                case "HIGH_RISK" -> "DO NOT PAY. Block the sender immediately. If money already left your account, switch to 'Fix My Transaction' to file an NPCI dispute & 1930 Cybercrime alert.";
                case "CAUTION" -> "Verify the counterparty independently via your Paytm Passbook before proceeding.";
                default -> "Safe to proceed once you confirm the exact recipient name on the PIN screen.";
            };
        };
    }

    private boolean containsAny(String haystack, String... keywords) {
        return KeywordMatcher.containsAny(haystack, keywords);
    }

    private boolean containsSubstring(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private boolean isUnclassified(String category) {
        return category.equals(NO_SIGNAL) || category.equals("Standard UPI Payment Request");
    }

    private int countMatches(String haystack, String... keywords) {
        int n = 0;
        for (String k : keywords) {
            if (KeywordMatcher.containsAny(haystack, k)) {
                n++;
            }
        }
        return n;
    }

    private String normalizeLang(String language) {
        if (language == null || language.isBlank()) {
            return "en";
        }
        return language.trim().toLowerCase(Locale.ROOT);
    }
}
