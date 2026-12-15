package com.armastay.repository;

import com.armastay.entity.Hotel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HotelRepository extends JpaRepository<Hotel, Long> {

    Optional<Hotel> findByNameAndCity(String name, String city);

    List<Hotel> findAllByOrderByNameAsc();
}
