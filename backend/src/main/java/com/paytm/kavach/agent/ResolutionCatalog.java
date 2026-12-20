package com.paytm.kavach.agent;

import com.paytm.kavach.model.KavachModels.DisputeStep;
import com.paytm.kavach.service.KeywordMatcher;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Fixed NPCI / RBI / 1930 resolution routes and the keyword incident classifier.
 * Route, severity, SLA and steps for a category always come from here, never from the LLM.
 */
public final class ResolutionCatalog {

    public static final String TECH = "NPCI_UDIR_TECH_DECLINE";
    public static final String SETTLEMENT = "NPCI_SETTLEMENT_DELAY";
    public static final String MERCHANT = "MERCHANT_FAKE_SCREENSHOT";
    public static final String SOCIAL = "SOCIAL_ENGINEERING_1930";
    public static final String UNAUTH = "UNAUTHORIZED_FRAUD_1930";
    public static final String NO_SIGNAL = "NO_SIGNAL";

    public static final List<String> CATEGORIES = List.of(TECH, SETTLEMENT, MERCHANT, SOCIAL, UNAUTH);

    private ResolutionCatalog() {}

    /** label1930 is null when a 1930 report is not needed. */
    public record Resolution(String category, String route, String severity, String sla,
                             List<DisputeStep> steps, String label1930) {}

    public static boolean isCategory(String value) {
        return value != null && CATEGORIES.contains(value);
    }

    public static Resolution forCategory(String category, String utr, String vpa) {
        return switch (category) {
            case UNAUTH -> new Resolution(UNAUTH,
                    "RBI Zero/Limited Liability + National Cybercrime Helpline 1930 + Bank Fraud Desk",
                    "CRITICAL_GOLDEN_HOUR",
                    "Report within Golden Hour (< 24 hrs); RBI mandates bank resolution within 90 days (shadow credit within 10 working days where eligible)",
                    List.of(
                            new DisputeStep(1, "Freeze & Disconnect Immediately", "Uninstall the suspicious APK/remote-access app, switch off mobile data if screen-sharing is active, and freeze UPI via your bank.", "User"),
                            new DisputeStep(2, "Call 1930 / File on cybercrime.gov.in", "Submit the UTR (" + utr + ") immediately so the cyber cell can place a lien on the beneficiary account before funds are withdrawn.", "User + Cyber Cell"),
                            new DisputeStep(3, "Submit Zero-Liability Bank & Paytm Claim", "File the formal unauthorized transaction dispute inside Paytm Help & your remitter bank within 3 days of notification.", "Paytm + Bank")),
                    "Unauthorized Debit / Malware APK");
            case MERCHANT -> new Resolution(MERCHANT,
                    "Paytm for Business Merchant Fraud Desk + Local Police / 1930 Reporting",
                    "HIGH",
                    "Instant ledger reconciliation check; preserve CCTV & forged screenshot for police/1930",
                    List.of(
                            new DisputeStep(1, "Verify Official Settlement Ledger", "Never trust a buyer's phone screenshot alone—check Paytm for Business app 'Payments' tab or Soundbox alert.", "User"),
                            new DisputeStep(2, "Verify UTR Authenticity", "Check if UTR " + utr + " exists in your Paytm Business passbook. Absent UTR confirms a forged/edited screenshot.", "Paytm"),
                            new DisputeStep(3, "Log Fraud Attempt", "Preserve the customer screenshot/CCTV clip and file a merchant fraud report.", "User + Paytm")),
                    "Merchant Fake Payment Screenshot Fraud");
            case SOCIAL -> new Resolution(SOCIAL,
                    "NPCI Fraud Reporting + National Cybercrime Helpline 1930 (Lien Marking)",
                    "CRITICAL_GOLDEN_HOUR",
                    "Report within 1–24 hrs on 1930 for beneficiary bank account freeze; bank response in 5–10 working days",
                    List.of(
                            new DisputeStep(1, "Call 1930 Immediately (Golden Hour)", "Call 1930 or open cybercrime.gov.in with UTR " + utr + " to freeze the recipient's bank balance.", "User"),
                            new DisputeStep(2, "Flag Beneficiary VPA on Paytm", "Report " + vpa + " in Paytm Kavach so NPCI/Paytm risk engines flag the mule handle across the network.", "Paytm"),
                            new DisputeStep(3, "Notify Remitter Bank & Preserve Proof", "Save call logs, WhatsApp chats, and transaction receipt for the cyber acknowledgment number.", "User + Bank")),
                    "UPI Social Engineering / Collect Scam");
            case SETTLEMENT -> new Resolution(SETTLEMENT,
                    "Paytm for Business Settlement Desk + NPCI Settlement Cycle",
                    "STANDARD",
                    "Merchant settlement normally reaches the bank within T+1 working day; raise a settlement ticket if not received after T+2",
                    List.of(
                            new DisputeStep(1, "Check Settlement Report", "Open Paytm for Business → Settlements and confirm the date, amount and status of the pending batch.", "User"),
                            new DisputeStep(2, "Verify Bank Account Details", "Confirm the linked settlement bank account and IFSC are correct and active.", "User"),
                            new DisputeStep(3, "Raise Settlement Ticket", "If the batch is not credited after T+2 working days, raise a settlement ticket with the date and amount.", "Paytm")),
                    null);
            default -> new Resolution(TECH,
                    "NPCI UPI Dispute Redressal (UDIR) + RBI Failed Transaction TAT Framework",
                    "STANDARD",
                    "Auto-reversal within T+1 working day; ₹100/day RBI compensation if delayed beyond T+1; RBI Ombudsman after 30 days",
                    List.of(
                            new DisputeStep(1, "Do Not Retry Payment Immediately", "Avoid paying twice while status is PENDING; wait for T+1 auto-settlement check.", "User"),
                            new DisputeStep(2, "Trigger UDIR Status Check", "Submit UTR " + utr + " to Paytm/NPCI UDIR to fetch real-time beneficiary bank confirmation.", "Paytm + NPCI"),
                            new DisputeStep(3, "Auto-Refund or RBI Ombudsman Escalation", "If neither reversed nor credited after T+1 working day, escalate with bank; after 30 days escalate to RBI CMS Ombudsman.", "Bank + RBI")),
                    null);
        };
    }

