package com.paytm.kavach.agent;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EntityExtractorTests {

    @Test
    void findsLinksWithAndWithoutScheme() {
        var e = EntityExtractor.extract(
                "Update KYC at bit.ly/kyc-upd or https://paytm-kyc.co/verify. Or visit www.paytm-help.xyz today.");
        assertThat(e.webUrls()).containsExactly("https://paytm-kyc.co/verify", "bit.ly/kyc-upd", "www.paytm-help.xyz");
    }

    @Test
    void doesNotTreatEmailsVpasOrAmountsAsLinks() {
        var e = EntityExtractor.extract("Mail support@paytm.com, pay refunddesk99@okaxis Rs.9500 e.g. today. Thanks.Bye");
        assertThat(e.webUrls()).isEmpty();
        assertThat(e.vpas()).contains("refunddesk99@okaxis");
        assertThat(e.amounts()).contains("₹9500");
    }

    @Test
    void parsesUpiPaymentUri() {
        var e = EntityExtractor.extract("upi://pay?pa=sharmamedicals@paytm&pn=Sharma%20Medicals&am=250");
        assertThat(e.upiPayment()).containsEntry("payeeVpa", "sharmamedicals@paytm").containsEntry("amount", "250");
        assertThat(e.webUrls()).isEmpty();
    }
}
