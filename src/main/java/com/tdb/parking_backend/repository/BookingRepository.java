package com.tdb.parking_backend.repository;

import com.tdb.parking_backend.entity.Booking;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    @Override
    @EntityGraph(attributePaths = "vehicles")
    Optional<Booking> findById(Long id);

    @EntityGraph(attributePaths = "vehicles")
    Optional<Booking> findByIdempotencyKey(String idempotencyKey);
}
