package com.armastay.dto;

public enum RoomSearchSortBy {
    ROOM_PRICE,
    AVG_RATING,
    ID,
    DISTANCE,
    /** "Checked by guests" (PRD-1): {@link com.armastay.service.search.HonestRank}. Search page only. */
    GUEST_CHECKED
}
