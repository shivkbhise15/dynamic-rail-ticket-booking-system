ALTER TABLE booking ADD COLUMN request_fingerprint CHAR(64);
UPDATE booking SET request_fingerprint = repeat('0', 64) WHERE request_fingerprint IS NULL;
ALTER TABLE booking ALTER COLUMN request_fingerprint SET NOT NULL;
ALTER TABLE booking_passenger ADD CONSTRAINT uq_booking_passenger_seat UNIQUE (booking_id, seat_id);
ALTER TABLE seat_reservation ADD CONSTRAINT uq_booking_reserved_seat UNIQUE (booking_id, seat_id);
