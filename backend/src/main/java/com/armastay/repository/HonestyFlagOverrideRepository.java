package com.armastay.repository;

import com.armastay.entity.HonestyFlagOverride;
import com.armastay.entity.HonestyOverrideAction;
import com.armastay.honesty.HonestyAspect;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HonestyFlagOverrideRepository extends JpaRepository<HonestyFlagOverride, Long> {

    List<HonestyFlagOverride> findByRoomIdOrderByCreatedAtDesc(Long roomId);

    Optional<HonestyFlagOverride> findFirstByRoomIdAndAspectAndActionOrderByCreatedAtDesc(
            Long roomId, HonestyAspect aspect, HonestyOverrideAction action);
}
