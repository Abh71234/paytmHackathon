package com.paytm.kavach.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.model.KavachModels.ScamAnalyzeRequest;
import com.paytm.kavach.model.KavachModels.ScamAnalyzeResponse;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class ScamAnalyzerService {

    private final PiiRedactorService piiRedactorService;
    private final GeminiClientService geminiClientService;
    private final HeuristicScamEngine heuristicScamEngine;

    public ScamAnalyzerService(
            PiiRedactorService piiRedactorService,
            GeminiClientService geminiClientService,
            HeuristicScamEngine heuristicScamEngine
    ) {
        this.piiRedactorService = piiRedactorService;
        this.geminiClientService = geminiClientService;
        this.heuristicScamEngine = heuristicScamEngine;
    }

    public ScamAnalyzeResponse analyze(ScamAnalyzeRequest request) {
        if (!request.dpdpConsentGranted()) {
            throw new IllegalArgumentException("DPDP consent must be granted before analyzing payment data.");
        }

        String rawText = request.textContent() == null ? "" : request.textContent().trim();
        boolean hasImage = ImageInputValidator.hasImage(request.imageBase64());
        if (rawText.isBlank() && !hasImage) {
            throw new IllegalArgumentException("Provide a suspicious message, UPI link, QR payload, or screenshot.");
        }
        String imageMimeType = hasImage ? ImageInputValidator.validate(request.imageBase64(), request.imageMimeType()) : null;

        var redaction = piiRedactorService.redact(rawText);
        String langLabel = mapLanguageLabel(request.language());

        String prompt = """
                You are Paytm Kavach AI, an Indian BFSI & UPI fraud/scam defense assistant.
                Analyze the following user-submitted %s (and attached image if present—check carefully for fake Paytm payment screenshots, edited fonts/UTR numbers, malicious QR codes, or UPI collect scams).
                Respond in strict JSON with these exact keys:
                {
                  "riskLevel": "HIGH_RISK" | "CAUTION" | "SAFE",
                  "riskScore": integer 0 to 100,
                  "scamCategory": short string,
                  "headline": short headline in %s,
                  "plainExplanation": clear 2-3 sentence explanation for an everyday Indian user in %s,
                  "redFlags": ["bullet 1", "bullet 2"],
                  "extractedEntities": {"vpa": "", "urlOrUri": "", "amount": "", "payeeName": ""},
                  "recommendedAction": clear next step in %s
                }
                PII-redacted text input:
                %s
                """.formatted(request.inputType(), langLabel, langLabel, langLabel, redaction.redactedText());

        Optional<JsonNode> geminiResult = geminiClientService.generateJson(
                prompt,
                request.imageBase64(),
                imageMimeType,
                request.apiKey()
        );

        if (geminiResult.isPresent()) {
            return mapGeminiResponse(geminiResult.get(), redaction, hasImage);
        }

        return heuristicScamEngine.analyze(
                request.inputType(),
                rawText,
                redaction.redactedText(),
                redaction.redactedCount(),
                request.language(),
                hasImage
        );
    }

    private ScamAnalyzeResponse mapGeminiResponse(
            JsonNode json,
            PiiRedactorService.RedactionResult redaction,
            boolean hasImage
    ) {
        List<String> redFlags = new ArrayList<>();
        json.path("redFlags").forEach(node -> {
            if (!node.asText().isBlank()) {
                redFlags.add(node.asText());
            }
        });

        Map<String, String> entities = new LinkedHashMap<>();
        JsonNode entityNode = json.path("extractedEntities");
        if (entityNode.isObject()) {
            entityNode.fields().forEachRemaining(entry -> {
                String val = entry.getValue().asText();
                if (val != null && !val.isBlank()) {
                    entities.put(entry.getKey(), val);
                }
            });
        }

        int riskScore = Math.min(100, Math.max(0, json.path("riskScore").asInt(50)));
        return new ScamAnalyzeResponse(
                normalizeRiskLevel(json.path("riskLevel").asText(""), riskScore),
                riskScore,
                json.path("scamCategory").asText("AI Fraud Assessment"),
                json.path("headline").asText("Risk Assessment Complete"),
                json.path("plainExplanation").asText("Please verify recipient details before paying."),
                redFlags.isEmpty() ? List.of("Analyzed via Gemini AI multimodal trust shield.") : redFlags,
                entities,
                json.path("recommendedAction").asText("Verify payee identity before authorizing UPI PIN."),
                redaction.redactedCount(),
                redaction.redactedText(),
                hasImage ? "GEMINI_MULTIMODAL" : "GEMINI_LLM",
                "DPDP Privacy Shield: " + redaction.redactedCount() + " sensitive PII token(s) masked before AI call."
        );
    }

    /** The UI only understands these three levels, so never pass through free-form model output. */
    static String normalizeRiskLevel(String raw, int riskScore) {
        String level = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        return switch (level) {
            case "HIGH_RISK", "HIGH", "CRITICAL" -> "HIGH_RISK";
            case "CAUTION", "MEDIUM", "MODERATE" -> "CAUTION";
            case "SAFE", "LOW", "LOW_RISK" -> "SAFE";
            default -> riskScore >= 65 ? "HIGH_RISK" : (riskScore >= 35 ? "CAUTION" : "SAFE");
        };
    }

    private String mapLanguageLabel(String language) {
        if (language == null) {
            return "English";
        }
        return switch (language.trim().toLowerCase(Locale.ROOT)) {
            case "hi-en" -> "natural Hinglish (Roman script Hindi + English)";
            case "hi" -> "simple Hindi (Devanagari)";
            case "kn" -> "simple Kannada";
            default -> "plain English";
        };
    }
}
