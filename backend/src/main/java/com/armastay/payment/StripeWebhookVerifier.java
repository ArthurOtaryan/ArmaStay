package com.armastay.payment;

import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class StripeWebhookVerifier {

    @Value("${stripe.webhook.secret:}")
    private String webhookSecret;

    public boolean isConfigured() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    public String succeededPaymentIntentId(String payload, String signatureHeader) {
        if (!isConfigured()) {
            throw new IllegalStateException("Stripe webhook secret is not configured");
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, signatureHeader, webhookSecret);
        } catch (SignatureVerificationException e) {
            throw new IllegalArgumentException("Invalid Stripe signature", e);
        }
        if (!"payment_intent.succeeded".equals(event.getType())) {
            return null;
        }
        StripeObject stripeObject = event.getDataObjectDeserializer().getObject().orElse(null);
        if (stripeObject == null) {
            // Empty when the account's API version differs from the SDK's. Ignoring the event would lose the payment.
            // Only the id is used; the payment itself is then read from Stripe.
            try {
                stripeObject = event.getDataObjectDeserializer().deserializeUnsafe();
            } catch (EventDataObjectDeserializationException e) {
                throw new IllegalArgumentException("Unreadable Stripe event " + event.getId(), e);
            }
        }
        return stripeObject instanceof PaymentIntent paymentIntent ? paymentIntent.getId() : null;
    }
}
