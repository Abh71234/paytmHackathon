package com.paytm.kavach.agent;

import com.paytm.kavach.model.KavachModels.MockTransaction;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Stand-in for Paytm's internal systems (passbook, fraud-report registry, verified-merchant
 * directory). All data is fictional. In production each method would call a real service;
 * the tools above it would not change.
 */
@Component
public class MockPaytmData {

    public record FraudReport(int reports, String reason) {}

    private final List<MockTransaction> passbook = List.of(
            new MockTransaction(
                    "TXN-TECH-001", "Debited but Merchant Didn't Receive", "Shree Ganesh Kirana Store",
                    "paytmqr28100505@paytm", "1,450.00", "635129847102", "16 Dec 2026, 01:12 PM",
                    "PENDING_OR_DEBITED", "NPCI_UDIR_TECH_DECLINE",
                    "Money deducted from my SBI account via Paytm UPI, but merchant Soundbox did not announce and his app shows unpaid."),
            new MockTransaction(
                    "TXN-SCAM-002", "Fake OLX / Refund Collect Scam", "Ramesh Buyer (Impersonator)",
                    "refunddesk99@okaxis", "9,500.00", "635120048891", "16 Dec 2026, 11:40 AM",
                    "SUCCESS_FRAUD_REPORTED", "SOCIAL_ENGINEERING_1930",
                    "Caller asked me to scan QR / enter UPI PIN saying I will receive Rs 9,500 for sofa sale, instead money got debited from my bank."),
            new MockTransaction(
                    "TXN-MERC-003", "Merchant Received Fake Payment Screenshot", "Walk-in Customer (Disputed)",
                    "unknown.sender@ybl", "3,200.00", "635199110022", "16 Dec 2026, 12:35 PM",
                    "NOT_IN_SETTLEMENT", "MERCHANT_FAKE_SCREENSHOT",
                    "Customer showed a Paytm 'Paid Successfully' screenshot and left the shop, but no entry is visible in my Paytm for Business settlement or Soundbox."),
            new MockTransaction(
                    "TXN-UNAUTH-004", "Unauthorized Debit After APK / Screen Share", "Unknown Beneficiary",
                    "fastpay.payout@icici", "18,000.00", "635188451239", "16 Dec 2026, 10:05 AM",
                    "UNAUTHORIZED_DEBIT", "UNAUTHORIZED_FRAUD_1930",
                    "Installed a courier tracking APK from WhatsApp and ₹18,000 got debited without my consent.")
    );

    private final Map<String, FraudReport> fraudRegistry = Map.of(
            "refunddesk99@okaxis", new FraudReport(37, "Refund / OLX collect-request scam"),
            "fastpay.payout@icici", new FraudReport(12, "Mule account receiving remote-access fraud proceeds"),
            "kyc.update.help@ybl", new FraudReport(9, "Fake KYC-update helpline"),
            "prize.claim.desk@axl", new FraudReport(21, "Lottery / prize advance-fee scam")
    );

    private final Map<String, String> verifiedMerchants = Map.of(
            "paytmqr28100505@paytm", "Shree Ganesh Kirana",
            "sharmamedicals@paytm", "Sharma Medicals"
    );

    /** Registered domains treated as official. Subdomains of these are official too. */
    private final Set<String> officialDomains = Set.of(
            "paytm.com", "paytm.in", "paytmbank.com", "paytmmoney.com", "npci.org.in", "rbi.org.in",
            "cybercrime.gov.in", "onlinesbi.sbi", "sbi.co.in", "hdfcbank.com", "icicibank.com", "axisbank.com");

    public List<MockTransaction> passbook() {
        return passbook;
    }

    public Optional<MockTransaction> findByScenarioId(String id) {
        return passbook.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    public Optional<MockTransaction> findByUtr(String utr) {
        return passbook.stream().filter(t -> t.utr().equals(utr)).findFirst();
    }

    public Optional<FraudReport> fraudReport(String vpa) {
        return Optional.ofNullable(fraudRegistry.get(vpa.toLowerCase(Locale.ROOT)));
    }

    public Optional<String> verifiedMerchantName(String vpa) {
        return Optional.ofNullable(verifiedMerchants.get(vpa.toLowerCase(Locale.ROOT)));
    }

    public Set<String> officialDomains() {
        return officialDomains;
    }
}
