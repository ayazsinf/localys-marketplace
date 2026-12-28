-- Lets admins work through the contact form inbox: a message is open until someone marks it handled.
ALTER TABLE contact_messages ADD COLUMN IF NOT EXISTS handled_at TIMESTAMPTZ;
ALTER TABLE contact_messages ADD COLUMN IF NOT EXISTS handled_by BIGINT REFERENCES users(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_contact_messages_open ON contact_messages(created_at DESC) WHERE handled_at IS NULL;
