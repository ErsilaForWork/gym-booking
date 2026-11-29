-- Existing trainings and bookings remain free. Global rewards stay separately in V5 tables.
ALTER TABLE trainings
    ADD COLUMN price NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (price >= 0),
    ADD COLUMN rewards_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE wallets (
    user_id BIGINT PRIMARY KEY REFERENCES users(id),
    -- Unbounded accumulated balance: later top-ups cannot prevent a refund.
    balance NUMERIC NOT NULL DEFAULT 0 CHECK (balance >= 0 AND balance = trunc(balance, 2))
);

CREATE TABLE wallet_operations (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    request_id UUID NOT NULL,
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('TOP_UP','WITHDRAWAL')),
    amount NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    balance_after NUMERIC NOT NULL CHECK (balance_after >= 0 AND balance_after = trunc(balance_after, 2)),
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (user_id, request_id)
);

CREATE TABLE trainer_reward_balances (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES users(id),
    trainer_id BIGINT NOT NULL REFERENCES users(id),
    stars BIGINT NOT NULL DEFAULT 0 CHECK (stars >= 0),
    UNIQUE (student_id, trainer_id)
);

CREATE TABLE trainer_discounts (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES users(id),
    trainer_id BIGINT NOT NULL REFERENCES users(id),
    percent INTEGER NOT NULL CHECK (percent IN (10,25,50,75,100)),
    price_stars INTEGER NOT NULL CHECK (price_stars > 0),
    request_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (student_id, request_id)
);
CREATE INDEX idx_trainer_discounts_available ON trainer_discounts(student_id,trainer_id) WHERE consumed = FALSE;

ALTER TABLE bookings
    ADD COLUMN original_price NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (original_price >= 0),
    ADD COLUMN discount_purchase_id BIGINT REFERENCES trainer_discounts(id),
    ADD COLUMN discount_percent INTEGER NOT NULL DEFAULT 0 CHECK (discount_percent IN (0,10,25,50,75,100)),
    ADD COLUMN paid_amount NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (paid_amount >= 0 AND paid_amount <= original_price);

-- Durable history: cascade deletion clears only the booking link.
-- training_id is a snapshot without an FK to the deletable training.
CREATE TABLE booking_payments (
    id BIGSERIAL PRIMARY KEY,
    booking_id BIGINT UNIQUE REFERENCES bookings(id) ON DELETE SET NULL,
    training_id BIGINT NOT NULL,
    trainer_id BIGINT NOT NULL REFERENCES users(id),
    student_id BIGINT NOT NULL REFERENCES users(id),
    original_price NUMERIC(19,2) NOT NULL CHECK (original_price >= 0),
    discount_purchase_id BIGINT REFERENCES trainer_discounts(id),
    discount_percent INTEGER NOT NULL CHECK (discount_percent IN (0,10,25,50,75,100)),
    paid_amount NUMERIC(19,2) NOT NULL CHECK (paid_amount >= 0 AND paid_amount <= original_price),
    status VARCHAR(20) NOT NULL CHECK (status IN ('HELD','REFUNDED','SETTLED')),
    created_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    CHECK ((status = 'HELD' AND resolved_at IS NULL) OR (status <> 'HELD' AND resolved_at IS NOT NULL))
);
CREATE INDEX idx_booking_payments_training_status ON booking_payments(training_id,status);
