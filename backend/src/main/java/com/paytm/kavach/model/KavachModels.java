package com.paytm.kavach.model;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;

public final class KavachModels {

    private KavachModels() {}

    public record ScamAnalyzeRequest(
            @NotBlank String inputType,
            String textContent,
            String language,
            String imageBase64,
            String imageMimeType,
            String apiKey,
            boolean dpdpConsentGranted
    ) {}

    public record ScamAnalyzeResponse(
            String riskLevel,
            int riskScore,
            String scamCategory,
            String headline,
            String plainExplanation,
            List<String> redFlags,
            Map<String, String> extractedEntities,
            String recommendedAction,
            int piiRedactedCount,
            String redactedPreview,
            String analysisMode,
            String dpdpNotice,
            List<AgentStep> agentTrace
    ) {}

    /**
     * One step of the investigation, shown to the user as "how Kavach decided".
     * source: PLANNER (fixed deterministic step), MODEL (tool the LLM chose to call),
     * POLICY (final deterministic decision).
     */
    public record AgentStep(
            int step,
            String source,
            String tool,
            String input,
            String output
    ) {}

    public record MockTransaction(
            String id,
            String title,
            String merchantOrCounterparty,
            String vpa,
            String amountInr,
            String utr,
            String timestamp,
            String status,
            String categoryHint,
            String userNote
    ) {}

    public record DisputeAnalyzeRequest(
            String scenarioId,
            String incidentSummary,
            String transactionStatus,
            String amountInr,
            String utr,
            String counterpartyVpa,
            String language,
            String imageBase64,
            String imageMimeType,
            String apiKey,
            boolean dpdpConsentGranted
    ) {}

    public record DisputeStep(
            int stepNumber,
            String title,
            String detail,
            String owner
    ) {}

    public record DisputeAnalyzeResponse(
            String npciCategory,
            String regulatoryRoute,
            String severity,
            String slaTimeline,
            String plainGuidance,
            Map<String, String> extractedEvidence,
            List<DisputeStep> guidedSteps,
            String npciDisputeDraft,
            String cyber1930Summary,
            int piiRedactedCount,
            String analysisMode,
            List<AgentStep> agentTrace
    ) {}

    public record DisputeSubmitRequest(
            @NotBlank String npciCategory,
            @NotBlank String incidentSummary,
            String utr,
            String amountInr,
            String counterpartyVpa,
            String cyber1930Summary
    ) {}

    public record DisputeTicket(
            String ticketId,
            String npciCategory,
            String status,
            String utr,
            String amountInr,
            String slaTimeline,
            String createdAt,
            List<String> timelineEvents
    ) {}
}
