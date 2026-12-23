package com.tdb.parking_backend.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "bookings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Booking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parking_window_id", nullable = false)
    private ParkingWindow parkingWindow;

    @Column(nullable = false, length = 100)
    private String pilgrimName;

    @Column(nullable = false, length = 15)
    private String phoneNumber;

    @Column(nullable = false)
    private int numberOfSpaces;

    @Column(name = "idempotency_key", length = 100, unique = true)
    private String idempotencyKey;

    @Column(name = "request_hash", length = 64)
    private String requestHash;

    @Generated
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<BookingVehicle> vehicles = new ArrayList<>();

    public Booking(ParkingWindow window, String pilgrimName, String phoneNumber, Set<String> numbers) {
        this(window, pilgrimName, phoneNumber, numbers, null, null);
    }

    public Booking(ParkingWindow window, String pilgrimName, String phoneNumber, Set<String> numbers,
                   String idempotencyKey, String requestHash) {
        this.parkingWindow = window;
        this.pilgrimName = pilgrimName;
        this.phoneNumber = phoneNumber;
        this.numberOfSpaces = numbers.size();
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        numbers.forEach(number -> vehicles.add(new BookingVehicle(this, number)));
    }
}
