-- Proof that a person accepted the terms of use and saw the privacy policy when signing up.
-- Keyed by username rather than users.id: the local users row only appears on the first
-- authenticated request, after the sign-up itself.
CREATE TABLE IF NOT EXISTS legal_acceptances (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    email VARCHAR(254) NOT NULL,
    -- Date of the terms version shown on the form (LEGAL_INFO.updated in the frontend).
    terms_version VARCHAR(20) NOT NULL,
    accepted_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_legal_acceptances_username ON legal_acceptances(username);
