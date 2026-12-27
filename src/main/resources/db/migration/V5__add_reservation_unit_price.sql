-- Snapshot unit_price on each reservation so later listing price edits cannot change cash due at pickup.
ALTER TABLE reservations
    ADD COLUMN unit_price NUMERIC(10, 2);

UPDATE reservations r
SET unit_price = l.price
FROM food_listings l
WHERE r.listing_id = l.id
  AND r.unit_price IS NULL;

ALTER TABLE reservations
    ALTER COLUMN unit_price SET NOT NULL,
    ADD CONSTRAINT chk_reservations_unit_price_non_negative CHECK (unit_price >= 0);
