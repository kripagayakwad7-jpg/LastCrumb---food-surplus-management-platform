-- Optimistic locking column so listing edits cannot overwrite concurrent reservation stock updates.
ALTER TABLE food_listings
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
