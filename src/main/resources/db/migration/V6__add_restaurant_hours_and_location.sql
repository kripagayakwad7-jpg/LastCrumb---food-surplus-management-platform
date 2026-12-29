-- Add opening hours and optional coordinates so customers can see open/sold-out/closed outlets
-- and later sort by distance. No fake seed data in Flyway migrations.
ALTER TABLE restaurants
    ADD COLUMN opening_time TIME NOT NULL DEFAULT '09:00:00',
    ADD COLUMN closing_time TIME NOT NULL DEFAULT '21:00:00',
    ADD COLUMN latitude DOUBLE PRECISION,
    ADD COLUMN longitude DOUBLE PRECISION,
    ADD CONSTRAINT chk_restaurants_latitude
        CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90)),
    ADD CONSTRAINT chk_restaurants_longitude
        CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180)),
    ADD CONSTRAINT chk_restaurants_lat_lng_pair
        CHECK ((latitude IS NULL) = (longitude IS NULL));
