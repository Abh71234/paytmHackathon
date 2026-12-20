package com.paytm.kavach.agent;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Looks tools up by name, validates arguments, runs them, and records each call in the trace. */
@Component
public class ToolRegistry {

    private final Map<String, AgentTool> tools = new LinkedHashMap<>();

    public ToolRegistry(List<AgentTool> tools) {
        tools.forEach(t -> this.tools.put(t.name(), t));
    }

    public AgentTool get(String name) {
        AgentTool t = tools.get(name);
        if (t == null) {
            throw new IllegalArgumentException("Unknown tool " + name);
        }
        return t;
    }

    /** Runs a tool; never throws. Bad input becomes an error result the model can read. */
    public AgentTool.Output execute(String name, JsonNode args, Evidence evidence, String source) {
        AgentTool tool = tools.get(name);
        AgentTool.Output out;
        if (tool == null) {
            out = new AgentTool.Output(Map.of("error", "Unknown tool '" + name + "'"), "error: unknown tool");
        } else {
            List<String> missing = new ArrayList<>();
            for (String r : tool.required()) {
                if (args == null || args.path(r).asText("").isBlank()) {
                    missing.add(r);
                }
            }
            if (!missing.isEmpty()) {
                out = new AgentTool.Output(Map.of("error", "Missing argument(s): " + missing), "error: missing " + missing);
            } else {
                try {
                    out = tool.run(args, evidence);
                } catch (RuntimeException e) {
                    out = new AgentTool.Output(Map.of("error", "Tool failed"), "error: " + e.getClass().getSimpleName());
                }
            }
        }
        evidence.addStep(source, name, describeInput(args), out.summary());
        return out;
    }

    /** Gemini functionDeclarations for the named tools. */
    public List<Map<String, Object>> declarations(List<String> names) {
        List<Map<String, Object>> decls = new ArrayList<>();
        for (String n : names) {
            AgentTool t = get(n);
            decls.add(Map.of(
                    "name", t.name(),
                    "description", t.description(),
                    "parameters", Map.of("type", "object", "properties", t.properties(), "required", t.required())));
        }
        return decls;
    }

    private static String describeInput(JsonNode args) {
        if (args == null || !args.isObject() || args.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        args.fields().forEachRemaining(e -> {
            String v = e.getValue().isTextual() ? e.getValue().asText() : e.getValue().toString();
            parts.add(v.length() > 80 ? v.substring(0, 77) + "..." : v);
        });
        return String.join(", ", parts);
    }
}
