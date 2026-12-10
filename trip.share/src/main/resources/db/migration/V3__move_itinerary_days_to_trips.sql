ALTER TABLE itinerary_days ADD COLUMN trip_id uuid;

UPDATE itinerary_days day
SET trip_id = itinerary.trip_id
FROM itineraries itinerary
WHERE day.itinerary_id = itinerary.id;

DO $$
DECLARE conflict record;
BEGIN
    SELECT trip_id, day INTO conflict
    FROM itinerary_days
    GROUP BY trip_id, day
    HAVING COUNT(DISTINCT (departure_time, return_time)) > 1
    ORDER BY trip_id, day
    LIMIT 1;

    IF FOUND THEN
        RAISE EXCEPTION 'Conflicting daily windows for trip % on %', conflict.trip_id, conflict.day
            USING ERRCODE = '23514';
    END IF;
END;
$$;

-- Keep the lowest UUID for each date and move every dependent row before deleting duplicates.
CREATE TEMP TABLE duplicate_itinerary_days ON COMMIT DROP AS
SELECT id, kept_id
FROM (
    SELECT id, FIRST_VALUE(id) OVER (PARTITION BY trip_id, day ORDER BY id) AS kept_id
    FROM itinerary_days
) days
WHERE id <> kept_id;

CREATE OR REPLACE FUNCTION validate_cart_item_day() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.itinerary_day_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM itinerary_days
        WHERE id = NEW.itinerary_day_id AND trip_id = NEW.trip_id FOR SHARE) THEN
        RAISE EXCEPTION 'Cart item day must belong to the same trip' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

UPDATE activities activity
SET itinerary_day_id = duplicate.kept_id
FROM duplicate_itinerary_days duplicate
WHERE activity.itinerary_day_id = duplicate.id;

UPDATE cart_items item
SET itinerary_day_id = duplicate.kept_id
FROM duplicate_itinerary_days duplicate
WHERE item.itinerary_day_id = duplicate.id;

DELETE FROM itinerary_days day
USING duplicate_itinerary_days duplicate
WHERE day.id = duplicate.id;

DROP TRIGGER trg_itinerary_days_period ON itinerary_days;

ALTER TABLE itinerary_days
    DROP COLUMN itinerary_id,
    ALTER COLUMN trip_id SET NOT NULL,
    ADD CONSTRAINT fk_itinerary_days_trip FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE,
    ADD CONSTRAINT uq_itinerary_days_day UNIQUE (trip_id, day);

CREATE OR REPLACE FUNCTION validate_trip_period() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM itineraries WHERE trip_id = NEW.id
        AND (start_date < NEW.start_date OR end_date > NEW.end_date)) THEN
        RAISE EXCEPTION 'Adjust itineraries outside the new trip period first' USING ERRCODE = '23514';
    END IF;
    IF EXISTS (SELECT 1 FROM itinerary_days WHERE trip_id = NEW.id
        AND (day < NEW.start_date OR day > NEW.end_date)) THEN
        RAISE EXCEPTION 'Remove itinerary days outside the new trip period first' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION validate_itinerary_period() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE trip_period record;
BEGIN
    SELECT start_date, end_date INTO trip_period FROM trips WHERE id = NEW.trip_id FOR SHARE;
    IF NEW.start_date < trip_period.start_date OR NEW.end_date > trip_period.end_date THEN
        RAISE EXCEPTION 'Itinerary period must be inside the trip period' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION validate_itinerary_day() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE trip_period record;
BEGIN
    SELECT start_date, end_date INTO trip_period FROM trips WHERE id = NEW.trip_id FOR SHARE;
    IF NEW.day < trip_period.start_date OR NEW.day > trip_period.end_date THEN
        RAISE EXCEPTION 'Day % is outside the trip period', NEW.day USING ERRCODE = '23514';
    END IF;
    IF TG_OP = 'UPDATE' AND NEW.trip_id <> OLD.trip_id
        AND EXISTS (SELECT 1 FROM cart_items WHERE itinerary_day_id = OLD.id) THEN
        RAISE EXCEPTION 'Cart item day must belong to the same trip' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

INSERT INTO itinerary_days (trip_id, day)
SELECT trip.id, trip.start_date + dates.offset_days
FROM trips trip
CROSS JOIN LATERAL generate_series(0, trip.end_date - trip.start_date) AS dates(offset_days)
ON CONFLICT (trip_id, day) DO NOTHING;

CREATE TRIGGER trg_itinerary_days_period BEFORE INSERT OR UPDATE OF trip_id, day ON itinerary_days
    FOR EACH ROW EXECUTE FUNCTION validate_itinerary_day();

ALTER TABLE trips
    ADD COLUMN itinerary_revision bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_trips_itinerary_revision CHECK (itinerary_revision >= 0);

ALTER TABLE activities
    ADD COLUMN position integer NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_activities_position CHECK (position >= 0);

WITH ordered_activities AS (
    SELECT id, row_number() OVER (PARTITION BY itinerary_day_id ORDER BY starts_at, id) - 1 AS position
    FROM activities
)
UPDATE activities activity
SET position = ordered.position
FROM ordered_activities ordered
WHERE activity.id = ordered.id AND activity.position <> ordered.position;

DROP INDEX idx_activities_day;
CREATE INDEX idx_activities_day ON activities (itinerary_day_id, starts_at, position, id);

ALTER TABLE cart_items
    ADD COLUMN latitude numeric(9,6),
    ADD COLUMN longitude numeric(9,6),
    ADD COLUMN travel_minutes smallint,
    ADD COLUMN estimate_pending boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT ck_cart_items_travel CHECK (travel_minutes >= 0),
    ADD CONSTRAINT ck_cart_items_coordinates CHECK (
        (latitude IS NULL AND longitude IS NULL) OR
        (latitude IS NOT NULL AND longitude IS NOT NULL AND
         latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
    );
