-- Phones that get "Recipe updates" notifications (RC-41), by their Firebase
-- Cloud Messaging token. A phone belongs to whoever signed in on it last.
CREATE TABLE user_devices (
    token         TEXT PRIMARY KEY CHECK (char_length(token) BETWEEN 1 AND 4096),
    user_id       TEXT NOT NULL,
    registered_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX user_devices_user_id ON user_devices (user_id);

-- When each user was last told that a recipe theirs use changed, so several
-- edits in a row send one notification.
CREATE TABLE recipe_update_notices (
    recipe_id TEXT NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    user_id   TEXT NOT NULL,
    sent_at   TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (recipe_id, user_id)
);
