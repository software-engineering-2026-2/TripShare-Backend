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

INSERT INTO itinerary_days (id, itinerary_id, day) VALUES
    ('50000000-0000-0000-0000-000000000001', '60000000-0000-0000-0000-000000000001', '2030-01-10'),
    ('50000000-0000-0000-0000-000000000002', '60000000-0000-0000-0000-000000000001', '2030-01-11'),
    ('50000000-0000-0000-0000-000000000003', '60000000-0000-0000-0000-000000000002', '2030-01-13')
ON CONFLICT DO NOTHING;

INSERT INTO activities (id, itinerary_day_id, place_id, name, description, starts_at, ends_at) VALUES
    ('70000000-0000-0000-0000-000000000001', '50000000-0000-0000-0000-000000000001',
     '30000000-0000-0000-0000-000000000003', 'Demo Museum', 'Demo data. Coordinates are pending.', '10:00', '12:00'),
    ('70000000-0000-0000-0000-000000000002', '50000000-0000-0000-0000-000000000002',
     NULL, 'Walk downtown', 'Demo data without a catalog place.', '15:00', NULL),
    ('70000000-0000-0000-0000-000000000003', '50000000-0000-0000-0000-000000000003',
     NULL, 'Beach day', 'Demo data with free schedule.', NULL, NULL)
ON CONFLICT DO NOTHING;
COMMIT;
