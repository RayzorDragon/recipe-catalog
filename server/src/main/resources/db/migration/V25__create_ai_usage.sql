-- What the AI model was asked for, and what it cost (RC-81). Rows are kept,
-- since a month's spending is their sum. Deleting a user must clear their
-- user_id here, not delete the rows.
CREATE TABLE ai_usage (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    -- Who asked; null for a developer's command or a deleted user.
    user_id     TEXT CHECK (user_id <> ''),
    kind        TEXT NOT NULL CHECK (kind IN ('translation')),
    -- Millionths of a US dollar. An estimate until the model has answered.
    cost_micros BIGINT NOT NULL CHECK (cost_micros >= 0),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ai_usage_created_at ON ai_usage (created_at);
CREATE INDEX ai_usage_user_id ON ai_usage (user_id, kind, created_at);

-- The alerts to the app's owner that a month's spending reached the limit:
-- one per month, and another when the limit was raised and reached again.
CREATE TABLE ai_spending_alerts (
    month         DATE NOT NULL,
    limit_micros  BIGINT NOT NULL,
    last_tried_at TIMESTAMPTZ NOT NULL,
    sent_at       TIMESTAMPTZ,
    PRIMARY KEY (month, limit_micros)
);
