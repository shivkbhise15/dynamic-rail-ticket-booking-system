CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE user_account (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'PASSENGER' CHECK (role IN ('PASSENGER','ADMIN')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_account_email UNIQUE (email)
);
CREATE TABLE passenger_profile (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES user_account(id),
    full_name VARCHAR(160) NOT NULL,
    phone VARCHAR(32),
    date_of_birth DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE station (
    id UUID PRIMARY KEY,
    code VARCHAR(10) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    city VARCHAR(120) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE train (
    id UUID PRIMARY KEY,
    train_number VARCHAR(20) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE train_stop (
    id UUID PRIMARY KEY,
    train_id UUID NOT NULL REFERENCES train(id),
    station_id UUID NOT NULL REFERENCES station(id),
    stop_order INTEGER NOT NULL CHECK (stop_order >= 0),
    arrival_time TIME,
    departure_time TIME,
    day_offset SMALLINT NOT NULL DEFAULT 0 CHECK (day_offset >= 0),
    UNIQUE (train_id, stop_order),
    UNIQUE (train_id, station_id)
);
CREATE INDEX ix_train_stop_station ON train_stop(station_id, train_id);

CREATE TABLE coach (
    id UUID PRIMARY KEY,
    train_id UUID NOT NULL REFERENCES train(id),
    coach_code VARCHAR(12) NOT NULL,
    travel_class VARCHAR(20) NOT NULL CHECK (travel_class IN ('SLEEPER','AC_3','AC_2','AC_1','CHAIR_CAR')),
    coach_order INTEGER NOT NULL CHECK (coach_order >= 0),
    UNIQUE (train_id, coach_code), UNIQUE (train_id, coach_order)
);
CREATE TABLE seat (
    id UUID PRIMARY KEY,
    coach_id UUID NOT NULL REFERENCES coach(id),
    seat_number VARCHAR(12) NOT NULL,
    berth_type VARCHAR(20) NOT NULL CHECK (berth_type IN ('LOWER','MIDDLE','UPPER','SIDE_LOWER','SIDE_UPPER','SEAT')),
    layout_row SMALLINT NOT NULL CHECK (layout_row >= 0),
    layout_column SMALLINT NOT NULL CHECK (layout_column >= 0),
    UNIQUE (coach_id, seat_number), UNIQUE (coach_id, layout_row, layout_column)
);

CREATE TABLE booking (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES user_account(id),
    train_id UUID NOT NULL REFERENCES train(id),
    journey_date DATE NOT NULL,
    origin_stop_order INTEGER NOT NULL,
    destination_stop_order INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('HELD','PENDING_PAYMENT','CONFIRMED','EXPIRED','RELEASED','PAYMENT_FAILED')),
    idempotency_key VARCHAR(128) NOT NULL,
    hold_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (origin_stop_order < destination_stop_order),
    UNIQUE (user_id, idempotency_key)
);
CREATE INDEX ix_booking_expiry ON booking(hold_expires_at) WHERE status = 'HELD';
CREATE TABLE booking_passenger (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES booking(id) ON DELETE CASCADE,
    passenger_name VARCHAR(160) NOT NULL,
    date_of_birth DATE,
    seat_id UUID NOT NULL REFERENCES seat(id)
);

CREATE TABLE seat_reservation (
    id UUID PRIMARY KEY,
    seat_id UUID NOT NULL REFERENCES seat(id),
    booking_id UUID NOT NULL REFERENCES booking(id) ON DELETE CASCADE,
    from_stop_order INTEGER NOT NULL,
    to_stop_order INTEGER NOT NULL,
    state VARCHAR(16) NOT NULL CHECK (state IN ('HELD','CONFIRMED','EXPIRED','RELEASED')),
    hold_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (from_stop_order < to_stop_order)
);
ALTER TABLE seat_reservation ADD CONSTRAINT ex_seat_reservation_no_overlap
    EXCLUDE USING gist (
        seat_id WITH =,
        int4range(from_stop_order, to_stop_order, '[)') WITH &&
    ) WHERE (state IN ('HELD','CONFIRMED'));
CREATE INDEX ix_reservation_booking ON seat_reservation(booking_id);
CREATE INDEX ix_reservation_expiry ON seat_reservation(hold_expires_at) WHERE state = 'HELD';

CREATE TABLE payment (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES booking(id),
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    provider_reference VARCHAR(128) UNIQUE,
    amount NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING','SUCCEEDED','FAILED','TIMED_OUT')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_payment_booking ON payment(booking_id);

CREATE TABLE outbox_event (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(80) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX ix_outbox_unpublished ON outbox_event(occurred_at) WHERE published_at IS NULL;
