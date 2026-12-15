package com.armastay.repository;

import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.Room;

import java.util.List;

public interface RoomRepositoryCustom {

    List<Room> searchRooms(RoomSearchCriteria criteria);

    long countRooms(RoomSearchCriteria criteria);

    /** Average rating per town, over every review of the approved listings. One query. */
    com.armastay.service.search.TownRatings townRatings();
}
