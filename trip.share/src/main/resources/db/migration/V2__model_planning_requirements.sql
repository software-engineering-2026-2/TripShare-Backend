-- Storage for the functional requirements that V1 did not cover (RF-01, RF-04, RF-06 to RF-13, RF-16).

-- RF-01: history of accepted legal documents, one row per document version.
CREATE TABLE terms_acceptances (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_terms_acceptances PRIMARY KEY,
    user_id uuid NOT NULL CONSTRAINT fk_terms_acceptances_user REFERENCES users(id) ON DELETE CASCADE,
    document text NOT NULL,
    version varchar(20) NOT NULL,
    accepted_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_terms_acceptances UNIQUE (user_id, document, version),
    CONSTRAINT ck_terms_acceptances_document CHECK (document IN ('TERMS_OF_USE', 'PRIVACY_POLICY')),
    CONSTRAINT ck_terms_acceptances_version CHECK (btrim(version) <> '')
);

-- RF-07 and RF-16: fixed list of interests, shared by trip preferences and place classification.
CREATE TABLE interests (
    code varchar(30) CONSTRAINT pk_interests PRIMARY KEY,
    label varchar(60) NOT NULL,
    CONSTRAINT ck_interests_code CHECK (code ~ '^[A-Z_]+$'),
    CONSTRAINT ck_interests_label CHECK (btrim(label) <> '')
);

INSERT INTO interests (code, label) VALUES
    ('BEACHES', 'Praias'),
    ('TRAILS', 'Trilhas'),
    ('RESTAURANTS', 'Restaurantes'),
    ('CAFES', 'Cafés'),
    ('MUSEUMS', 'Museus'),
    ('LANDMARKS', 'Pontos turísticos'),
    ('WINERIES', 'Vinícolas');

-- RF-06 and RF-07: optional place details; NULL means "not informed".
ALTER TABLE places
    ADD COLUMN category text,
    ADD COLUMN interest_code varchar(30) CONSTRAINT fk_places_interest REFERENCES interests(code) ON DELETE SET NULL,
    ADD COLUMN neighborhood text,
    ADD COLUMN photo_url text,
    ADD COLUMN estimated_duration_minutes smallint,
    ADD COLUMN price_level smallint,
    ADD CONSTRAINT ck_places_estimated_duration CHECK (estimated_duration_minutes BETWEEN 1 AND 1440),
    ADD CONSTRAINT ck_places_price_level CHECK (price_level BETWEEN 1 AND 4);

CREATE INDEX idx_places_interest ON places (interest_code);

-- Weekday follows ISO 8601 (1 = Monday). closes_at < opens_at means the place closes after midnight.
CREATE TABLE place_opening_hours (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_place_opening_hours PRIMARY KEY,
    place_id uuid NOT NULL CONSTRAINT fk_place_opening_hours_place REFERENCES places(id) ON DELETE CASCADE,
    weekday smallint NOT NULL,
    opens_at time NOT NULL,
    closes_at time NOT NULL,
    CONSTRAINT uq_place_opening_hours UNIQUE (place_id, weekday, opens_at),
    CONSTRAINT ck_place_opening_hours_weekday CHECK (weekday BETWEEN 1 AND 7),
    CONSTRAINT ck_place_opening_hours_time CHECK (opens_at <> closes_at)
);

-- RF-04: optional fixed destination. RESTRICT keeps the catalog from removing a destination in use.
ALTER TABLE trips
    ADD COLUMN destination_place_id uuid CONSTRAINT fk_trips_destination REFERENCES places(id) ON DELETE RESTRICT;

CREATE INDEX idx_trips_destination ON trips (destination_place_id);

-- RF-16: optional trip preferences. No rows means the trip has no preferences.
CREATE TABLE trip_interests (
    trip_id uuid NOT NULL CONSTRAINT fk_trip_interests_trip REFERENCES trips(id) ON DELETE CASCADE,
    interest_code varchar(30) NOT NULL CONSTRAINT fk_trip_interests_interest REFERENCES interests(code) ON DELETE RESTRICT,
    CONSTRAINT pk_trip_interests PRIMARY KEY (trip_id, interest_code)
);

CREATE INDEX idx_trip_interests_interest ON trip_interests (interest_code);

-- RF-11 to RF-13: daily window used by itinerary generation and manual validation.
ALTER TABLE itinerary_days
    ADD COLUMN departure_time time NOT NULL DEFAULT '08:00',
    ADD COLUMN return_time time NOT NULL DEFAULT '20:00',
    ADD CONSTRAINT ck_itinerary_days_window CHECK (departure_time < return_time);

