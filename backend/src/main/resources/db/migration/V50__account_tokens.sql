-- One-time links sent by email: confirm an email address, or set a new password.
-- Only a SHA-256 hash of the token is stored, so a database leak cannot be used to take over accounts.
CREATE TABLE IF NOT EXISTS account_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    purpose VARCHAR(30) NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE,
    -- The address the link was sent to: an email change makes older verification links useless.
    email VARCHAR(254) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_account_tokens_user_purpose ON account_tokens(user_id, purpose);
CREATE INDEX IF NOT EXISTS idx_account_tokens_expires ON account_tokens(expires_at);