    /** Maps a passbook status to the category it implies. */
    public static String categoryForTransactionStatus(String status) {
        return switch (status == null ? "" : status) {
            case "UNAUTHORIZED_DEBIT" -> UNAUTH;
            case "SUCCESS_FRAUD_REPORTED" -> SOCIAL;
            case "NOT_IN_SETTLEMENT" -> MERCHANT;
            case "PENDING_OR_DEBITED", "FAILED" -> TECH;
            default -> NO_SIGNAL;
        };
    }

    // ------------------------------------------------------------ classifier

    private static final String[] UNAUTH_SIGNALS = {".apk", "apk", "screen share", "screen sharing", "screenshare",
            "anydesk", "teamviewer", "quicksupport", "rustdesk", "remote access",
            "without my consent", "without my permission", "unauthorized", "unauthorised",
            "did not authorize", "didn't authorize", "did not authorise", "didn't authorise"};
    private static final String[] SCREENSHOT = {"screenshot", "screen shot"};
    private static final String[] MERCHANT_CONTEXT = {"fake", "edited", "forged", "settlement", "soundbox", "shop",
            "merchant", "paid successfully"};
    private static final String[] SETTLEMENT_WORDS = {"settlement", "settled", "settle"};
    private static final String[] SETTLEMENT_DELAY = {"not credited", "not been credited", "not received", "pending",
            "delayed", "not settled", "not yet", "yet to"};
    private static final String[] SOCIAL_SIGNALS = {"scam", "scammed", "scammer", "fraud", "fraudster", "cheated",
            "olx", "enter upi pin", "upi pin", "scan qr", "scan the qr", "scanned qr", "caller",
            "called me", "impersonat", "fake buyer", "fake seller", "collect request",
            "lottery", "telegram", "task job", "refund desk"};

    /**
     * Keyword classifier. Order matters: the most specific / most urgent category wins.
     * Returns NO_SIGNAL when nothing matches, so the policy can fall back to other evidence.
     */
    public static Evidence.IncidentSignal classify(String text) {
        String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
        List<String> m;
        if (!(m = matches(lower, UNAUTH_SIGNALS)).isEmpty()) {
            return new Evidence.IncidentSignal(UNAUTH, m);
        }
        if (!matches(lower, SCREENSHOT).isEmpty() && !(m = matches(lower, MERCHANT_CONTEXT)).isEmpty()) {
            return new Evidence.IncidentSignal(MERCHANT, m);
        }
        if (!matches(lower, SETTLEMENT_WORDS).isEmpty() && !(m = matches(lower, SETTLEMENT_DELAY)).isEmpty()) {
            return new Evidence.IncidentSignal(SETTLEMENT, m);
        }
        if (!(m = matches(lower, SOCIAL_SIGNALS)).isEmpty()) {
            return new Evidence.IncidentSignal(SOCIAL, m);
        }
        return new Evidence.IncidentSignal(NO_SIGNAL, List.of());
    }

    private static List<String> matches(String lower, String[] words) {
        return java.util.Arrays.stream(words).filter(w -> KeywordMatcher.containsAny(lower, w)).toList();
    }

    // -------------------------------------------------------------- guidance

    private static final Set<String> LANGS = Set.of("en", "hi-en", "hi", "kn");

