CREATE TABLE subscription_plans (
    id BIGSERIAL PRIMARY KEY,
    trainer_id BIGINT NOT NULL REFERENCES users(id),
    name VARCHAR(100) NOT NULL,
    description TEXT,
    price NUMERIC(19,2) NOT NULL CHECK (price > 0 AND price = trunc(price, 2)),
    session_count INT NOT NULL CHECK (session_count > 0 AND session_count <= 100000),
    validity_days INT NOT NULL CHECK (validity_days > 0 AND validity_days <= 3650),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_subscription_plans_active_trainer ON subscription_plans(active, trainer_id);

CREATE TABLE student_subscriptions (
    id BIGSERIAL PRIMARY KEY,
    plan_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL REFERENCES users(id),
    trainer_id BIGINT NOT NULL REFERENCES users(id),
    plan_name VARCHAR(100) NOT NULL,
    purchased_price NUMERIC(19,2) NOT NULL CHECK (purchased_price > 0 AND purchased_price = trunc(purchased_price, 2)),
    total_sessions INT NOT NULL CHECK (total_sessions > 0 AND total_sessions <= 100000),
    remaining_sessions INT NOT NULL CHECK (remaining_sessions >= 0 AND remaining_sessions <= total_sessions),
    request_id UUID NOT NULL,
    purchased_at TIMESTAMPTZ NOT NULL,
    activated_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    UNIQUE (student_id, request_id)
);
CREATE INDEX idx_student_subscriptions_student ON student_subscriptions(student_id, purchased_at DESC);
CREATE INDEX idx_student_subscriptions_trainer ON student_subscriptions(trainer_id);

CREATE TABLE subscription_usages (
    id BIGSERIAL PRIMARY KEY,
    subscription_id BIGINT NOT NULL REFERENCES student_subscriptions(id),
    booking_id BIGINT NOT NULL UNIQUE REFERENCES bookings(id) ON DELETE CASCADE,
    training_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL REFERENCES users(id),
    trainer_id BIGINT NOT NULL REFERENCES users(id),
    reserved_amount NUMERIC(19,2) NOT NULL CHECK (reserved_amount >= 0 AND reserved_amount = trunc(reserved_amount, 2)),
    status VARCHAR(20) NOT NULL CHECK (status IN ('RESERVED', 'SETTLED', 'RELEASED')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_subscription_usages_training_status ON subscription_usages(training_id, status);
CREATE INDEX idx_subscription_usages_subscription_status ON subscription_usages(subscription_id, status);

CREATE TABLE subscription_payments (
    id BIGSERIAL PRIMARY KEY,
    subscription_id BIGINT NOT NULL REFERENCES student_subscriptions(id),
    student_id BIGINT NOT NULL REFERENCES users(id),
    trainer_id BIGINT NOT NULL REFERENCES users(id),
    usage_id BIGINT UNIQUE REFERENCES subscription_usages(id) ON DELETE SET NULL,
    amount NUMERIC(19,2) NOT NULL CHECK (amount >= 0 AND amount = trunc(amount, 2)),
    status VARCHAR(20) NOT NULL CHECK (status IN ('RESERVED', 'SETTLED', 'RELEASED')),
    created_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    CHECK ((status = 'RESERVED' AND resolved_at IS NULL) OR (status <> 'RESERVED' AND resolved_at IS NOT NULL))
);
CREATE INDEX idx_subscription_payments_trainer_status ON subscription_payments(trainer_id, status);

ALTER TABLE bookings
    ADD COLUMN subscription_id BIGINT;
