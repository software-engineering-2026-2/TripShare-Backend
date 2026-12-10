CREATE FUNCTION touch_updated_at() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

CREATE TABLE auth (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_auth PRIMARY KEY,
    uuid varchar(128) NOT NULL CONSTRAINT uq_auth_uuid UNIQUE,
    CONSTRAINT ck_auth_uuid CHECK (btrim(uuid) <> '')
);

CREATE TABLE users (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_users PRIMARY KEY,
    auth_id uuid NOT NULL CONSTRAINT uq_users_auth UNIQUE CONSTRAINT fk_users_auth REFERENCES auth(id),
    username varchar(50) NOT NULL,
    name varchar(120) NOT NULL,
    email varchar(254) NOT NULL,
    phone varchar(32),
    bio text,
    hometown text,
    role text NOT NULL DEFAULT 'USER',
    status text NOT NULL DEFAULT 'ACTIVE',
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT ck_users_username CHECK (btrim(username) <> ''),
    CONSTRAINT ck_users_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_users_email CHECK (btrim(email) <> '' AND email = btrim(email)),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED'))
);

CREATE UNIQUE INDEX uq_users_username ON users (lower(username));
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));

-- Catalog of canonical locations (cities or points of interest), usually from an external provider.
CREATE TABLE places (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_places PRIMARY KEY,
    name text NOT NULL,
    description text,
    address text,
    region text,
    country_code char(2),
    latitude numeric(9,6),
    longitude numeric(9,6),
    source text NOT NULL,
    external_id text,
    source_url text,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_places_external UNIQUE (source, external_id),
    CONSTRAINT ck_places_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_places_source CHECK (btrim(source) <> ''),
    CONSTRAINT ck_places_country CHECK (country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT ck_places_coordinates CHECK (
        (latitude IS NULL AND longitude IS NULL) OR
        (latitude IS NOT NULL AND longitude IS NOT NULL AND
         latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
    )
);

CREATE INDEX idx_places_name ON places (name);

CREATE TABLE trips (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_trips PRIMARY KEY,
    user_id uuid NOT NULL CONSTRAINT fk_trips_user REFERENCES users(id) ON DELETE CASCADE,
    name varchar(120) NOT NULL,
    origin varchar(120),
    start_date date NOT NULL,
    end_date date NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT ck_trips_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_trips_period CHECK (end_date >= start_date)
);

CREATE INDEX idx_trips_user ON trips (user_id, start_date DESC, id);

-- Each stop of a trip, with its own period inside the trip period.
CREATE TABLE itineraries (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_itineraries PRIMARY KEY,
    trip_id uuid NOT NULL CONSTRAINT fk_itineraries_trip REFERENCES trips(id) ON DELETE CASCADE,
    place_id uuid CONSTRAINT fk_itineraries_place REFERENCES places(id) ON DELETE SET NULL,
    name varchar(120) NOT NULL,
    description text,
    start_date date NOT NULL,
    end_date date NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_itineraries_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_itineraries_period CHECK (end_date >= start_date)
);

CREATE INDEX idx_itineraries_trip ON itineraries (trip_id, start_date);
CREATE INDEX idx_itineraries_place ON itineraries (place_id);

CREATE TABLE itinerary_days (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_itinerary_days PRIMARY KEY,
    itinerary_id uuid NOT NULL CONSTRAINT fk_itinerary_days_itinerary REFERENCES itineraries(id) ON DELETE CASCADE,
    day date NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_itinerary_days_day UNIQUE (itinerary_id, day)
);

-- Times are local to the itinerary location; the date comes from itinerary_days.day.
CREATE TABLE activities (
    id uuid DEFAULT gen_random_uuid() CONSTRAINT pk_activities PRIMARY KEY,
    itinerary_day_id uuid NOT NULL CONSTRAINT fk_activities_day REFERENCES itinerary_days(id) ON DELETE CASCADE,
    place_id uuid CONSTRAINT fk_activities_place REFERENCES places(id) ON DELETE SET NULL,
    name varchar(160) NOT NULL,
    description text,
    starts_at time,
    ends_at time,
    latitude numeric(9,6),
    longitude numeric(9,6),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_activities_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_activities_time CHECK (starts_at IS NULL OR ends_at IS NULL OR ends_at > starts_at),
    CONSTRAINT ck_activities_coordinates CHECK (
        (latitude IS NULL AND longitude IS NULL) OR
        (latitude IS NOT NULL AND longitude IS NOT NULL AND
         latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
    )
);

CREATE INDEX idx_activities_day ON activities (itinerary_day_id, starts_at);
CREATE INDEX idx_activities_place ON activities (place_id);

DO $$
DECLARE table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY['users', 'places', 'trips', 'itineraries', 'itinerary_days', 'activities']
    LOOP
        EXECUTE format('CREATE TRIGGER %I BEFORE UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION touch_updated_at()',
            'trg_' || table_name || '_updated_at', table_name);
    END LOOP;
END;
$$;

-- CHECK constraints cannot compare rows of different tables, so period containment uses triggers.
CREATE FUNCTION validate_trip_period() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM itineraries WHERE trip_id = NEW.id
        AND (start_date < NEW.start_date OR end_date > NEW.end_date)) THEN
        RAISE EXCEPTION 'Adjust itineraries outside the new trip period first' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_trips_period BEFORE UPDATE OF start_date, end_date ON trips
    FOR EACH ROW EXECUTE FUNCTION validate_trip_period();

CREATE FUNCTION validate_itinerary_period() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE trip_period record;
BEGIN
    SELECT start_date, end_date INTO trip_period FROM trips WHERE id = NEW.trip_id FOR SHARE;
    IF NEW.start_date < trip_period.start_date OR NEW.end_date > trip_period.end_date THEN
        RAISE EXCEPTION 'Itinerary period must be inside the trip period' USING ERRCODE = '23514';
    END IF;
    IF TG_OP = 'UPDATE' AND EXISTS (SELECT 1 FROM itinerary_days WHERE itinerary_id = NEW.id
        AND (day < NEW.start_date OR day > NEW.end_date)) THEN
        RAISE EXCEPTION 'Remove itinerary days outside the new itinerary period first' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_itineraries_period BEFORE INSERT OR UPDATE OF trip_id, start_date, end_date ON itineraries
    FOR EACH ROW EXECUTE FUNCTION validate_itinerary_period();

CREATE FUNCTION validate_itinerary_day() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE itinerary_period record;
BEGIN
    SELECT start_date, end_date INTO itinerary_period FROM itineraries WHERE id = NEW.itinerary_id FOR SHARE;
    IF NEW.day < itinerary_period.start_date OR NEW.day > itinerary_period.end_date THEN
        RAISE EXCEPTION 'Day % is outside the itinerary period', NEW.day USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_itinerary_days_period BEFORE INSERT OR UPDATE OF itinerary_id, day ON itinerary_days
    FOR EACH ROW EXECUTE FUNCTION validate_itinerary_day();
