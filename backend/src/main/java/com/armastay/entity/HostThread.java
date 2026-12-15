package com.armastay.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

@Data
@Entity
@Table(
        name = "host_threads",
        uniqueConstraints = @UniqueConstraint(name = "uk_host_threads_guest_room", columnNames = {"guest_id", "room_id"}),
        indexes = @Index(name = "idx_host_threads_host_last", columnList = "host_id, last_message_at")
)
public class HostThread {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "guest_id", nullable = false)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private User guest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "host_id", nullable = false)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private User host;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private Room room;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "last_message_at", nullable = false)
    private LocalDateTime lastMessageAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (lastMessageAt == null) {
            lastMessageAt = now;
        }
    }
}
