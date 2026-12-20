package com.paytm.kavach.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.agent.AgentTool;
import com.paytm.kavach.agent.Evidence;
import com.paytm.kavach.agent.Evidence.VpaCheck;
import com.paytm.kavach.agent.Evidence.VpaStatus;
import com.paytm.kavach.agent.MockPaytmData;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class CheckUpiIdTool implements AgentTool {

    private static final String[] IMPERSONATION_WORDS = {"refund", "cashback", "kyc", "helpline", "support", "customercare", "care"};

    private final MockPaytmData data;

    public CheckUpiIdTool(MockPaytmData data) {
        this.data = data;
    }

    @Override
    public String name() {
        return "check_upi_id";
    }

    @Override
    public String description() {
        return "Look up a UPI ID (VPA) in Paytm's fraud-report registry and verified-merchant directory.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("vpa", AgentTool.stringParam("The UPI ID, e.g. name@bank."));
    }

    @Override
    public List<String> required() {
        return List.of("vpa");
    }

    @Override
    public Output run(JsonNode args, Evidence evidence) {
        String vpa = args.path("vpa").asText("").trim().toLowerCase(Locale.ROOT);
        VpaCheck check = data.fraudReport(vpa)
                .map(r -> new VpaCheck(vpa, VpaStatus.REPORTED_FRAUD, r.reports(), r.reason()))
                .or(() -> data.verifiedMerchantName(vpa)
                        .map(name -> new VpaCheck(vpa, VpaStatus.VERIFIED_MERCHANT, 0, name)))
                .orElseGet(() -> impersonates(vpa)
                        ? new VpaCheck(vpa, VpaStatus.IMPERSONATION_PATTERN, 0, "Handle imitates support/refund desks")
                        : new VpaCheck(vpa, VpaStatus.UNKNOWN, 0, "No reports, not a verified merchant"));
        evidence.vpas.add(vpa);
        evidence.vpaChecks.put(vpa, check);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("vpa", vpa);
        out.put("status", check.status().name());
        out.put("fraudReports", check.reports());
        out.put("detail", check.detail());
        String summary = switch (check.status()) {
            case REPORTED_FRAUD -> "REPORTED_FRAUD: " + check.reports() + " reports (" + check.detail() + ")";
            case VERIFIED_MERCHANT -> "VERIFIED_MERCHANT: " + check.detail();
            default -> check.status().name() + ": " + check.detail();
        };
        return new Output(out, summary);
    }

    private static boolean impersonates(String vpa) {
        String handle = vpa.contains("@") ? vpa.substring(0, vpa.indexOf('@')) : vpa;
        for (String w : IMPERSONATION_WORDS) {
            if (handle.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
