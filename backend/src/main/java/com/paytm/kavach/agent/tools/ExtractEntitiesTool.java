package com.paytm.kavach.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.agent.AgentTool;
import com.paytm.kavach.agent.EntityExtractor;
import com.paytm.kavach.agent.Evidence;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ExtractEntitiesTool implements AgentTool {

    @Override
    public String name() {
        return "extract_payment_entities";
    }

    @Override
    public String description() {
        return "Extract UPI IDs, web links, 12-digit UTR numbers, amounts and upi://pay fields from a piece of text. "
                + "Use it on text you read from a screenshot.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("text", AgentTool.stringParam("The text to extract from."));
    }

    @Override
    public List<String> required() {
        return List.of("text");
    }

    @Override
    public Output run(JsonNode args, Evidence evidence) {
        EntityExtractor.Entities e = EntityExtractor.extract(args.path("text").asText(""));
        evidence.addEntities(e);
        String summary = "%d UPI ID(s), %d link(s), %d UTR(s), %d amount(s)".formatted(
                e.vpas().size(), e.webUrls().size(), e.utrs().size(), e.amounts().size());
        return new Output(e.toMap(), summary);
    }
}
