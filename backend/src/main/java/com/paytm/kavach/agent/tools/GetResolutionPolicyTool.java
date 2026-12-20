package com.paytm.kavach.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.agent.AgentTool;
import com.paytm.kavach.agent.Evidence;
import com.paytm.kavach.agent.ResolutionCatalog;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class GetResolutionPolicyTool implements AgentTool {

    @Override
    public String name() {
        return "get_resolution_policy";
    }

    @Override
    public String description() {
        return "Get the official NPCI/RBI/1930 route, severity and SLA for a complaint category.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("category", Map.of("type", "string", "enum", ResolutionCatalog.CATEGORIES,
                "description", "The complaint category."));
    }

    @Override
    public List<String> required() {
        return List.of("category");
    }

    @Override
    public Output run(JsonNode args, Evidence evidence) {
        String category = args.path("category").asText("");
        if (!ResolutionCatalog.isCategory(category)) {
            return new Output(Map.of("error", "Unknown category " + category), "unknown category " + category);
        }
        var r = ResolutionCatalog.forCategory(category, "<UTR>", "<UPI ID>");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("category", r.category());
        out.put("route", r.route());
        out.put("severity", r.severity());
        out.put("sla", r.sla());
        out.put("report1930", r.label1930() != null);
        return new Output(out, r.severity() + ": " + r.route());
    }
}
