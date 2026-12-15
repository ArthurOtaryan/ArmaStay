package com.armastay.repository;

import com.armastay.entity.ItinerarySagaStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ItinerarySagaStepRepository extends JpaRepository<ItinerarySagaStep, Long> {

    List<ItinerarySagaStep> findByItineraryIdOrderByIdAsc(Long itineraryId);
}
