package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.armastay.entity.BookingStatus;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HostThreadMessageDTO {

    private Long id;
    private Long threadId;
    private Long senderId;
    private boolean mine;
    private boolean systemNote;
    /** Event protection note (EVP-4/5): what happened and the event it is about; dates are the new stay, if any. */
    private String eventNoteKind;
    private String eventTitle;
    private String content;
    private BookingStatus bookingStatus;
    private LocalDate checkInDate;
    private LocalDate checkOutDate;
    private String bookingConfirmationCode;
    private LocalDateTime createdAt;
}
