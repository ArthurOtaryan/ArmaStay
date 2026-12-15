package com.armastay.repository;

import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ListingHonestyReportRepository extends JpaRepository<ListingHonestyReport, Long> {

    List<ListingHonestyReport> findByStatusOrderByGeneratedAtDesc(HonestyReportStatus status);

    /** Listings where only the newcomer factors took a flag away (admin queue). */
    List<ListingHonestyReport> findByNewcomerCheckTrueOrderByGeneratedAtAsc();

    /** Drafts whose host grace period is over (for the daily publishing job). */
    List<ListingHonestyReport> findByStatusAndPublishAfterLessThanEqual(HonestyReportStatus status, LocalDate date);
}
