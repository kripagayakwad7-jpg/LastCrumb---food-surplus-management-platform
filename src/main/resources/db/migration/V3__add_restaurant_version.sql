-- Optimistic locking column so concurrent admin approve/reject calls cannot overwrite each other.
ALTER TABLE restaurants
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
