package com.paytm.kavach.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * A deterministic function the agent can call. Same arguments + same data = same output.
 * Tools record what they find into {@link Evidence}; the model only sees the returned map.
 */
public interface AgentTool {

    String name();

    String description();

    /** JSON-schema properties for the single-object argument, e.g. {"vpa": {"type":"string",...}}. */
    Map<String, Object> properties();

    List<String> required();

    Output run(JsonNode args, Evidence evidence);

    /** data goes back to the model; summary is the one-line text shown in the UI trace. */
    record Output(Map<String, Object> data, String summary) {}

    static Map<String, Object> stringParam(String description) {
        return Map.of("type", "string", "description", description);
    }
}
