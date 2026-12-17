package com.paytm.kavach.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KeywordAndNormalizationTests {

    @Test
    void matchesWholeWordsOnly() {
        assertThat(KeywordMatcher.containsAny("your train ticket is confirmed", "trai")).isFalse();
        assertThat(KeywordMatcher.containsAny("carbon footprint report", "otp")).isFalse();
        assertThat(KeywordMatcher.containsAny("TRAI will block your SIM", "trai")).isTrue();
        assertThat(KeywordMatcher.containsAny("share the OTP now", "otp")).isTrue();
    }

    @Test
    void punctuationLedKeywordsStillMatchInsideTokens() {
        assertThat(KeywordMatcher.containsAny("download PaytmSupport.apk", ".apk")).isTrue();
        assertThat(KeywordMatcher.containsAny("visit bit.ly/abc", "bit.ly")).isTrue();
        assertThat(KeywordMatcher.containsAny("my laptop", ".top")).isFalse();
    }

    @Test
    void normalizesFreeFormGeminiRiskLevels() {
        assertThat(ScamAnalyzerService.normalizeRiskLevel("HIGH_RISK", 10)).isEqualTo("HIGH_RISK");
        assertThat(ScamAnalyzerService.normalizeRiskLevel("high risk", 10)).isEqualTo("HIGH_RISK");
        assertThat(ScamAnalyzerService.normalizeRiskLevel("medium", 90)).isEqualTo("CAUTION");
        assertThat(ScamAnalyzerService.normalizeRiskLevel("VERY_DANGEROUS", 80)).isEqualTo("HIGH_RISK");
        assertThat(ScamAnalyzerService.normalizeRiskLevel(null, 10)).isEqualTo("SAFE");
    }

    @Test
    void classifiesDisputeTextIntoTheRightRoute() {
        assertThat(DisputeService.isSocialEngineering("rs 500 debited but payment failed, still no refund")).isFalse();
        assertThat(DisputeService.isUnauthorizedDebit("rs 500 debited but payment failed, still no refund")).isFalse();
        assertThat(DisputeService.isMerchantFakeScreenshot(
                "customer showed a paytm 'paid successfully' screenshot, nothing in soundbox")).isTrue();
        assertThat(DisputeService.isUnauthorizedDebit("installed a courier apk and money went")).isTrue();
    }
}
