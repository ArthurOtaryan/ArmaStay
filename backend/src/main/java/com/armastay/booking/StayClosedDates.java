package com.armastay.booking;

import com.armastay.dto.ListingCalendarDTO;
import com.armastay.dto.StayBlockDTO;
import com.armastay.entity.StayBlock;
import com.armastay.entity.StayBlockReason;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Host-closed nights. Same occupancy interval as bookings: check-in inclusive, checkout exclusive.
 */
public final class StayClosedDates {

    public static final int MAX_NIGHTS = 90;

    private StayClosedDates() {
    }

    public static boolean rangesOverlap(LocalDate aStart, LocalDate aEnd, LocalDate bStart, LocalDate bEnd) {
        if (aStart == null || aEnd == null || bStart == null || bEnd == null) {
            return false;
        }
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    public static int nightCount(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || !startDate.isBefore(endDate)) {
            return 0;
        }
        return (int) java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate);
    }

    public static List<LocalDate> blockedNights(List<StayBlock> blocks, YearMonth month) {
        if (blocks == null || month == null) {
            return List.of();
        }
        TreeSet<LocalDate> nights = new TreeSet<>();
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.plusMonths(1).atDay(1);
        for (StayBlock block : blocks) {
            if (block == null) {
                continue;
            }
            LocalDate start = block.getStartDate();
            LocalDate end = block.getEndDate();
            if (start == null || end == null || !start.isBefore(end)) {
                continue;
            }
            LocalDate day = start.isBefore(monthStart) ? monthStart : start;
            LocalDate last = end.isAfter(monthEnd) ? monthEnd : end;
            while (day.isBefore(last)) {
                nights.add(day);
                day = day.plusDays(1);
            }
        }
        return List.copyOf(nights);
    }

    public static boolean overlapsAny(LocalDate startDate, LocalDate endDate, List<StayBlock> blocks) {
        if (blocks == null) {
            return false;
        }
        return blocks.stream().anyMatch(block -> block != null
                && rangesOverlap(startDate, endDate, block.getStartDate(), block.getEndDate()));
    }

    public static StayBlockDTO toDto(StayBlock block) {
        StayBlockDTO dto = new StayBlockDTO();
        if (block == null) {
            return dto;
        }
        dto.setId(block.getId());
        dto.setStartDate(block.getStartDate());
        dto.setEndDate(block.getEndDate());
        dto.setReason(block.getReason() != null ? block.getReason() : StayBlockReason.RENOVATION);
        dto.setNightCount(nightCount(block.getStartDate(), block.getEndDate()));
        return dto;
    }

    public static void applyToCalendar(ListingCalendarDTO calendar, List<StayBlock> blocks) {
        if (calendar == null) {
            return;
        }
        YearMonth month = YearMonth.of(calendar.getYear(), calendar.getMonth());
        calendar.setBlockedDates(blockedNights(blocks, month).stream().map(LocalDate::toString).toList());
        if (blocks == null) {
            calendar.setBlocks(List.of());
            return;
        }
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.plusMonths(1).atDay(1);
        List<StayBlockDTO> visible = new ArrayList<>();
        for (StayBlock block : blocks) {
            if (block == null) {
                continue;
            }
            if (rangesOverlap(block.getStartDate(), block.getEndDate(), monthStart, monthEnd)) {
                visible.add(toDto(block));
            }
        }
        calendar.setBlocks(List.copyOf(visible));
    }
}
