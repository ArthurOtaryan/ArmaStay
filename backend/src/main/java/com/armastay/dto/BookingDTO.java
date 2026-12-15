package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import com.armastay.entity.BookingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BookingDTO {

    private Long id;
    private LocalDate checkInDate;
    private LocalDate checkOutDate;
    private int numOfAdults;
    private int numOfChildren;
    private int totalNumOfGuest;
    private String bookingConfirmationCode;
    private BigDecimal totalPrice;
    private BigDecimal discount;
    private String paymentIntentId;
    private BookingStatus status;
    /** The event the guest travels for (EVP-2) and whether the listing's event protection covered it at booking time. */
    private Long linkedEventId;
    private boolean eventProtected;
    private Instant createdAt;
    private UserDTO user;
    private RoomDTO room;
}


