package com.armastay.dto;

import com.armastay.entity.Booking;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class CreateBookingRequest {

    @NotNull(message = "check in date is required")
    private LocalDate checkInDate;

    @NotNull(message = "check out date is required")
    @Future(message = "check out date must be in the future")
    private LocalDate checkOutDate;

    @Min(value = 1, message = "Number of adults must not be less that 1")
    private int numOfAdults = 1;

    @Min(value = 0, message = "Number of children must not be less that 0")
    private int numOfChildren = 0;

    /** Optional: the event the guest travels for (checked by EventBookingLink). */
    private Long linkedEventId;

    public Booking toEntity() {
        Booking booking = new Booking();
        booking.setCheckInDate(checkInDate);
        booking.setCheckOutDate(checkOutDate);
        booking.setNumOfAdults(Math.max(1, numOfAdults));
        booking.setNumOfChildren(Math.max(0, numOfChildren));
        booking.setLinkedEventId(linkedEventId);
        return booking;
    }
}
