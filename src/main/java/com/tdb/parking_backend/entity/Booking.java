package com.tdb.parking_backend.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

@Entity
@Table(name = "bookings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Booking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 60)
    private String receiptNumber;

    @Column(nullable = false, updatable = false)
    private Integer receiptYear;

    @Column(nullable = false, updatable = false)
    private Long receiptSequence;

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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status = BookingStatus.CONFIRMED;

    private LocalDateTime cancelledAt;

    @Generated private LocalDateTime createdAt;

    @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<BookingVehicle> vehicles = new ArrayList<>();

    public Booking(
            ParkingWindow window, String pilgrimName, String phoneNumber, Set<String> numbers) {
        this(window, pilgrimName, phoneNumber, numbers, null, null);
    }

    public Booking(
            ParkingWindow window,
            String pilgrimName,
            String phoneNumber,
            Set<String> numbers,
            String idempotencyKey,
            String requestHash) {
        this.parkingWindow = window;
        this.pilgrimName = pilgrimName;
        this.phoneNumber = phoneNumber;
        this.numberOfSpaces = numbers.size();
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.status = BookingStatus.CONFIRMED;
        numbers.forEach(number -> vehicles.add(new BookingVehicle(this, number)));
    }

    public void assignReceipt(int year, long sequence) {
        if (receiptNumber != null) {
            throw new IllegalStateException("Receipt already assigned");
        }
        receiptYear = year;
        receiptSequence = sequence;
        receiptNumber =
                String.format(
                        Locale.ROOT,
                        "%s/%d-%02d/%06d",
                        parkingWindow.getGroundCode(),
                        year,
                        (year + 1) % 100,
                        sequence);
    }

    public boolean cancel(LocalDateTime cancelledAt) {
        if (this.status == BookingStatus.CANCELLED) {
            return false;
        }
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
        return true;
    }
}
