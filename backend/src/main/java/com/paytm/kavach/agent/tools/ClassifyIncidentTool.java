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
public class ClassifyIncidentTool implements AgentTool {

    @Override
    public String name() {
        return "classify_incident";
    }

    @Override
    public String description() {
        return "Keyword classifier for a payment complaint. Returns one of " + ResolutionCatalog.CATEGORIES
                + " or NO_SIGNAL with the phrases that matched. English keywords only.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("text", AgentTool.stringParam("The user's description of what happened."));
    }

    @Override
    public List<String> required() {
        return List.of("text");
    }

    @Override
    public Output run(JsonNode args, Evidence evidence) {
        Evidence.IncidentSignal signal = ResolutionCatalog.classify(args.path("text").asText(""));
        // Keep the strongest signal if called more than once.
        if (evidence.incident == null || ResolutionCatalog.NO_SIGNAL.equals(evidence.incident.category())) {
            evidence.incident = signal;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("category", signal.category());
        out.put("matched", signal.matched());
        return new Output(out, signal.category() + (signal.matched().isEmpty() ? "" : " via " + signal.matched()));
    }
}
