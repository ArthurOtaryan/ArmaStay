package com.armastay.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** Primary key of room_amenities and room_amenities_approved: one row per listing and amenity code. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomAmenityKey implements Serializable {
    private Long roomId;
    private String code;
}
