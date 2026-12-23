package com.tdb.parking_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

@Entity
@Table(name = "parking_windows")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParkingWindow {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String groundCode;

    @Column(name = "parking_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false)
    private int remainingSpaces;

    @Generated private LocalDateTime createdAt;

    @OneToMany(mappedBy = "parkingWindow")
    private List<Booking> bookings = new ArrayList<>();

    public ParkingWindow(String groundCode, LocalDate date, LocalTime startTime, int capacity) {
        this.groundCode = groundCode;
        this.date = date;
        this.startTime = startTime;
        this.capacity = capacity;
        this.remainingSpaces = capacity;
    }

    public boolean reserve(int spaces) {
        if (spaces <= 0 || spaces > remainingSpaces) {
            return false;
        }
        remainingSpaces -= spaces;
        return true;
    }

    public boolean release(int spaces) {
        if (spaces <= 0 || spaces > capacity - remainingSpaces) {
            return false;
        }
        remainingSpaces += spaces;
        return true;
    }

    public boolean hasStarted(LocalDateTime now) {
        return !now.isBefore(LocalDateTime.of(date, startTime));
    }
}
