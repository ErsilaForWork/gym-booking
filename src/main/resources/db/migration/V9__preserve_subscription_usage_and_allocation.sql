ALTER TABLE subscription_usages
    ADD COLUMN booking_id_snapshot BIGINT,
    ADD COLUMN allocation_slot INTEGER;

UPDATE subscription_usages
SET booking_id_snapshot = booking_id;

WITH active_slots AS (
    SELECT id,
           row_number() OVER (PARTITION BY subscription_id ORDER BY created_at, id) AS allocation_slot
    FROM subscription_usages
    WHERE status IN ('RESERVED', 'SETTLED')
)
UPDATE subscription_usages usage
SET allocation_slot = active_slots.allocation_slot
FROM active_slots
WHERE usage.id = active_slots.id;

ALTER TABLE subscription_usages
    ALTER COLUMN booking_id DROP NOT NULL,
    ALTER COLUMN booking_id_snapshot SET NOT NULL,
    ADD CONSTRAINT ck_subscription_usage_slot CHECK (
        (status = 'RELEASED') OR (allocation_slot IS NOT NULL AND allocation_slot > 0)
    );

ALTER TABLE subscription_usages
    DROP CONSTRAINT IF EXISTS subscription_usages_booking_id_fkey,
    ADD CONSTRAINT fk_subscription_usages_booking
        FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE SET NULL;

CREATE UNIQUE INDEX uq_subscription_usage_active_slot
    ON subscription_usages(subscription_id, allocation_slot)
    WHERE status IN ('RESERVED', 'SETTLED');

ALTER TABLE bookings
    ADD CONSTRAINT fk_bookings_subscription
        FOREIGN KEY (subscription_id) REFERENCES student_subscriptions(id);

CREATE INDEX idx_bookings_subscription_id ON bookings(subscription_id);

ALTER TABLE subscription_payments
    ADD COLUMN payment_type VARCHAR(16),
    DROP CONSTRAINT IF EXISTS subscription_payments_status_check;

UPDATE subscription_payments payment
SET payment_type = CASE
    WHEN payment.usage_id IS NOT NULL THEN 'SESSION'
    WHEN payment.created_at = subscription.purchased_at THEN 'PURCHASE'
    ELSE 'SESSION'
END
FROM student_subscriptions subscription
WHERE subscription.id = payment.subscription_id;

UPDATE subscription_payments
SET status = 'PURCHASED'
WHERE payment_type = 'PURCHASE';

ALTER TABLE subscription_payments
    ALTER COLUMN payment_type SET NOT NULL,
    ADD CONSTRAINT ck_subscription_payment_status
        CHECK (status IN ('PURCHASED', 'RESERVED', 'SETTLED', 'RELEASED')),
    ADD CONSTRAINT ck_subscription_payment_type_status
        CHECK (
            (payment_type = 'PURCHASE' AND usage_id IS NULL AND status = 'PURCHASED')
            OR (payment_type = 'SESSION' AND status IN ('RESERVED', 'SETTLED', 'RELEASED'))
        );
