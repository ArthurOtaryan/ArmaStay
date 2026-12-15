package com.armastay.payment;

/**
 * @param cardFingerprint the provider's own id of the card (the same card gives the same value); never the card number,
 *                        null when the payment was not made with a card or the provider gives none
 */
public record PaymentCharge(String id, String status, long amountCents, String cardFingerprint) {

    public PaymentCharge(String id, String status, long amountCents) {
        this(id, status, amountCents, null);
    }

    /** Without the fingerprint, so it never reaches a log. */
    @Override
    public String toString() {
        return "PaymentCharge[id=" + id + ", status=" + status + ", amountCents=" + amountCents + "]";
    }

    public boolean succeeded() {
        return "succeeded".equalsIgnoreCase(status);
    }
}
