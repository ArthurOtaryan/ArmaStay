package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HostThreadDTO {

    private Long id;
    private Long roomId;
    private String hotelName;
    private String roomType;
    private String city;
    private PropertyKind propertyKind;
    private String peerName;
    private String lastMessage;
    private LocalDateTime lastMessageAt;
    private long unreadCount;
    private Long bookingId;
    private String bookingConfirmationCode;
    private BookingStatus bookingStatus;
    private LocalDate checkInDate;
    private LocalDate checkOutDate;
}
