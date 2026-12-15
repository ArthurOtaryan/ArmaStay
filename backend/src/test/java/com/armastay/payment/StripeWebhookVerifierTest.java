package com.armastay.payment;

import com.stripe.net.Webhook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StripeWebhookVerifierTest {

    private static final String SECRET = "whsec_test_only";
    private final StripeWebhookVerifier verifier = new StripeWebhookVerifier();

    @BeforeEach
    void setSecret() {
        ReflectionTestUtils.setField(verifier, "webhookSecret", SECRET);
    }

    private static String event(String type, String apiVersion) {
        return "{\"id\":\"evt_1\",\"object\":\"event\",\"type\":\"" + type + "\",\"api_version\":\"" + apiVersion
                + "\",\"data\":{\"object\":{\"id\":\"pi_1\",\"object\":\"payment_intent\"}}}";
    }

    private static String sign(String payload) throws Exception {
        long now = System.currentTimeMillis() / 1000;
        return "t=" + now + ",v1=" + Webhook.Util.computeHmacSha256(SECRET, now + "." + payload);
    }

    @Test
    void aPaymentIsReadFromAnEventOfTheSameOrAnotherApiVersion() throws Exception {
        for (String version : new String[]{com.stripe.Stripe.API_VERSION, "2019-12-03"}) {
            String payload = event("payment_intent.succeeded", version);
            assertEquals("pi_1", verifier.succeededPaymentIntentId(payload, sign(payload)), version);
        }
    }

    @Test
    void otherEventsAndWrongSignaturesAreNotPayments() throws Exception {
        String other = event("payment_intent.created", "2019-12-03");
        assertNull(verifier.succeededPaymentIntentId(other, sign(other)));
        String paid = event("payment_intent.succeeded", "2019-12-03");
        assertThrows(IllegalArgumentException.class, () -> verifier.succeededPaymentIntentId(paid, sign(other)));
    }
}
