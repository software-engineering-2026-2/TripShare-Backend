-- RF-04: the traveler chooses a destination (usually a city) and then places to visit in it.
-- Until V3 both lived in places, so nothing stopped a museum from being a destination.
CREATE TABLE destinations (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_destinations PRIMARY KEY,
    source text NOT NULL,
    external_id text NOT NULL,
    name text NOT NULL,
    municipality text,
    region text,
    country_code char(2) NOT NULL,
    latitude numeric(9,6) NOT NULL,
    longitude numeric(9,6) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_destinations_external UNIQUE (source, external_id),
    CONSTRAINT ck_destinations_source CHECK (btrim(source) <> ''),
    CONSTRAINT ck_destinations_external_id CHECK (btrim(external_id) <> ''),
    CONSTRAINT ck_destinations_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_destinations_country CHECK (country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT ck_destinations_coordinates CHECK (
        latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
);

CREATE TRIGGER trg_destinations_updated_at BEFORE UPDATE ON destinations
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- Cities stored as places are discarded, not copied: they may lack the data a destination requires.
-- A place also scheduled or in a cart is a real attraction and stays.
ALTER TABLE trips DROP CONSTRAINT fk_trips_destination;

DELETE FROM places place
WHERE (EXISTS (SELECT 1 FROM itineraries WHERE place_id = place.id)
    OR EXISTS (SELECT 1 FROM trips WHERE destination_place_id = place.id))
  AND NOT EXISTS (SELECT 1 FROM activities WHERE place_id = place.id)
  AND NOT EXISTS (SELECT 1 FROM cart_items WHERE place_id = place.id);

-- Dropping the columns also drops their foreign keys and indexes.
ALTER TABLE trips DROP COLUMN destination_place_id;
ALTER TABLE itineraries DROP COLUMN place_id;

-- A trip does not keep its destination's name, so a destination in use cannot be removed.
ALTER TABLE trips
    ADD COLUMN destination_id uuid CONSTRAINT fk_trips_destination REFERENCES destinations(id) ON DELETE RESTRICT;
CREATE INDEX idx_trips_destination ON trips (destination_id);

ALTER TABLE itineraries
    ADD COLUMN destination_id uuid CONSTRAINT fk_itineraries_destination REFERENCES destinations(id) ON DELETE SET NULL;
CREATE INDEX idx_itineraries_destination ON itineraries (destination_id);

-- Optional: a place may be unrelated to a known destination, or visited from a neighboring one.
ALTER TABLE places
    ADD COLUMN destination_id uuid CONSTRAINT fk_places_destination REFERENCES destinations(id) ON DELETE SET NULL;
CREATE INDEX idx_places_destination ON places (destination_id);
