package com.paytm.kavach.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PiiRedactorServiceTests {

    private final PiiRedactorService redactor = new PiiRedactorService();

    @Test
    void keepsLabelledUtrEvenWhenItPassesTheAadhaarChecksum() {
        // 635129847102 happens to be Verhoeff-valid; the "UTR" label must still win.
        assertThat(PiiRedactorService.isVerhoeffValid("635129847102")).isTrue();
        var result = redactor.redact("UTR 635129847102 and Ref No: 635120048891 for Rs 500");
        assertThat(result.redactedText()).contains("635129847102").contains("635120048891");
        assertThat(result.redactedCount()).isZero();
    }

    @Test
    void keepsUnlabelledTwelveDigitNumberThatFailsTheAadhaarChecksum() {
        var result = redactor.redact("payment 635120048891 failed");
        assertThat(result.redactedText()).contains("635120048891");
    }

    @Test
    void redactsAadhaarInEveryForm() {
        var result = redactor.redact("Aadhaar: 123456789012, printed 2345 6789 0124, plain 234567890124");
        assertThat(result.redactedText())
                .doesNotContain("123456789012")
                .doesNotContain("2345 6789 0124")
                .doesNotContain("234567890124");
        assertThat(result.redactedCount()).isEqualTo(3);
    }

    @Test
    void redactsPhoneNumberInsideUpiId() {
        var result = redactor.redact("paid to 9876543210@paytm");
        assertThat(result.redactedText()).isEqualTo("paid to [REDACTED_PHONE]@paytm");
    }
}
