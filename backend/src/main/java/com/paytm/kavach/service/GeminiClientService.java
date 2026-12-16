package com.paytm.kavach.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class GeminiClientService {

    private static final Logger log = LoggerFactory.getLogger(GeminiClientService.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String configuredApiKey;
    private final String model;
    private final String endpoint;
    private final int maxServerCallsPerHour;
    private final Object serverQuotaLock = new Object();
    private long serverQuotaWindowStart = System.currentTimeMillis();
    private int serverCallsInWindow;

    public GeminiClientService(
            ObjectMapper objectMapper,
            @Value("${kavach.gemini.api-key:}") String configuredApiKey,
            @Value("${kavach.gemini.model:gemini-2.5-flash}") String model,
            @Value("${kavach.gemini.endpoint:https://generativelanguage.googleapis.com/v1beta/models}") String endpoint,
            @Value("${kavach.gemini.max-server-calls-per-hour:200}") int maxServerCallsPerHour
    ) {
        this.objectMapper = objectMapper;
        this.configuredApiKey = configuredApiKey == null ? "" : configuredApiKey.trim();
        this.model = model;
        this.endpoint = endpoint;
        this.maxServerCallsPerHour = maxServerCallsPerHour;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public boolean isServerKeyConfigured() {
        return !configuredApiKey.isBlank();
    }

    public Optional<JsonNode> generateJson(
            String prompt,
            String imageBase64,
            String imageMimeType,
            String overrideApiKey
    ) {
        boolean usingUserKey = overrideApiKey != null && !overrideApiKey.isBlank();
        String effectiveKey = usingUserKey ? overrideApiKey.trim() : configuredApiKey;

        if (effectiveKey.isBlank()) {
            return Optional.empty();
        }
        if (!usingUserKey && !tryConsumeServerQuota()) {
            log.warn("Server Gemini quota of {} calls/hour reached, using local Kavach engine", maxServerCallsPerHour);
            return Optional.empty();
        }

        try {
            List<Map<String, Object>> parts = new ArrayList<>();
            parts.add(Map.of("text", prompt));

            if (imageBase64 != null && !imageBase64.isBlank()) {
                String cleanBase64 = stripDataUrlPrefix(imageBase64);
                String mime = (imageMimeType != null && !imageMimeType.isBlank())
                        ? imageMimeType
                        : "image/png";
                parts.add(Map.of(
                        "inline_data", Map.of(
                                "mime_type", mime,
                                "data", cleanBase64
                        )
                ));
            }

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("contents", List.of(Map.of("parts", parts)));
            body.put("generationConfig", Map.of(
                    "temperature", 0.2,
                    "responseMimeType", "application/json"
            ));

            // The key goes in a header, not the URL, so it never ends up in access or proxy logs.
            String url = endpoint + "/" + model + ":generateContent";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", effectiveKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Gemini API returned status {}, falling back to local Kavach engine", response.statusCode());
                return Optional.empty();
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (textNode.isMissingNode() || textNode.asText().isBlank()) {
                return Optional.empty();
            }

            String rawJson = stripCodeFences(textNode.asText());
            return Optional.of(objectMapper.readTree(rawJson));
        } catch (Exception ex) {
            log.warn("Gemini call failed ({}), falling back to local Kavach engine", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private boolean tryConsumeServerQuota() {
        synchronized (serverQuotaLock) {
            long now = System.currentTimeMillis();
            if (now - serverQuotaWindowStart >= Duration.ofHours(1).toMillis()) {
                serverQuotaWindowStart = now;
                serverCallsInWindow = 0;
            }
            if (serverCallsInWindow >= maxServerCallsPerHour) {
                return false;
            }
            serverCallsInWindow++;
            return true;
        }
    }

    private String stripDataUrlPrefix(String base64) {
        int commaIdx = base64.indexOf(',');
        if (base64.startsWith("data:") && commaIdx > 0) {
            return base64.substring(commaIdx + 1).trim();
        }
        return base64.trim();
    }

    private String stripCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return trimmed;
    }
}
