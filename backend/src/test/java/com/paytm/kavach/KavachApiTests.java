package com.paytm.kavach;

import com.paytm.kavach.service.PiiRedactorService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class KavachApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PiiRedactorService piiRedactorService;

    @Test
    void redactsIndianPiiTokensBeforeAiProcessing() {
        var result = piiRedactorService.redact(
                "Call 9876543210, Aadhaar 1234 5678 9012, PAN ABCDE1234F"
        );
        assertThat(result.redactedCount()).isEqualTo(3);
        assertThat(result.redactedText())
                .contains("[REDACTED_PHONE]")
                .contains("[REDACTED_AADHAAR]")
                .contains("[REDACTED_PAN]")
                .doesNotContain("9876543210")
                .doesNotContain("ABCDE1234F");
    }

    @Test
    void rejectsScamAnalysisWithoutDpdpConsent() throws Exception {
        mockMvc.perform(post("/api/v1/scam/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inputType": "SMS",
                                  "textContent": "Your Paytm KYC is blocked click bit.ly/kyc",
                                  "language": "en",
                                  "dpdpConsentGranted": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void detectsHighRiskUpiCollectTrapInHinglish() throws Exception {
        mockMvc.perform(post("/api/v1/scam/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inputType": "QR_PAYLOAD",
                                  "textContent": "upi://pay?pa=refunddesk99@okaxis&pn=Paytm%20Helpline&am=9500&tn=Claim%20Cashback%20Refund enter UPI PIN to receive",
                                  "language": "hi-en",
                                  "dpdpConsentGranted": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskLevel").value("HIGH_RISK"))
                .andExpect(jsonPath("$.extractedEntities.vpa").value("refunddesk99@okaxis"))
                .andExpect(jsonPath("$.extractedEntities.amount").value("₹9500"))
                .andExpect(jsonPath("$.headline").value(org.hamcrest.Matchers.containsString("Khatra")));
    }

    @Test
    void analyzesAndSubmitsGuidedDisputeTicket() throws Exception {
        mockMvc.perform(get("/api/v1/disputes/scenarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("TXN-TECH-001"));

        mockMvc.perform(post("/api/v1/disputes/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scenarioId": "TXN-SCAM-002",
                                  "language": "en",
                                  "dpdpConsentGranted": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.npciCategory").value("SOCIAL_ENGINEERING_1930"))
                .andExpect(jsonPath("$.severity").value("CRITICAL_GOLDEN_HOUR"))
                .andExpect(jsonPath("$.extractedEvidence.utr").value("635120048891"));

        mockMvc.perform(post("/api/v1/disputes/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "npciCategory": "SOCIAL_ENGINEERING_1930",
                                  "incidentSummary": "Fake OLX buyer scammed Rs 9500",
                                  "utr": "635120048891",
                                  "amountInr": "₹9,500.00"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").value(org.hamcrest.Matchers.startsWith("KAV-2026-")))
                .andExpect(jsonPath("$.status").value("ESCALATED_1930_PRIORITY"));
    }
}
