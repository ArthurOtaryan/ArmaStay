package com.armastay.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSummary {

    private long pendingListings;
    private long awaitingPayment;
    private long confirmedThisWeek;
}
