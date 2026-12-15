package com.armastay.repository;

import com.armastay.entity.ItineraryLeg;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ItineraryLegRepository extends JpaRepository<ItineraryLeg, Long> {

    List<ItineraryLeg> findByItineraryIdOrderBySeqAsc(Long itineraryId);
}
