package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** An amenity the host ticked (code from resources/amenities/catalog.json, optional detail such as FREE or 100). */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "room_amenities")
@IdClass(RoomAmenityKey.class)
public class RoomAmenity {

    @Id
    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Id
    @Column(nullable = false, length = 40)
    private String code;

    @Column(length = 40)
    private String detail;
}
