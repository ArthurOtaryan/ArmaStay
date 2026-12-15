package com.armastay.repository;

import com.armastay.entity.ReviewTaggingState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewTaggingStateRepository extends JpaRepository<ReviewTaggingState, Long> {

    List<ReviewTaggingState> findByRoomId(Long roomId);
}
