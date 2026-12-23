package com.tdb.parking_backend.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "booking_vehicles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingVehicle {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(nullable = false, length = 20)
    private String vehicleNumber;

    BookingVehicle(Booking booking, String vehicleNumber) {
        this.booking = booking;
        this.vehicleNumber = vehicleNumber;
    }
}
