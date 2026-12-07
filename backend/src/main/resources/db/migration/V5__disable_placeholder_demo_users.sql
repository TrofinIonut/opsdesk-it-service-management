-- Production profiles do not run the dev-only password seeder. Disable these
-- fixed local-only accounts regardless of whether a prior dev startup replaced
-- their migration placeholder hashes. Development startup reactivates and
-- re-hashes these rows in DataSeeder.
UPDATE users
SET is_active = FALSE
WHERE email IN (
    'admin@opsdesk.local',
    'tech@opsdesk.local',
    'tech2@opsdesk.local',
    'user@opsdesk.local',
    'user2@opsdesk.local'
);
