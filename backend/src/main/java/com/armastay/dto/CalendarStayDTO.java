package com.armastay.dto;

import com.armastay.entity.BookingStatus;
import lombok.Data;

import java.time.LocalDate;

@Data
public class CalendarStayDTO {

    private LocalDate checkInDate;
    private LocalDate checkOutDate;
    private BookingStatus status;
    private String bookingConfirmationCode;
}
