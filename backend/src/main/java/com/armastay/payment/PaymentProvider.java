package com.armastay.payment;

import java.util.Map;

public interface PaymentProvider {

    String chargeCurrency();

    PaymentSession createPayment(long amountCents, Map<String, String> metadata);

    PaymentCharge getCharge(String paymentIntentId);

    PaymentRefund refund(String paymentIntentId);

    /**
     * Partial refund of {@code amountCents}; the rest of the charge stays with the host.
     *
     * @param operation what is refunded, e.g. "booking-5-cancel". A repeat of the same operation returns the same
     *                  refund; a different operation is a new refund, even when the amount is the same
     */
    PaymentRefund refund(String paymentIntentId, long amountCents, String operation);

    /** Makes an unpaid payment unpayable. Throws when it cannot be cancelled, also when it has just succeeded. */
    default void cancelOpenPayment(String paymentIntentId) {
    }
}
