package com.armastay.repository;

import com.armastay.entity.ListingClaim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ListingClaimRepository extends JpaRepository<ListingClaim, Long> {

    List<ListingClaim> findByRoomIdOrderByIdAsc(Long roomId);

    void deleteByRoomId(Long roomId);
}
