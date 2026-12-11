-- Development fixtures only. No real destinations, venues or personal data.
BEGIN;
SELECT pg_advisory_xact_lock(782349102);

-- These UIDs are fixtures, not Firebase accounts and do not enable real login.
INSERT INTO auth (id, uuid) VALUES
    ('01000000-0000-0000-0000-000000000001', 'demo-only-alex'),
    ('01000000-0000-0000-0000-000000000002', 'demo-only-sam'),
    ('01000000-0000-0000-0000-000000000003', 'demo-only-admin')
ON CONFLICT DO NOTHING;

INSERT INTO users (id, auth_id, username, name, email, role) VALUES
    ('10000000-0000-0000-0000-000000000001', '01000000-0000-0000-0000-000000000001',
     'demo_alex', 'Demo Alex', 'alex@example.invalid', 'USER'),
    ('10000000-0000-0000-0000-000000000002', '01000000-0000-0000-0000-000000000002',
     'demo_sam', 'Demo Sam', 'sam@example.invalid', 'USER'),
    ('10000000-0000-0000-0000-000000000003', '01000000-0000-0000-0000-000000000003',
     'demo_admin', 'Demo Administrator', 'admin@example.invalid', 'ADMIN')
ON CONFLICT DO NOTHING;

INSERT INTO places (id, name, description, region, country_code, source, external_id) VALUES
    ('30000000-0000-0000-0000-000000000001', 'Demo City', 'Fictional city for development only.',
     'Fictional region', 'BR', 'DEMO', 'demo-city'),
    ('30000000-0000-0000-0000-000000000002', 'Demo Beach Town', 'Fictional city for development only.',
     'Fictional region', 'BR', 'DEMO', 'demo-beach-town'),
    ('30000000-0000-0000-0000-000000000003', 'Demo Museum', 'Fictional venue for development only.',
     'Fictional region', 'BR', 'DEMO', 'demo-museum')
ON CONFLICT DO NOTHING;

UPDATE places SET category = 'Museum', interest_code = 'MUSEUMS', neighborhood = 'Demo Old Town',
    estimated_duration_minutes = 120, price_level = 2
WHERE id = '30000000-0000-0000-0000-000000000003' AND category IS NULL;

-- Tuesday to Sunday (ISO weekdays 2-7), 09:00-17:00.
INSERT INTO place_opening_hours (place_id, weekday, opens_at, closes_at)
SELECT '30000000-0000-0000-0000-000000000003', weekday, '09:00', '17:00'
FROM generate_series(2, 7) AS weekday
ON CONFLICT DO NOTHING;

INSERT INTO terms_acceptances (user_id, document, version) VALUES
    ('10000000-0000-0000-0000-000000000001', 'TERMS_OF_USE', 'demo-1'),
    ('10000000-0000-0000-0000-000000000001', 'PRIVACY_POLICY', 'demo-1')
ON CONFLICT DO NOTHING;

INSERT INTO trips (id, user_id, name, origin, start_date, end_date) VALUES
    ('40000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001',
     'Demo coastal trip', 'Demo Hometown', '2030-01-10', '2030-01-14')
ON CONFLICT DO NOTHING;

INSERT INTO itineraries (id, trip_id, place_id, name, description, start_date, end_date) VALUES
    ('60000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000001',
     '30000000-0000-0000-0000-000000000001', 'Demo City', 'Museums and city center.', '2030-01-10', '2030-01-12'),
    ('60000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000001',
     '30000000-0000-0000-0000-000000000002', 'Demo Beach Town', 'Rest days by the sea.', '2030-01-12', '2030-01-14')
ON CONFLICT DO NOTHING;

INSERT INTO itinerary_days (id, trip_id, day) VALUES
    ('50000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000001', '2030-01-10'),
    ('50000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000001', '2030-01-11'),
    ('50000000-0000-0000-0000-000000000004', '40000000-0000-0000-0000-000000000001', '2030-01-12'),
    ('50000000-0000-0000-0000-000000000003', '40000000-0000-0000-0000-000000000001', '2030-01-13'),
    ('50000000-0000-0000-0000-000000000005', '40000000-0000-0000-0000-000000000001', '2030-01-14')
ON CONFLICT DO NOTHING;

-- The trip has two stops, so it has no fixed destination (trips.destination_place_id stays NULL).
INSERT INTO trip_interests (trip_id, interest_code) VALUES
    ('40000000-0000-0000-0000-000000000001', 'MUSEUMS'),
    ('40000000-0000-0000-0000-000000000001', 'BEACHES')
ON CONFLICT DO NOTHING;

INSERT INTO activities (id, itinerary_day_id, place_id, name, description, starts_at, duration_minutes) VALUES
    ('70000000-0000-0000-0000-000000000001', (SELECT id FROM itinerary_days WHERE trip_id = '40000000-0000-0000-0000-000000000001' AND day = '2030-01-10'),
     '30000000-0000-0000-0000-000000000003', 'Demo Museum', 'Demo data. Coordinates are pending.', '10:00', 120),
    ('70000000-0000-0000-0000-000000000002', (SELECT id FROM itinerary_days WHERE trip_id = '40000000-0000-0000-0000-000000000001' AND day = '2030-01-11'),
     NULL, 'Walk downtown', 'Demo data without a catalog place.', '15:00', 90),
    ('70000000-0000-0000-0000-000000000003', (SELECT id FROM itinerary_days WHERE trip_id = '40000000-0000-0000-0000-000000000001' AND day = '2030-01-13'),
     NULL, 'Beach day', 'Demo data with a long free slot.', '09:00', 240)
ON CONFLICT DO NOTHING;

-- Unallocated items: one in the day cart and one in the global cart with a visit window.
INSERT INTO cart_items (id, trip_id, itinerary_day_id, name, description, duration_minutes,
                        time_constraint, constraint_start, constraint_end) VALUES
    ('80000000-0000-0000-0000-000000000001', '40000000-0000-0000-0000-000000000001',
     (SELECT id FROM itinerary_days WHERE trip_id = '40000000-0000-0000-0000-000000000001' AND day = '2030-01-13'), 'Beach volleyball', 'Demo data without a time yet.', 60, 'FREE', NULL, NULL),
    ('80000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000001',
     NULL, 'Sunset viewpoint', 'Demo data with a visit window.', 60, 'WINDOW', '17:00', '19:00')
ON CONFLICT DO NOTHING;
COMMIT;
