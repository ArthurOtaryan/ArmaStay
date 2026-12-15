package com.armastay.service.implementations;

import com.armastay.payment.PaymentProvider;
import com.armastay.payment.PaymentSession;
import com.armastay.payment.StripePaymentProvider;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Compatibility facade. New payment code should use {@link PaymentProvider}.
 */
@Service
public class StripeService {

    private final StripePaymentProvider stripePaymentProvider;

    public StripeService(StripePaymentProvider stripePaymentProvider) {
        this.stripePaymentProvider = stripePaymentProvider;
    }

    public String createPaymentIntent(Long amount) {
        PaymentSession session = stripePaymentProvider.createPayment(amount, Map.of());
        return session.clientSecret();
    }
}
