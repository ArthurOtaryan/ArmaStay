package com.armastay.payment;

import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StripePaymentProviderTest {

    @Test
    void stripeTestAdapterChargesUsdNotAmd() {
        StripePaymentProvider provider = new StripePaymentProvider();
        assertEquals("usd", StripePaymentProvider.CHARGE_CURRENCY);
        assertEquals("usd", provider.chargeCurrency());
        assertEquals(StripePaymentProvider.CHARGE_CURRENCY, provider.chargeCurrency());
    }

    @Test
    void sameAmountForAnotherOperationIsANewRefundAndARepeatIsTheSameOne() {
        try (MockedStatic<Refund> stripe = mockStatic(Refund.class)) {
            stripe.when(() -> Refund.create(any(RefundCreateParams.class), any(RequestOptions.class))).thenReturn(new Refund());
            StripePaymentProvider provider = new StripePaymentProvider();
            provider.refund("pi_1", 10000L, "leg-3");
            provider.refund("pi_1", 10000L, "leg-1");
            provider.refund("pi_1", 10000L, "leg-1");

            ArgumentCaptor<RequestOptions> options = ArgumentCaptor.forClass(RequestOptions.class);
            stripe.verify(() -> Refund.create(any(RefundCreateParams.class), options.capture()), times(3));
            assertEquals(List.of("refund-pi_1-leg-3", "refund-pi_1-leg-1", "refund-pi_1-leg-1"),
                    options.getAllValues().stream().map(RequestOptions::getIdempotencyKey).toList());
        }
    }

    @Test
    void aPaymentThatHasJustSucceededIsNotReportedAsCancelled() throws Exception {
        PaymentIntent paid = mock(PaymentIntent.class);
        when(paid.getStatus()).thenReturn("succeeded");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_1")).thenReturn(paid);
            assertThrows(IllegalStateException.class, () -> new StripePaymentProvider().cancelOpenPayment("pi_1"));
        }
        verify(paid, never()).cancel();
    }
}
