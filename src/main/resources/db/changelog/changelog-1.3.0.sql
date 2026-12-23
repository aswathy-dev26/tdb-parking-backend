--liquibase formatted sql

--changeset parking:p4
ALTER TABLE bookings ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED';
ALTER TABLE bookings ADD COLUMN cancelled_at TIMESTAMP;
ALTER TABLE bookings ADD CONSTRAINT chk_bookings_status
    CHECK (status IN ('CONFIRMED', 'CANCELLED'));
ALTER TABLE bookings ADD CONSTRAINT chk_bookings_cancellation_state
    CHECK ((status = 'CONFIRMED' AND cancelled_at IS NULL)
        OR (status = 'CANCELLED' AND cancelled_at IS NOT NULL));
