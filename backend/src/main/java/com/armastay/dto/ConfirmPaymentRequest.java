package com.armastay.dto;

import lombok.Data;

@Data
public class ConfirmPaymentRequest {

    private String paymentIntentId;
}
