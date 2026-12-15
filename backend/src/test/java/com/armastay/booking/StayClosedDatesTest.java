package com.armastay.booking;

import com.armastay.dto.ListingCalendarDTO;
import com.armastay.entity.StayBlock;
import com.armastay.entity.StayBlockReason;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StayClosedDatesTest {

    @Test
    void blockedNightsUseInclusiveStartAndExclusiveEnd() {
        StayBlock block = closed(LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 13));

        assertEquals(List.of(
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 11),
                LocalDate.of(2026, 10, 12)
        ), StayClosedDates.blockedNights(List.of(block), YearMonth.of(2026, 10)));
        assertEquals(3, StayClosedDates.nightCount(block.getStartDate(), block.getEndDate()));
    }

    @Test
    void checkoutMorningIsFreeForANewStay() {
        StayBlock renovation = closed(LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 17));

        assertTrue(StayClosedDates.overlapsAny(
                LocalDate.of(2026, 10, 16), LocalDate.of(2026, 10, 18), List.of(renovation)));
        assertFalse(StayClosedDates.overlapsAny(
                LocalDate.of(2026, 10, 17), LocalDate.of(2026, 10, 20), List.of(renovation)));
    }

    @Test
    void calendarListsClosedNightsWithoutChangingOccupancyPercent() {
        ListingCalendarDTO calendar = new ListingCalendarDTO();
        calendar.setYear(2026);
        calendar.setMonth(10);
        calendar.setOccupancyPercent(6.5);
        StayClosedDates.applyToCalendar(calendar, List.of(
                closed(LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 12))
        ));

        assertEquals(List.of("2026-10-10", "2026-10-11"), calendar.getBlockedDates());
        assertEquals(1, calendar.getBlocks().size());
        assertEquals(StayBlockReason.RENOVATION, calendar.getBlocks().get(0).getReason());
        assertEquals(6.5, calendar.getOccupancyPercent());
    }

    private StayBlock closed(LocalDate start, LocalDate end) {
        StayBlock block = new StayBlock();
        block.setId(3L);
        block.setStartDate(start);
        block.setEndDate(end);
        block.setReason(StayBlockReason.RENOVATION);
        return block;
    }
}
