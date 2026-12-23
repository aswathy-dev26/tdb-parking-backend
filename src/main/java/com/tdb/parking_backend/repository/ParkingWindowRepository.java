package com.tdb.parking_backend.repository;

import com.tdb.parking_backend.entity.ParkingWindow;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface ParkingWindowRepository extends JpaRepository<ParkingWindow, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from ParkingWindow w where w.id = :id")
    Optional<ParkingWindow> findForBooking(Long id);
}
