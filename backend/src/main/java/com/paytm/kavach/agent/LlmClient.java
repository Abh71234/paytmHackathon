package com.paytm.kavach.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Optional;

/** The one thing the agent needs from an LLM provider: send a generateContent request. */
public interface LlmClient {

    /** True when a call would be attempted (a server key or a per-request key is present). */
    boolean isAvailable(String apiKeyOverride);

    /**
     * Sends a Gemini generateContent request body and returns the raw response,
     * or empty on any failure (no key, quota, HTTP error, timeout, bad JSON).
     */
    Optional<JsonNode> generateContent(ObjectNode requestBody, String apiKeyOverride);
}
