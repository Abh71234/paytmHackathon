package com.paytm.kavach.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A model that calls every tool with realistic and odd arguments must never cause a server error. */
@SpringBootTest(properties = {"kavach.rate-limit.requests-per-minute=100000", "kavach.agent.max-turns=12"})
@AutoConfigureMockMvc
class AgentFuzzTests {

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        AgentLoopTests.ScriptedLlm fuzzLlm() {
            return new AgentLoopTests.ScriptedLlm();
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AgentLoopTests.ScriptedLlm llm;
    @Autowired
    private ObjectMapper mapper;

    @BeforeEach
    void reset() {
        llm.replies.clear();
        llm.requests.clear();
        llm.repeatForever = null;
    }

    private JsonNode turn(List<Map<String, Object>> calls) {
        List<Object> parts = new ArrayList<>();
        parts.add(Map.of("text", "thinking...", "thought", true));
        for (Map<String, Object> c : calls) {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("functionCall", c);
            p.put("thoughtSignature", "c2ln");
            parts.add(p);
        }
        return mapper.valueToTree(Map.of("candidates", List.of(Map.of("content", Map.of("role", "model", "parts", parts)))));
    }

    private static Map<String, Object> call(String name, Map<String, Object> args) {
        return Map.of("name", name, "args", args);
    }

    private List<List<Map<String, Object>>> oddToolTurns() {
        Map<String, Object> nested = Map.of("x", List.of(1, 2));
        return List.of(
                List.of(call("lookup_transaction", Map.of("utr", "635129847102")),
                        call("lookup_transaction", Map.of("utr", 635129847102L)),
                        call("lookup_transaction", Map.of("utr", "UTR 6351-2984-7102")),
                        call("lookup_transaction", Map.of("utr", "999999999999"))),
                List.of(call("check_upi_id", Map.of("vpa", "PAYTMQR28100505@PAYTM")),
                        call("check_upi_id", Map.of("vpa", "not a vpa")),
                        call("check_upi_id", Map.of("vpa", " refunddesk99@okaxis ")),
                        call("check_upi_id", Map.of("vpa", nested))),
                List.of(call("check_link", Map.of("url", "https://paytm.com")),
                        call("check_link", Map.of("url", "::::")),
                        call("check_link", Map.of("url", "http://192.168.0.1/x")),
                        call("check_link", Map.of("url", "a b c"))),
                List.of(call("classify_incident", Map.of("text", "पैसे कट गए")),
                        call("extract_payment_entities", Map.of("text", "pay ₹1,450 to x@ybl UTR 635129847102")),
                        call("scan_scam_patterns", Map.of("text", "")),
                        call("get_resolution_policy", Map.of("category", "NPCI_UDIR_TECH_DECLINE")),
                        call("get_resolution_policy", Map.of("category", "BOGUS")),
                        call("get_resolution_policy", Map.of())),
                List.of(call("lookup_transaction", Map.of()), call("check_upi_id", new HashMap<>())));
    }

    private void expectOk(String path, Map<String, Object> body) throws Exception {
        Map<String, Object> req = new HashMap<>(body);
        req.put("dpdpConsentGranted", true);
        req.put("apiKey", "fake-key");
        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk());
    }

    @Test
    void disputeAgentSurvivesOddToolCalls() throws Exception {
        for (String scenario : List.of("TXN-TECH-001", "TXN-SCAM-002", "TXN-MERC-003", "TXN-UNAUTH-004")) {
            for (String lang : List.of("en", "hi-en", "hi", "kn")) {
                reset();
                oddToolTurns().forEach(t -> llm.replies.add(turn(t)));
                Map<String, Object> finish = new HashMap<>();
                finish.put("npciCategory", "NPCI_UDIR_TECH_DECLINE");
                finish.put("plainGuidance", "Wait for reversal.");
                finish.put("reasoning", "r");
                finish.put("utr", 635129847102L);
                finish.put("amount", 1450);
                finish.put("counterpartyVpa", "x@ybl");
                llm.replies.add(turn(List.of(call("submit_dispute_plan", finish))));
                expectOk("/api/v1/disputes/analyze", Map.of("scenarioId", scenario, "language", lang));
            }
        }
    }

    @Test
    void disputeAgentSurvivesMinimalAndMalformedFinish() throws Exception {
        List<Map<String, Object>> finishes = List.of(
                Map.of(),
                Map.of("npciCategory", "NOT_A_CATEGORY"),
                Map.of("npciCategory", List.of("SOCIAL_ENGINEERING_1930")),
                Map.of("npciCategory", "SOCIAL_ENGINEERING_1930", "plainGuidance", Map.of("en", "x")));
        for (Map<String, Object> f : finishes) {
            reset();
            llm.replies.add(turn(List.of(call("submit_dispute_plan", f))));
            expectOk("/api/v1/disputes/analyze", Map.of("scenarioId", "TXN-TECH-001", "language", "en"));
            reset();
            llm.replies.add(turn(List.of(call("submit_dispute_plan", f))));
            expectOk("/api/v1/disputes/analyze", Map.of("incidentSummary", "Money debited but not received", "language", "hi-en"));
        }
    }

    @Test
    void scamAgentSurvivesOddToolCallsAndFinish() throws Exception {
        List<Map<String, Object>> finishes = List.of(
                Map.of(),
                Map.of("riskLevel", "SAFE"),
                Map.of("riskLevel", "HIGH_RISK", "redFlags", "not a list", "entitiesFromImage", "x"),
                Map.of("riskLevel", "CAUTION", "redFlags", List.of(1, Map.of()), "entitiesFromImage",
                        Map.of("vpa", "a@b", "url", "bit.ly/x", "amount", 5, "payeeName", List.of())));
        for (Map<String, Object> f : finishes) {
            for (String lang : List.of("en", "hi-en")) {
                reset();
                oddToolTurns().forEach(t -> llm.replies.add(turn(t)));
                llm.replies.add(turn(List.of(call("submit_scam_verdict", f))));
                expectOk("/api/v1/scam/analyze", Map.of("inputType", "SMS",
                        "textContent", "upi://pay?pa=sharmamedicals@paytm&pn=Ramesh&am=4999 or paytm-kyc.co/x", "language", lang));
            }
        }
    }
}
