package com.paytm.kavach.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Drives the real services with a scripted model, so the agent loop and the policy guard rails
 * are tested without network access or an API key.
 */
@SpringBootTest(properties = {
        "kavach.rate-limit.requests-per-minute=100000",
        "kavach.agent.max-turns=4"
})
@AutoConfigureMockMvc
class AgentLoopTests {

    /** Fake Gemini: replays queued replies and records every request body. */
    static class ScriptedLlm implements LlmClient {
        final Deque<JsonNode> replies = new ArrayDeque<>();
        final List<ObjectNode> requests = new ArrayList<>();
        JsonNode repeatForever;

        @Override
        public boolean isAvailable(String apiKeyOverride) {
            return true;
        }

        @Override
        public Optional<JsonNode> generateContent(ObjectNode body, String apiKeyOverride) {
            requests.add(body.deepCopy());
            if (!replies.isEmpty()) {
                return Optional.of(replies.poll());
            }
            return Optional.ofNullable(repeatForever);
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        ScriptedLlm scriptedLlm() {
            return new ScriptedLlm();
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ScriptedLlm llm;
    @Autowired
    private ObjectMapper mapper;

    @BeforeEach
    void reset() {
        llm.replies.clear();
        llm.requests.clear();
        llm.repeatForever = null;
    }

    private JsonNode call(String name, Map<String, Object> args, String signature) {
        Map<String, Object> part = new java.util.LinkedHashMap<>();
        part.put("functionCall", Map.of("name", name, "args", args));
        if (signature != null) {
            part.put("thoughtSignature", signature);
        }
        return mapper.valueToTree(Map.of("candidates", List.of(
                Map.of("content", Map.of("role", "model", "parts", List.of(part))))));
    }

    private JsonNode finishScam(String level, String headline) {
        return call("submit_scam_verdict", Map.of(
                "riskLevel", level,
                "scamCategory", "Model Category",
                "headline", headline,
                "plainExplanation", "Model explanation.",
                "redFlags", List.of("model flag"),
                "recommendedAction", "Model action."), null);
    }

    private JsonNode scam(String text) throws Exception {
        String body = mapper.writeValueAsString(Map.of(
                "inputType", "SMS", "textContent", text, "language", "en", "dpdpConsentGranted", true));
        String json = mockMvc.perform(post("/api/v1/scam/analyze").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(json);
    }

    private JsonNode dispute(Map<String, Object> fields) throws Exception {
        Map<String, Object> req = new java.util.HashMap<>(fields);
        req.put("dpdpConsentGranted", true);
        req.putIfAbsent("language", "en");
        String json = mockMvc.perform(post("/api/v1/disputes/analyze").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(json);
    }

    @Test
    void toolCallResultIsSentBackAndThoughtSignatureIsEchoed() throws Exception {
        llm.replies.add(call("check_upi_id", Map.of("vpa", "fastpay.payout@icici"), "sig-abc"));
        llm.replies.add(finishScam("HIGH_RISK", "Model headline"));

        JsonNode res = scam("Hello, please send the amount we discussed today.");

        assertThat(llm.requests).hasSize(2);
        JsonNode contents = llm.requests.get(1).path("contents");
        assertThat(contents.path(1).path("role").asText()).isEqualTo("model");
        assertThat(contents.path(1).path("parts").path(0).path("thoughtSignature").asText()).isEqualTo("sig-abc");
        JsonNode fr = contents.path(2).path("parts").path(0).path("functionResponse");
        assertThat(fr.path("name").asText()).isEqualTo("check_upi_id");
        assertThat(fr.path("response").path("status").asText()).isEqualTo("REPORTED_FRAUD");

        // The model found the evidence; the policy, not the model, turns it into HIGH_RISK.
        assertThat(res.path("riskLevel").asText()).isEqualTo("HIGH_RISK");
        assertThat(res.path("analysisMode").asText()).isEqualTo("GEMINI_AGENT");
        assertThat(res.path("agentTrace").toString()).contains("\"source\":\"MODEL\"", "check_upi_id", "decide_verdict");
    }

    @Test
    void requestIsFunctionCallingOnlyWithSeed() throws Exception {
        llm.replies.add(finishScam("SAFE", "ok"));
        scam("Your order has been delivered. Thank you for shopping with us.");

        ObjectNode body = llm.requests.get(0);
        assertThat(body.at("/toolConfig/functionCallingConfig/mode").asText()).isEqualTo("ANY");
        assertThat(body.at("/generationConfig/seed").asInt()).isEqualTo(42);
        assertThat(body.at("/toolConfig/functionCallingConfig/allowedFunctionNames").toString())
                .contains("submit_scam_verdict", "check_link");
    }

    @Test
    void modelCannotDowngradeEvidenceBackedHighRisk() throws Exception {
        llm.replies.add(finishScam("SAFE", "Looks fine to me"));

        JsonNode res = scam("Sir I am buying your sofa on OLX. I sent a request on refunddesk99@okaxis, "
                + "enter your UPI PIN to receive Rs 9500.");

        assertThat(res.path("riskLevel").asText()).isEqualTo("HIGH_RISK");
        assertThat(res.path("headline").asText()).isNotEqualTo("Looks fine to me");
        assertThat(res.path("analysisMode").asText()).isEqualTo("GEMINI_AGENT");
    }

    @Test
    void textOnlyEscalationIsCappedAtCaution() throws Exception {
        llm.replies.add(finishScam("HIGH_RISK", "Model thinks scam"));

        JsonNode res = scam("Your order has been delivered. Thank you for shopping with us.");

        assertThat(res.path("riskLevel").asText()).isEqualTo("CAUTION");
    }

    @Test
    void unknownToolIsRejectedWithAnError() throws Exception {
        llm.replies.add(call("transfer_money", Map.of("to", "x@ybl"), null));
        llm.replies.add(finishScam("SAFE", "ok"));

        scam("Your order has been delivered. Thank you for shopping with us.");

        JsonNode fr = llm.requests.get(1).at("/contents/2/parts/0/functionResponse");
        assertThat(fr.path("name").asText()).isEqualTo("transfer_money");
        assertThat(fr.path("response").path("error").asText()).contains("not available");
    }

    @Test
    void modelThatNeverFinishesFallsBackToDeterministicAgent() throws Exception {
        llm.repeatForever = call("scan_scam_patterns", Map.of("text", "hello"), null);

        JsonNode res = scam("Your Paytm KYC is blocked today. Click bit.ly/kyc-upd to update or account will be suspended.");

        assertThat(llm.requests).hasSize(4); // kavach.agent.max-turns
        assertThat(res.path("analysisMode").asText()).isEqualTo("KAVACH_DETERMINISTIC_AGENT");
        assertThat(res.path("riskLevel").asText()).isEqualTo("HIGH_RISK");
    }

    @Test
    void phoneNumbersNeverReachTheModel() throws Exception {
        llm.replies.add(call("scan_scam_patterns", Map.of("text", "check"), null));
        llm.replies.add(finishScam("CAUTION", "x"));

        scam("Call our refund desk on 9876543210 to get your cashback today.");

        assertThat(llm.requests).isNotEmpty();
        llm.requests.forEach(r -> assertThat(r.toString()).doesNotContain("9876543210"));
    }

    @Test
    void disputeUsesModelCategoryOnlyWhenRulesHaveNoSignal() throws Exception {
        llm.replies.add(call("submit_dispute_plan", Map.of(
                "npciCategory", "UNAUTHORIZED_FRAUD_1930",
                "plainGuidance", "Model guidance.",
                "reasoning", "User says money left without their action."), null));

        // Hindi text: the English keyword classifier finds nothing, so the model's judgement is used.
        JsonNode res = dispute(Map.of("incidentSummary", "मेरे खाते से अपने आप पैसे कट गए, मैंने कुछ नहीं किया"));

        assertThat(res.path("npciCategory").asText()).isEqualTo("UNAUTHORIZED_FRAUD_1930");
        assertThat(res.path("plainGuidance").asText()).isEqualTo("Model guidance.");
        assertThat(res.path("analysisMode").asText()).isEqualTo("GEMINI_AGENT");
    }

    @Test
    void disputePassbookStatusOverridesModelCategory() throws Exception {
        llm.replies.add(call("submit_dispute_plan", Map.of(
                "npciCategory", "NPCI_UDIR_TECH_DECLINE",
                "plainGuidance", "Wait for auto reversal.",
                "reasoning", "guess"), null));

        JsonNode res = dispute(Map.of("scenarioId", "TXN-UNAUTH-004"));

        assertThat(res.path("npciCategory").asText()).isEqualTo("UNAUTHORIZED_FRAUD_1930");
        assertThat(res.path("plainGuidance").asText()).isNotEqualTo("Wait for auto reversal.");
        assertThat(res.path("extractedEvidence").path("utr").asText()).isEqualTo("635188451239");
    }
}
