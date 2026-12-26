ALTER TABLE payment ADD COLUMN request_fingerprint CHAR(64);
UPDATE payment SET request_fingerprint = repeat('0', 64) WHERE request_fingerprint IS NULL;
ALTER TABLE payment ALTER COLUMN request_fingerprint SET NOT NULL;

CREATE TABLE payment_callback_event (
    callback_key VARCHAR(128) PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment(id),
    callback_status VARCHAR(16) NOT NULL CHECK (callback_status IN ('SUCCEEDED','FAILED','TIMED_OUT')),
    received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_payment_callback_payment ON payment_callback_event(payment_id, received_at);
