package com.armastay.repository;

import com.armastay.entity.ApprovedRoomAmenity;
import com.armastay.entity.RoomAmenityKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ApprovedRoomAmenityRepository extends JpaRepository<ApprovedRoomAmenity, RoomAmenityKey> {

    List<ApprovedRoomAmenity> findByRoomId(Long roomId);

    @Modifying
    @Query("DELETE FROM ApprovedRoomAmenity a WHERE a.roomId = :roomId")
    void deleteByRoomId(@Param("roomId") Long roomId);
}
