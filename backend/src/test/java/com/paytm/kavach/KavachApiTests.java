package com.paytm.kavach;

import com.paytm.kavach.service.PiiRedactorService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "kavach.rate-limit.requests-per-minute=1000")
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

    private org.springframework.test.web.servlet.ResultActions analyzeScam(String inputType, String text) throws Exception {
        return mockMvc.perform(post("/api/v1/scam/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"inputType": "%s", "textContent": "%s", "language": "en", "dpdpConsentGranted": true}
                        """.formatted(inputType, text)));
    }

    private org.springframework.test.web.servlet.ResultActions analyzeDispute(String json) throws Exception {
        return mockMvc.perform(post("/api/v1/disputes/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void classifiesMerchantFakeScreenshotScenario() throws Exception {
        analyzeDispute("""
                {"scenarioId": "TXN-MERC-003", "language": "en", "dpdpConsentGranted": true}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.npciCategory").value("MERCHANT_FAKE_SCREENSHOT"));
    }

    @Test
    void everyDemoScenarioGetsItsIntendedCategory() throws Exception {
        String[][] expected = {
                {"TXN-TECH-001", "NPCI_UDIR_TECH_DECLINE"},
                {"TXN-SCAM-002", "SOCIAL_ENGINEERING_1930"},
                {"TXN-MERC-003", "MERCHANT_FAKE_SCREENSHOT"},
                {"TXN-UNAUTH-004", "UNAUTHORIZED_FRAUD_1930"},
        };
        for (String[] row : expected) {
            analyzeDispute("""
                    {"scenarioId": "%s", "language": "en", "dpdpConsentGranted": true}
                    """.formatted(row[0]))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.npciCategory").value(row[1]));
        }
    }

    @Test
    void failedPaymentAwaitingRefundIsATechnicalDeclineNotAScam() throws Exception {
        analyzeDispute("""
                {"incidentSummary": "Rs 500 debited but payment failed, still no refund after 2 days",
                 "language": "en", "dpdpConsentGranted": true}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.npciCategory").value("NPCI_UDIR_TECH_DECLINE"))
                .andExpect(jsonPath("$.severity").value("STANDARD"));
    }

    @Test
    void ordinaryTrainTicketSmsIsSafe() throws Exception {
        analyzeScam("SMS", "Your train ticket PNR 4512 is confirmed. Have a nice journey")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskLevel").value("SAFE"));
    }

    @Test
    void genuineMerchantQrIsNotLabelledSuspicious() throws Exception {
        analyzeScam("QR_PAYLOAD", "upi://pay?pa=paytmqr28100505@paytm&pn=Shree%20Ganesh%20Kirana&am=240&tn=Groceries")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskLevel").value("SAFE"))
                .andExpect(jsonPath("$.scamCategory").value("Standard UPI Payment Request"));
    }

    @Test
    void fakeKycPresetIsStillHighRisk() throws Exception {
        analyzeScam("SMS", "URGENT: Your Paytm Wallet KYC will be suspended tonight! Update at https://bit.ly/paytm-kyc-verify-now or download PaytmSupport.apk")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskLevel").value("HIGH_RISK"));
    }

    @Test
    void keepsUtrVisibleInRedactedPreview() throws Exception {
        analyzeScam("SMS", "UTR 635129847102 paid to shop@paytm")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redactedPreview").value("UTR 635129847102 paid to shop@paytm"));
    }

    @Test
    void returnsReadableErrorsForInvalidRequests() throws Exception {
        mockMvc.perform(post("/api/v1/scam/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textContent\": \"x\", \"dpdpConsentGranted\": true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("inputType")));

        mockMvc.perform(post("/api/v1/scam/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("JSON")));
    }

    @Test
    void rejectsOversizedBodies() throws Exception {
        String hugeImage = "A".repeat(7 * 1024 * 1024);
        mockMvc.perform(post("/api/v1/scam/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inputType\":\"SCREENSHOT\",\"imageBase64\":\"" + hugeImage + "\",\"dpdpConsentGranted\":true}"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void rejectsNonImageUploads() throws Exception {
        mockMvc.perform(post("/api/v1/scam/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inputType": "SCREENSHOT", "imageBase64": "data:application/pdf;base64,JVBERi0=",
                                 "imageMimeType": "application/pdf", "dpdpConsentGranted": true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Unsupported image type")));
    }

    @Test
    void listsOnlyTheCallersOwnTickets() throws Exception {
        String body = """
                {"npciCategory": "NPCI_UDIR_TECH_DECLINE", "incidentSummary": "failed txn", "utr": "635129847102"}
                """;
        mockMvc.perform(post("/api/v1/disputes/submit").header("X-Kavach-Client-Id", "browser-a")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/disputes/tickets").header("X-Kavach-Client-Id", "browser-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/v1/disputes/tickets").header("X-Kavach-Client-Id", "browser-b"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void routesEachTicketCategoryToTheRightQueue() throws Exception {
        String[][] expected = {
                {"NPCI_UDIR_TECH_DECLINE", "SUBMITTED_TO_NPCI_UDIR"},
                {"MERCHANT_FAKE_SCREENSHOT", "MERCHANT_FRAUD_REPORTED"},
                {"UNAUTHORIZED_FRAUD_1930", "ESCALATED_1930_PRIORITY"},
                {"SOCIAL_ENGINEERING_1930", "ESCALATED_1930_PRIORITY"},
        };
        for (String[] row : expected) {
            mockMvc.perform(post("/api/v1/disputes/submit")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"npciCategory": "%s", "incidentSummary": "test"}
                                    """.formatted(row[0])))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value(row[1]));
        }
    }

    @Test
    void rejectsOversizedBodiesThatDoNotDeclareALength() throws Exception {
        String hugeImage = "A".repeat(7 * 1024 * 1024);
        byte[] body = ("{\"inputType\":\"SCREENSHOT\",\"imageBase64\":\"" + hugeImage + "\",\"dpdpConsentGranted\":true}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        mockMvc.perform(post("/api/v1/scam/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .with(request -> {
                            // Simulate a chunked request: no Content-Length, body still streamed.
                            var unknownLength = new org.springframework.mock.web.MockHttpServletRequest(
                                    request.getServletContext(), request.getMethod(), request.getRequestURI()) {
                                @Override
                                public long getContentLengthLong() {
                                    return -1;
                                }

                                @Override
                                public int getContentLength() {
                                    return -1;
                                }
                            };
                            unknownLength.setContentType(request.getContentType());
                            unknownLength.setContent(body);
                            return unknownLength;
                        }))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("too large")));
    }
}