-- RF-08 to RF-10: unallocated items. No day = global cart; with a day = that day's cart.
CREATE TABLE cart_items (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_cart_items PRIMARY KEY,
    trip_id uuid NOT NULL CONSTRAINT fk_cart_items_trip REFERENCES trips(id) ON DELETE CASCADE,
    itinerary_day_id uuid CONSTRAINT fk_cart_items_day REFERENCES itinerary_days(id) ON DELETE SET NULL,
    place_id uuid CONSTRAINT fk_cart_items_place REFERENCES places(id) ON DELETE SET NULL,
    name varchar(160) NOT NULL,
    description text,
    duration_minutes smallint NOT NULL,
    time_constraint text NOT NULL DEFAULT 'FREE',
    constraint_start time,
    constraint_end time,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_cart_items_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_cart_items_duration CHECK (duration_minutes BETWEEN 1 AND 1440),
    CONSTRAINT ck_cart_items_time_constraint CHECK (
        (time_constraint = 'FREE' AND constraint_start IS NULL AND constraint_end IS NULL) OR
        (time_constraint = 'FIXED_START' AND constraint_start IS NOT NULL AND constraint_end IS NULL) OR
        (time_constraint = 'WINDOW' AND constraint_start IS NOT NULL AND constraint_end IS NOT NULL AND
         constraint_end - constraint_start >= make_interval(mins => duration_minutes))
    )
);

CREATE INDEX idx_cart_items_trip ON cart_items (trip_id, itinerary_day_id);
CREATE INDEX idx_cart_items_day ON cart_items (itinerary_day_id);
CREATE INDEX idx_cart_items_place ON cart_items (place_id);

CREATE TRIGGER trg_cart_items_updated_at BEFORE UPDATE ON cart_items
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- CHECK constraints cannot reach other tables: a day in the cart must belong to the same trip.
CREATE FUNCTION validate_cart_item_day() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.itinerary_day_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM itinerary_days d JOIN itineraries i ON i.id = d.itinerary_id
        WHERE d.id = NEW.itinerary_day_id AND i.trip_id = NEW.trip_id) THEN
        RAISE EXCEPTION 'Cart item day must belong to the same trip' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_cart_items_day BEFORE INSERT OR UPDATE OF trip_id, itinerary_day_id ON cart_items
    FOR EACH ROW EXECUTE FUNCTION validate_cart_item_day();

-- RF-11 to RF-13: an activity is always scheduled; its end is derived from starts_at + duration_minutes.
ALTER TABLE activities
    ADD COLUMN duration_minutes smallint,
    ADD COLUMN travel_minutes smallint,
    ADD COLUMN estimate_pending boolean NOT NULL DEFAULT false,
    ADD COLUMN time_constraint text NOT NULL DEFAULT 'FREE',
    ADD COLUMN constraint_start time,
    ADD COLUMN constraint_end time;

-- Unscheduled V1 activities become cart items of the same day.
INSERT INTO cart_items (trip_id, itinerary_day_id, place_id, name, description, duration_minutes)
SELECT i.trip_id, a.itinerary_day_id, a.place_id, a.name, a.description, 60
FROM activities a
JOIN itinerary_days d ON d.id = a.itinerary_day_id
JOIN itineraries i ON i.id = d.itinerary_id
WHERE a.starts_at IS NULL;

DELETE FROM activities WHERE starts_at IS NULL;

-- Without an end time the duration is unknown: use one hour and flag it for review.
UPDATE activities
SET duration_minutes = CASE
        WHEN ends_at IS NOT NULL THEN ceil(extract(epoch FROM ends_at - starts_at) / 60)::smallint
        ELSE 60
    END,
    estimate_pending = (ends_at IS NULL);

ALTER TABLE activities
    DROP CONSTRAINT ck_activities_time,
    DROP COLUMN ends_at,
    ALTER COLUMN starts_at SET NOT NULL,
    ALTER COLUMN duration_minutes SET NOT NULL,
    ADD CONSTRAINT ck_activities_duration CHECK (duration_minutes BETWEEN 1 AND 1440),
    ADD CONSTRAINT ck_activities_travel CHECK (travel_minutes >= 0),
    ADD CONSTRAINT ck_activities_time_constraint CHECK (
        (time_constraint = 'FREE' AND constraint_start IS NULL AND constraint_end IS NULL) OR
        (time_constraint = 'FIXED_START' AND constraint_start IS NOT NULL AND constraint_end IS NULL) OR
        (time_constraint = 'WINDOW' AND constraint_start IS NOT NULL AND constraint_end IS NOT NULL AND
         constraint_end - constraint_start >= make_interval(mins => duration_minutes))
    );
