package com.armastay.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class PaymentIntentRequest {

    private Long roomId;
    private LocalDate checkInDate;
    private LocalDate checkOutDate;
    private int numOfAdults;
    private int numOfChildren;
    /** Optional: the event the guest travels for (checked by EventBookingLink). */
    private Long linkedEventId;
}
