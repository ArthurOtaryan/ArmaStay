package com.armastay.dto;

import lombok.Data;

import java.util.List;

@Data
public class ListingCalendarDTO {

    private Long roomId;
    private int year;
    private int month;
    private int occupiedNightCount;
    private int nightsInMonth;
    private double occupancyPercent;
    private List<String> occupiedDates;
    private List<String> blockedDates;
    private List<CalendarStayDTO> stays;
    private List<CalendarStayDTO> upcomingCheckIns;
    private List<StayBlockDTO> blocks;
}