    public static String guidance(String category, String language, String amount, String utr) {
        String lang = language == null || !LANGS.contains(language) ? "en" : language;
        return switch (lang) {
            case "hi-en" -> switch (category) {
                case UNAUTH -> "Ye unauthorized fraud case hai (" + amount + ", UTR " + utr + "). Turant suspicious app delete karein, bank UPI freeze karein, aur bina der kiye 1930 par report karein taaki scammer ka account freeze ho sake.";
                case MERCHANT -> "Customer ne fake/edited screenshot dikhaya lagta hai. Jab tak Paytm for Business app ya Soundbox mein " + amount + " confirm na dikhe, samaan na dein.";
                case SOCIAL -> "Ye social engineering scam hai (" + amount + "). Golden Hour mein 1930 par UTR " + utr + " ke saath complaint karne se paise freeze hone ke chances sabse zyada hote hain.";
                case SETTLEMENT -> "Ye merchant settlement delay lagta hai (" + amount + "). Settlement aam taur par T+1 working day mein bank mein aa jaata hai; T+2 ke baad bhi na aaye to Paytm for Business mein date aur amount ke saath settlement ticket raise karein.";
                default -> "Ye technical/pending UPI transaction hai (" + amount + ", UTR " + utr + "). RBI rules ke hisaab se T+1 working day mein paisa auto-reverse ho jaata hai—abhi dobara payment na karein.";
            };
            case "hi" -> switch (category) {
                case UNAUTH -> "यह अनधिकृत धोखाधड़ी का मामला है (" + amount + ")। तुरंत संदिग्ध ऐप हटाएं और 1930 पर कॉल करके बैंक खाता फ्रीज करवाएं।";
                case MERCHANT -> "जब तक Paytm for Business ऐप या साउंडबॉक्स में भुगतान न दिखे, स्क्रीनशॉट पर भरोसा न करें।";
                case SOCIAL -> "यह UPI धोखाधड़ी है। कृपया तुरंत UTR " + utr + " के साथ 1930 पर रिपोर्ट करें।";
                case SETTLEMENT -> "यह मर्चेंट सेटलमेंट में देरी का मामला लगता है। आम तौर पर सेटलमेंट T+1 कार्य दिवस में बैंक में आ जाता है; T+2 के बाद भी न आए तो Paytm for Business में टिकट दर्ज करें।";
                default -> "यह तकनीकी UPI समस्या है। RBI नियमों के अनुसार T+1 कार्य दिवस में राशि स्वतः वापस आ जाती है।";
            };
            case "kn" -> switch (category) {
                case UNAUTH -> "ಇದು ಅನಧಿಕೃತ ವಂಚನೆ ಪ್ರಕರಣ (" + amount + "). ತಕ್ಷಣ ಅನುಮಾನಾಸ್ಪದ ಆ್ಯಪ್ ಅಳಿಸಿ ಮತ್ತು 1930 ಗೆ ಕರೆ ಮಾಡಿ.";
                case MERCHANT -> "Paytm Business ಆ್ಯಪ್ ಅಥವಾ ಸೌಂಡ್‌ಬಾಕ್ಸ್‌ನಲ್ಲಿ ದೃಢೀಕರಣ ಕಾಣುವವರೆಗೆ ಸ್ಕ್ರೀನ್‌ಶಾಟ್ ನಂಬಬೇಡಿ.";
                case SOCIAL -> "ಇದು UPI ವಂಚನೆ. ಹಣ ಫ್ರೀಜ್ ಮಾಡಲು ತಕ್ಷಣ UTR " + utr + " ಜೊತೆಗೆ 1930 ಗೆ ದೂರು ನೀಡಿ.";
                case SETTLEMENT -> "ಇದು ವ್ಯಾಪಾರಿ ಸೆಟಲ್‌ಮೆಂಟ್ ವಿಳಂಬದಂತೆ ಕಾಣುತ್ತದೆ. ಸಾಮಾನ್ಯವಾಗಿ T+1 ಕೆಲಸದ ದಿನದೊಳಗೆ ಹಣ ಬ್ಯಾಂಕ್‌ಗೆ ಬರುತ್ತದೆ; T+2 ನಂತರವೂ ಬರದಿದ್ದರೆ Paytm for Business ನಲ್ಲಿ ಟಿಕೆಟ್ ಸಲ್ಲಿಸಿ.";
                default -> "ಇದು ತಾಂತ್ರಿಕ UPI ಸಮಸ್ಯೆ. RBI ನಿಯಮಗಳ ಪ್ರಕಾರ T+1 ಕೆಲಸದ ದಿನದೊಳಗೆ ಹಣ ಮರಳಿ ಬರುತ್ತದೆ.";
            };
            default -> switch (category) {
                case UNAUTH -> "This is an unauthorized debit incident (" + amount + ", UTR " + utr + "). Remove remote/APK apps immediately, freeze UPI with your bank, and file on 1930 within the Golden Hour.";
                case MERCHANT -> "This matches a forged merchant payment screenshot scam. Only release goods once " + amount + " appears inside your Paytm for Business ledger or Soundbox.";
                case SOCIAL -> "This is a UPI social-engineering scam (" + amount + "). Calling 1930 immediately with UTR " + utr + " maximizes the chance of putting a lien on the fraudster's account.";
                case SETTLEMENT -> "This looks like a merchant settlement delay (" + amount + "). Settlements normally reach your bank within T+1 working day; if it has not arrived after T+2, raise a settlement ticket in Paytm for Business with the date and amount.";
                default -> "This is a standard pending/technical UPI decline (" + amount + ", UTR " + utr + "). Under RBI/NPCI UDIR norms, funds auto-reverse within T+1 working day—avoid duplicate payment.";
            };
        };
    }
}
