package com.paytm.kavach.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.agent.AgentTool;
import com.paytm.kavach.agent.Evidence;
import com.paytm.kavach.agent.MockPaytmData;
import com.paytm.kavach.model.KavachModels.MockTransaction;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class LookupTransactionTool implements AgentTool {

    private final MockPaytmData data;

    public LookupTransactionTool(MockPaytmData data) {
        this.data = data;
    }

    @Override
    public String name() {
        return "lookup_transaction";
    }

    @Override
    public String description() {
        return "Fetch the user's Paytm passbook record for a 12-digit UPI UTR: amount, counterparty UPI ID, time and status.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("utr", AgentTool.stringParam("The 12-digit UPI transaction reference (UTR)."));
    }

    @Override
    public List<String> required() {
        return List.of("utr");
    }

    @Override
    public Output run(JsonNode args, Evidence evidence) {
        String utr = args.path("utr").asText("").replaceAll("\\s", "");
        evidence.utrs.add(utr);
        Optional<MockTransaction> txn = utr.matches("\\d{12}") ? data.findByUtr(utr) : Optional.empty();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("utr", utr);
        if (txn.isEmpty()) {
            evidence.unknownUtrs.add(utr);
            out.put("found", false);
            return new Output(out, utr.matches("\\d{12}") ? "not found in passbook" : "not a valid 12-digit UTR");
        }
        MockTransaction t = txn.get();
        evidence.transactions.put(utr, t);
        out.put("found", true);
        out.put("amount", "₹" + t.amountInr());
        out.put("counterpartyVpa", t.vpa());
        out.put("counterpartyName", t.merchantOrCounterparty());
        out.put("time", t.timestamp());
        out.put("status", t.status());
        return new Output(out, t.status() + ", ₹" + t.amountInr() + " to " + t.vpa());
    }
}
