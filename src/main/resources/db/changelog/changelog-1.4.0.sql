--liquibase formatted sql

--changeset parking:p5
-- A transactional mutex serializes allocations, including first use of a ground/year.
CREATE TABLE receipt_allocation_lock (id INT PRIMARY KEY, revision BIGINT NOT NULL);
INSERT INTO receipt_allocation_lock VALUES (1, 0);
ALTER TABLE bookings ADD COLUMN receipt_year INT;
ALTER TABLE bookings ADD COLUMN receipt_sequence BIGINT;
ALTER TABLE bookings ADD COLUMN receipt_number VARCHAR(60);

-- Historical timestamps are local application timestamps. Include cancelled bookings.
UPDATE bookings b SET receipt_year = EXTRACT(YEAR FROM created_at) -
    CASE WHEN EXTRACT(MONTH FROM created_at) < 4 THEN 1 ELSE 0 END;
UPDATE bookings b SET receipt_sequence = (
    SELECT COUNT(*) FROM bookings older
    JOIN parking_windows ow ON ow.id = older.parking_window_id
    JOIN parking_windows bw ON bw.id = b.parking_window_id
    WHERE ow.ground_code = bw.ground_code AND older.receipt_year = b.receipt_year
      AND (older.created_at < b.created_at OR (older.created_at = b.created_at AND older.id <= b.id))
);
UPDATE bookings b SET receipt_number =
    (SELECT ground_code FROM parking_windows WHERE id = b.parking_window_id)
    || '/' || CAST(receipt_year AS VARCHAR) || '-' || RIGHT(CAST(receipt_year + 1 AS VARCHAR), 2)
    || '/' || CASE WHEN receipt_sequence < 1000000 THEN LPAD(CAST(receipt_sequence AS VARCHAR), 6, '0')
                  ELSE CAST(receipt_sequence AS VARCHAR) END;
ALTER TABLE bookings ADD CONSTRAINT uq_receipt_number UNIQUE (receipt_number);
ALTER TABLE bookings ADD CONSTRAINT chk_receipt_fields CHECK (
    (receipt_number IS NULL AND receipt_year IS NULL AND receipt_sequence IS NULL) OR
    (receipt_number IS NOT NULL AND receipt_year IS NOT NULL AND receipt_sequence > 0));

ALTER TABLE bookings ALTER COLUMN receipt_number SET NOT NULL;
ALTER TABLE bookings ALTER COLUMN receipt_year SET NOT NULL;
ALTER TABLE bookings ALTER COLUMN receipt_sequence SET NOT NULL;
CREATE INDEX idx_bookings_receipt_year ON bookings (receipt_year, parking_window_id, receipt_sequence);
