package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Snapshot of the amenities at the last approval; the moderation card shows the difference. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "room_amenities_approved")
@IdClass(RoomAmenityKey.class)
public class ApprovedRoomAmenity {

    @Id
    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Id
    @Column(nullable = false, length = 40)
    private String code;

    @Column(length = 40)
    private String detail;
}
