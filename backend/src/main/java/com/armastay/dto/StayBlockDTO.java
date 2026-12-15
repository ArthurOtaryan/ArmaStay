package com.armastay.dto;

import com.armastay.entity.StayBlockReason;
import lombok.Data;

import java.time.LocalDate;

@Data
public class StayBlockDTO {

    private Long id;
    private LocalDate startDate;
    private LocalDate endDate;
    private StayBlockReason reason;
    private int nightCount;
}
