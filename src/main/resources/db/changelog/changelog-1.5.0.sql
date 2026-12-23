--liquibase formatted sql

--changeset parking:p5-per-ground-counters
CREATE TABLE receipt_sequences (
    ground_code VARCHAR(20) NOT NULL,
    receipt_year INT NOT NULL,
    last_sequence BIGINT NOT NULL CHECK (last_sequence >= 0),
    PRIMARY KEY (ground_code, receipt_year)
);

-- Preserve all issued numbers, including cancelled bookings, when upgrading.
INSERT INTO receipt_sequences (ground_code, receipt_year, last_sequence)
SELECT w.ground_code, b.receipt_year, MAX(b.receipt_sequence)
FROM bookings b JOIN parking_windows w ON w.id = b.parking_window_id
GROUP BY w.ground_code, b.receipt_year;

DROP TABLE receipt_allocation_lock;
