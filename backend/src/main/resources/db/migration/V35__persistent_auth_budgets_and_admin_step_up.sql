CREATE TABLE auth_ip_budgets (
 address_hash varchar(64) PRIMARY KEY,
 window_start timestamptz NOT NULL,
 attempts integer NOT NULL CHECK(attempts>=0)
);
ALTER TABLE refresh_sessions ADD COLUMN admin_verified_until timestamptz;
ALTER TABLE refresh_sessions ADD COLUMN primary_method varchar(20) NOT NULL DEFAULT 'PASSWORD';
-- Existing staff sessions predate primary-method binding; require fresh sign-in.
UPDATE refresh_sessions SET revoked=true WHERE user_id IN (SELECT id FROM users WHERE role='ADMIN');
CREATE TABLE admin_email_challenges (
 id uuid PRIMARY KEY,
 session_id uuid NOT NULL REFERENCES refresh_sessions(id) ON DELETE CASCADE,
 user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 code_hash varchar(64) NOT NULL,
 created_at timestamptz NOT NULL,
 expires_at timestamptz NOT NULL,
 attempts integer NOT NULL DEFAULT 0,
 consumed boolean NOT NULL DEFAULT false
);
CREATE INDEX admin_email_challenge_user_created ON admin_email_challenges(user_id,created_at);
