-- Demo seed: demo account.
-- Loaded only by the "demo" profile. Flyway runs this callback after every migrate and never
-- records it in the schema history, so the same database can still start without the profile.
-- Every statement must stay idempotent.

-- Public demo credentials: demo@bookhub.local / DemoPassword123!
INSERT INTO users (
    id, username, email, password_hash, display_name, role, bio, created_at, updated_at
)
VALUES (
    'd0000000-0000-4000-8000-000000000001',
    'demo',
    'demo@bookhub.local',
    '{bcrypt}$2a$10$5ml21WHD/8uHNj66Q5cEA.lXGQWSgD/LLzUdfjsAcvbgdnkR9aBMG',
    'Demo Reader',
    'USER',
    'Demo account with a pre-loaded library.',
    now(),
    now()
)
ON CONFLICT DO NOTHING;
