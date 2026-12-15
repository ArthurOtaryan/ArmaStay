package com.armastay.repository;

import com.armastay.entity.RoomProtectionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomProtectionLogRepository extends JpaRepository<RoomProtectionLog, Long> {

    List<RoomProtectionLog> findByRoomIdOrderByChangedAtAscIdAsc(Long roomId);
}
