package com.armastay.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class StayBlockRequest {

    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
}
