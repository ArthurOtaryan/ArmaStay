package com.armastay.repository;

import com.armastay.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);

    @EntityGraph(attributePaths = {"bookings", "bookings.room", "bookings.room.owner"})
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdWithBookings(@Param("id") Long id);
}
