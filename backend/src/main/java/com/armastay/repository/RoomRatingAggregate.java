package com.armastay.repository;

public interface RoomRatingAggregate {

    Long getRoomId();

    Double getAvgRating();

    Long getReviewCount();
}
