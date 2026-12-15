package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;

@Data
@Entity
@Table(name = "hotels", uniqueConstraints = @UniqueConstraint(name = "uk_hotels_name_city", columnNames = {"name", "city"}))
public class Hotel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String city;
    private String address;
    private Double latitude;
    private Double longitude;

    @OneToMany(mappedBy = "hotel")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<Room> rooms = new ArrayList<>();
}
