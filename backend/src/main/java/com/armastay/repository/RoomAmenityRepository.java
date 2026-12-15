package com.armastay.repository;

import com.armastay.entity.RoomAmenity;
import com.armastay.entity.RoomAmenityKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface RoomAmenityRepository extends JpaRepository<RoomAmenity, RoomAmenityKey> {

    List<RoomAmenity> findByRoomId(Long roomId);

    /** One query for a whole page of search cards (no N+1). */
    List<RoomAmenity> findByRoomIdIn(Collection<Long> roomIds);

    @Modifying
    @Query("DELETE FROM RoomAmenity a WHERE a.roomId = :roomId")
    void deleteByRoomId(@Param("roomId") Long roomId);
}
