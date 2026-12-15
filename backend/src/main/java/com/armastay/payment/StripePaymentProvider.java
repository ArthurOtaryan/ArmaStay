package com.armastay.payment;

import com.stripe.Stripe;
import com.stripe.net.RequestOptions;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

@Slf4j
@Service
public class StripePaymentProvider implements PaymentProvider {

    public static final String CHARGE_CURRENCY = "usd";

    @Value("${stripe.secret.key}")
    private String stripeSecretKey;

    @PostConstruct
    public void init() {
        Stripe.apiKey = stripeSecretKey;
        Stripe.setConnectTimeout(10_000);
        Stripe.setReadTimeout(20_000);
        // On a dropped connection the SDK retries POSTs with its own idempotency key,
        // so a timeout cannot create a second PaymentIntent or refund.
        Stripe.setMaxNetworkRetries(2);
        log.info("Stripe payment provider initialized");
    }

    @Override
    public String chargeCurrency() {
        return CHARGE_CURRENCY;
    }

    @Override
    public PaymentSession createPayment(long amountCents, Map<String, String> metadata) {
        try {
            PaymentIntentCreateParams.Builder builder = PaymentIntentCreateParams.builder()
                    .setAmount(amountCents)
                    .setCurrency(CHARGE_CURRENCY)
                    .setAutomaticPaymentMethods(
                            PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                                    .setEnabled(true)
                                    .build()
                    );
            if (metadata != null) {
                metadata.forEach(builder::putMetadata);
            }
            PaymentIntent paymentIntent = PaymentIntent.create(builder.build());
            log.info("Payment intent created: {}", paymentIntent.getId());
            return new PaymentSession(paymentIntent.getId(), paymentIntent.getClientSecret());
        } catch (StripeException e) {
            log.error("Stripe error while creating payment intent: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to create payment", e);
        }
    }

    @Override
    public PaymentCharge getCharge(String paymentIntentId) {
        try {
            PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId,
                    com.stripe.param.PaymentIntentRetrieveParams.builder().addExpand("latest_charge").build(), null);
            long amount = paymentIntent.getAmount() == null ? 0L : paymentIntent.getAmount();
            return new PaymentCharge(paymentIntent.getId(), paymentIntent.getStatus(), amount, cardFingerprint(paymentIntent));
        } catch (Exception e) {
            log.error("Error retrieving payment intent {}: {}", paymentIntentId, e.getMessage(), e);
            return null;
        }
    }

    /** Only for the review trust layer (TRU-1): a payment never depends on it, so anything missing is null. */
    static String cardFingerprint(PaymentIntent paymentIntent) {
        try {
            com.stripe.model.Charge charge = paymentIntent.getLatestChargeObject();
            return charge == null || charge.getPaymentMethodDetails() == null || charge.getPaymentMethodDetails().getCard() == null
                    ? null : charge.getPaymentMethodDetails().getCard().getFingerprint();
        } catch (RuntimeException exception) {
            return null;
        }
    }

    @Override
    public PaymentRefund refund(String paymentIntentId) {
        try {
            PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId);
            log.info("Payment intent status before refund: {}, amount: {}",
                    paymentIntent.getStatus(),
                    paymentIntent.getAmount());
            // One full refund per PaymentIntent: a repeated cancel returns the same refund instead of failing.
            Refund refund = Refund.create(RefundCreateParams.builder()
                    .setPaymentIntent(paymentIntentId)
                    .build(), idempotent("refund-" + paymentIntentId + "-full"));
            log.info("Refund processed: {} status {}", refund.getId(), refund.getStatus());
            return new PaymentRefund(refund.getId(), refund.getAmount(), refund.getStatus());
        } catch (StripeException e) {
            log.error("Stripe error while processing refund: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to refund payment", e);
        }
    }

    @Override
    public PaymentRefund refund(String paymentIntentId, long amountCents, String operation) {
        try {
            Refund refund = Refund.create(RefundCreateParams.builder()
                    .setPaymentIntent(paymentIntentId)
                    .setAmount(amountCents)
                    .build(), idempotent("refund-" + paymentIntentId + "-" + operation));
            log.info("Partial refund processed: {} amount {} status {}", refund.getId(), amountCents, refund.getStatus());
            return new PaymentRefund(refund.getId(), refund.getAmount(), refund.getStatus());
        } catch (StripeException e) {
            log.error("Stripe error while processing partial refund: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to refund payment", e);
        }
    }

    @Override
    public void cancelOpenPayment(String paymentIntentId) {
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return;
        }
        try {
            PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId);
            String status = paymentIntent.getStatus();
            if (status == null || "canceled".equalsIgnoreCase(status)) {
                return;
            }
            if ("succeeded".equalsIgnoreCase(status)) {
                // Paid after the caller last looked: releasing the hold now would keep the money without a stay.
                throw new IllegalStateException("Payment " + paymentIntentId + " has just succeeded");
            }
            paymentIntent.cancel();
            log.info("Canceled open payment intent {}", paymentIntentId);
        } catch (StripeException e) {
            String message = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            if (message.contains("already canceled") || message.contains("already cancelled")) {
                log.info("Payment intent {} already canceled", paymentIntentId);
                return;
            }
            log.error("Stripe error while canceling payment intent {}: {}", paymentIntentId, e.getMessage(), e);
            throw new IllegalStateException("Failed to cancel payment", e);
        }
    }

    private static RequestOptions idempotent(String key) {
        return RequestOptions.builder().setIdempotencyKey(key).build();
    }
}
