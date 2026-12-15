package com.armastay.payment;

public record PaymentSession(String paymentIntentId, String clientSecret) {
}
