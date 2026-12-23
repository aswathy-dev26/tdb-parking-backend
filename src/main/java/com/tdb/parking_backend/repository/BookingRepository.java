package com.tdb.parking_backend.repository;

import com.tdb.parking_backend.entity.Booking;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    @Override
    @EntityGraph(attributePaths = "vehicles")
    Optional<Booking> findById(Long id);

    @EntityGraph(attributePaths = "vehicles")
    Optional<Booking> findByIdempotencyKey(String idempotencyKey);

    @Query("select b.parkingWindow.id from Booking b where b.id = :id")
    Optional<Long> findWindowIdById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "vehicles")
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findForCancellation(@Param("id") Long id);
}
