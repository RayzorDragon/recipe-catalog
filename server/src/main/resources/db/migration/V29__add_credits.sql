-- Credits (RC-95): a new translation costs its user 1. 0 for a request that
-- failed or is still running, for a developer's command, and for everything
-- from before credits were counted.
ALTER TABLE ai_usage
    ADD COLUMN credits INTEGER NOT NULL DEFAULT 0 CHECK (credits >= 0);

-- The credits each user has left. Free and purchased ones are apart, since only
-- the free ones are replaced every month. Nobody is given any yet (RC-96,
-- RC-99), and none are taken off (RC-97); a user without a row has none.
-- Whatever deletes a user must delete their row.
CREATE TABLE credit_balances (
    user_id           TEXT PRIMARY KEY CHECK (user_id <> ''),
    free_credits      INTEGER NOT NULL DEFAULT 0 CHECK (free_credits >= 0),
    purchased_credits INTEGER NOT NULL DEFAULT 0 CHECK (purchased_credits >= 0)
);
