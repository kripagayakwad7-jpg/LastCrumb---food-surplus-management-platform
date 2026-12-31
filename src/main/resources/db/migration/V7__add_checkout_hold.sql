-- Add 5-minute checkout hold state (HELD) before order placement (RESERVED).
-- Key invariants:
--   1. Only one active cart or order (HELD or RESERVED) per customer.
--   2. Server owns hold_expires_at; QR token is generated only when moving HELD -> RESERVED.
--   3. expired_reason distinguishes HOLD_TIMEOUT (no no-show penalty) from PICKUP_MISSED (counts toward 3-in-30 block).

ALTER TABLE reservations
    ADD COLUMN hold_expires_at TIMESTAMPTZ,
    ADD COLUMN expired_reason  VARCHAR(20);

ALTER TABLE reservations
    ALTER COLUMN qr_token DROP NOT NULL;

UPDATE reservations
SET expired_reason = 'PICKUP_MISSED'
WHERE status = 'EXPIRED'
  AND expired_reason IS NULL;

-- Drop inline status check constraint from V1 regardless of generated name.
DO $$
DECLARE
    constraint_name TEXT;
BEGIN
    SELECT c.conname INTO constraint_name
    FROM pg_constraint c
    JOIN pg_class t ON c.conrelid = t.oid
    WHERE t.relname = 'reservations'
      AND c.contype = 'c'
      AND pg_get_constraintdef(c.oid) LIKE '%status%RESERVED%'
      AND pg_get_constraintdef(c.oid) NOT LIKE '%completed_at%'
      AND pg_get_constraintdef(c.oid) NOT LIKE '%payment_status%';

    IF constraint_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE reservations DROP CONSTRAINT %I', constraint_name);
    END IF;
END $$;

ALTER TABLE reservations
    DROP CONSTRAINT chk_reservations_state_timestamps,
    DROP CONSTRAINT chk_reservations_payment_state;

ALTER TABLE reservations
    ADD CONSTRAINT chk_reservations_status
        CHECK (status IN ('HELD', 'RESERVED', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
    ADD CONSTRAINT chk_reservations_state_timestamps CHECK (
        (status IN ('HELD', 'RESERVED') AND completed_at IS NULL     AND cancelled_at IS NULL     AND expired_at IS NULL) OR
        (status = 'COMPLETED'           AND completed_at IS NOT NULL AND cancelled_at IS NULL     AND expired_at IS NULL) OR
        (status = 'CANCELLED'           AND completed_at IS NULL     AND cancelled_at IS NOT NULL AND expired_at IS NULL) OR
        (status = 'EXPIRED'             AND completed_at IS NULL     AND cancelled_at IS NULL     AND expired_at IS NOT NULL)
    ),
    ADD CONSTRAINT chk_reservations_payment_state CHECK (
        (status IN ('HELD', 'RESERVED') AND payment_status = 'PENDING') OR
        (status = 'COMPLETED'           AND payment_status = 'PAID') OR
        (status IN ('CANCELLED', 'EXPIRED') AND payment_status = 'CANCELLED')
    ),
    ADD CONSTRAINT chk_reservations_hold_expires_at
        CHECK (status <> 'HELD' OR hold_expires_at IS NOT NULL),
    ADD CONSTRAINT chk_reservations_qr_token
        CHECK (status NOT IN ('RESERVED', 'COMPLETED') OR qr_token IS NOT NULL),
    ADD CONSTRAINT chk_reservations_expired_reason CHECK (
        (status = 'EXPIRED' AND expired_reason IN ('HOLD_TIMEOUT', 'PICKUP_MISSED')) OR
        (status <> 'EXPIRED' AND expired_reason IS NULL)
    );

-- Enforce at most one active cart or order (HELD or RESERVED) per customer.
DROP INDEX uq_reservations_one_active_per_customer;
CREATE UNIQUE INDEX uq_reservations_one_active_per_customer
    ON reservations (customer_id)
    WHERE status IN ('HELD', 'RESERVED');

DROP INDEX idx_reservations_active_by_listing;
CREATE INDEX idx_reservations_active_by_listing
    ON reservations (listing_id)
    WHERE status IN ('HELD', 'RESERVED');

DROP INDEX idx_reservations_customer_expired_at;
CREATE INDEX idx_reservations_customer_expired_at
    ON reservations (customer_id, expired_at)
    WHERE status = 'EXPIRED' AND expired_reason = 'PICKUP_MISSED';

CREATE INDEX idx_reservations_customer_hold_expired_at
    ON reservations (customer_id, expired_at)
    WHERE status = 'EXPIRED' AND expired_reason = 'HOLD_TIMEOUT';

CREATE INDEX idx_reservations_held_expires_at
    ON reservations (hold_expires_at)
    WHERE status = 'HELD';
