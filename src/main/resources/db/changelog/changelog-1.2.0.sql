--liquibase formatted sql

--changeset parking:p3
ALTER TABLE bookings ADD COLUMN idempotency_key VARCHAR(100);
ALTER TABLE bookings ADD COLUMN request_hash VARCHAR(64);
ALTER TABLE bookings ADD CONSTRAINT uq_bookings_idempotency_key UNIQUE (idempotency_key);
ALTER TABLE bookings ADD CONSTRAINT chk_bookings_idempotency_pair
    CHECK ((idempotency_key IS NULL AND request_hash IS NULL)
        OR (idempotency_key IS NOT NULL AND request_hash IS NOT NULL));
