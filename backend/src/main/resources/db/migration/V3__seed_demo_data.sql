-- =====================================================================
-- V3__seed_demo_data.sql
-- Minimal deterministic seed data needed to run end-to-end.
-- Users with hashed passwords are seeded by a CommandLineRunner in dev
-- profile so we never hardcode password hashes in source migrations.
--
-- This migration only inserts categories-agnostic demo rows:
--   - a few sample assets
-- =====================================================================

-- Assets assigned to demo users. The users themselves are created by
-- DataSeeder at runtime using bcrypt-hashed passwords. To keep the
-- foreign key valid here we use fixed user IDs (1001..) and DataSeeder
-- is configured to use the same IDs.

-- Insert placeholder users with placeholder passwords that will be
-- overwritten by DataSeeder (only when profile=dev). The hashes below
-- are bcrypt placeholders that will never be used to authenticate.
INSERT INTO users (id, email, password_hash, full_name, role_id, is_active)
VALUES
    (1001, 'admin@opsdesk.local',
        '$2a$10$INPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACE',
        'Ada Admin', (SELECT id FROM roles WHERE name='ADMIN'), TRUE),
    (1002, 'tech@opsdesk.local',
        '$2a$10$INPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACE',
        'Theo Tech', (SELECT id FROM roles WHERE name='TECHNICIAN'), TRUE),
    (1003, 'tech2@opsdesk.local',
        '$2a$10$INPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACE',
        'Tara Tech', (SELECT id FROM roles WHERE name='TECHNICIAN'), TRUE),
    (1004, 'user@opsdesk.local',
        '$2a$10$INPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACE',
        'Riley Requester', (SELECT id FROM roles WHERE name='REQUESTER'), TRUE),
    (1005, 'user2@opsdesk.local',
        '$2a$10$INPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACEHOLDERINPLACE',
        'Sam Staff', (SELECT id FROM roles WHERE name='REQUESTER'), TRUE)
ON CONFLICT (id) DO NOTHING;

-- Keep the sequence aligned with the explicit ids we used
SELECT setval(pg_get_serial_sequence('users','id'),
              GREATEST((SELECT COALESCE(MAX(id),1) FROM users), 1));

INSERT INTO assets (name, asset_tag, asset_type, manufacturer, model, status, assigned_user_id, purchase_date, notes)
VALUES
    ('Dell Latitude 5440',     'OPS-LAP-0001', 'LAPTOP', 'Dell',    'Latitude 5440', 'IN_USE', 1004, '2024-02-14', 'Standard loaner pool'),
    ('Lenovo ThinkPad T14',   'OPS-LAP-0002', 'LAPTOP', 'Lenovo',  'ThinkPad T14',  'IN_USE', 1005, '2024-08-02', NULL),
    ('Dell UltraSharp U2723', 'OPS-MON-0001', 'MONITOR','Dell',    'U2723QE',      'IN_USE', 1004, '2024-02-14', NULL),
    ('Apple iPhone 15',       'OPS-PHN-0001', 'PHONE',  'Apple',   'iPhone 15',    'IN_USE', 1002, '2024-09-10', 'Tech on-call pool'),
    ('HP LaserJet M404',      'OPS-PRN-0001', 'PRINTER','HP',      'M404dn',       'IN_USE', NULL, '2023-04-01', 'Floor 2 shared'),
    ('Logitech MX Master 3S', 'OPS-PER-0001', 'PERIPHERAL','Logitech','MX Master 3S','IN_STOCK',NULL,NULL, 'Spare')
ON CONFLICT (asset_tag) DO NOTHING;
