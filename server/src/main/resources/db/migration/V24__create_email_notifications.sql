-- Who gets notifications by email (RC-42), and where. The address comes from
-- the user's sign-in and is kept only while they get some kind of email. The
-- token is what their unsubscribe links carry; it stays the same, so the links
-- in old emails keep working after someone turns emails off and on again.
CREATE TABLE email_settings (
    user_id           TEXT PRIMARY KEY CHECK (user_id <> ''),
    address           TEXT CHECK (char_length(address) BETWEEN 3 AND 320),
    recipe_updates    BOOLEAN NOT NULL DEFAULT false,
    unsubscribe_token TEXT    NOT NULL UNIQUE,
    CHECK (NOT recipe_updates OR address IS NOT NULL)
);

-- Emails to send. A row goes away once the email provider has the email, and
-- stays with failed_at set when sending was given up. It holds what the email
-- is about, not its text, which is written when it's sent.
CREATE TABLE email_outbox (
    id              UUID PRIMARY KEY     DEFAULT gen_random_uuid(),
    user_id         TEXT        NOT NULL REFERENCES email_settings (user_id) ON DELETE CASCADE,
    kind            TEXT        NOT NULL CHECK (kind IN ('recipe-updates')),
    content         JSONB       NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    attempts        INTEGER     NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    failed_at       TIMESTAMPTZ
);

CREATE INDEX email_outbox_next_attempt_at ON email_outbox (next_attempt_at) WHERE failed_at IS NULL;
CREATE INDEX email_outbox_user_id ON email_outbox (user_id);
