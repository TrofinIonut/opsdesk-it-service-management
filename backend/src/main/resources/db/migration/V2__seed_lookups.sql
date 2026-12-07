-- =====================================================================
-- V2__seed_lookups.sql
-- Seed lookup tables: roles, priorities, statuses.
-- Demo users/categories/assets/tickets are seeded in V3.
-- =====================================================================

INSERT INTO roles (name, description) VALUES
    ('REQUESTER', 'Regular employee submitting and tracking their own tickets'),
    ('TECHNICIAN', 'IT staff member who triages and resolves tickets'),
    ('ADMIN',      'System administrator');

INSERT INTO ticket_priorities (name, weight) VALUES
    ('LOW',    10),
    ('MEDIUM', 20),
    ('HIGH',   30),
    ('URGENT', 40);

INSERT INTO ticket_statuses (name, weight) VALUES
    ('NEW',         10),
    ('OPEN',        20),
    ('IN_PROGRESS', 30),
    ('PENDING',     40),
    ('RESOLVED',    50),
    ('CLOSED',      60),
    ('REOPENED',    15);

INSERT INTO ticket_categories (name, description, is_active) VALUES
    ('Hardware',          'Laptops, monitors, peripherals, docking stations', TRUE),
    ('Software',          'Applications, OS issues, installation requests',    TRUE),
    ('Network & Access',  'VPN, Wi-Fi, credentials, permissions',             TRUE),
    ('Email & Collab',    'Mailbox, Teams, Slack, calendar',                  TRUE),
    ('Printer & Scanner', 'Local and shared printing',                        TRUE),
    ('Onboarding',        'New starter equipment and accounts',               TRUE),
    ('Other',             'Anything not covered above',                       TRUE);
