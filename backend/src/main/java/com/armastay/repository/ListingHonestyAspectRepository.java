package com.armastay.repository;

import com.armastay.entity.ListingHonestyAspect;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ListingHonestyAspectRepository extends JpaRepository<ListingHonestyAspect, ListingHonestyAspect.Key> {

    /** Rows of published reports only, one query for a whole page of listings (no N+1). */
    @Query("SELECT a FROM ListingHonestyAspect a, ListingHonestyReport r WHERE r.roomId = a.roomId "
            + "AND r.status = com.armastay.entity.HonestyReportStatus.PUBLISHED AND a.roomId IN :roomIds")
    List<ListingHonestyAspect> findPublishedByRoomIds(@Param("roomIds") Collection<Long> roomIds);

    /** Listings that earn the "Checked by guests" badge (HonestRank.badge), one query per page. */
    @Query("SELECT r.roomId FROM ListingHonestyReport r WHERE r.roomId IN :roomIds AND r.status = com.armastay.entity.HonestyReportStatus.PUBLISHED "
            + "AND r.honestyIndex >= :minIndex AND (SELECT COUNT(a) FROM ListingHonestyAspect a "
            + "WHERE a.roomId = r.roomId AND a.status = com.armastay.honesty.ClaimStatus.CONFIRMED) >= :minConfirmed")
    java.util.Set<Long> findGuestChecked(@Param("roomIds") Collection<Long> roomIds, @Param("minIndex") int minIndex,
                                         @Param("minConfirmed") long minConfirmed);

    List<ListingHonestyAspect> findByRoomId(Long roomId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM ListingHonestyAspect a WHERE a.roomId = :roomId")
    void deleteByRoomId(@Param("roomId") Long roomId);
}
