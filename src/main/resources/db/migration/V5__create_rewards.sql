-- Rewards intentionally reference only users; deleting trainings/bookings cannot remove earned rewards.
-- Existing COMPLETED trainings are not backfilled. Missing balance rows represent zero stars.
CREATE TABLE reward_balances (
    student_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    stars BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_reward_balances_nonnegative CHECK (stars >= 0)
);

CREATE TABLE reward_purchases (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    percent INTEGER NOT NULL CHECK (percent IN (10, 25, 50, 75, 100)),
    price_stars INTEGER NOT NULL CHECK (price_stars > 0),
    request_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reward_purchases_student_request UNIQUE (student_id, request_id)
);

CREATE INDEX idx_reward_purchases_student_percent ON reward_purchases(student_id, percent);
