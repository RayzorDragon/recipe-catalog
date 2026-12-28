-- The name a user chose to show others on their recipes (RC-129); null when
-- they haven't set one. A user may now have a row without a language, when
-- they set a name before their app sent one.
ALTER TABLE users
    ALTER COLUMN preferred_language DROP NOT NULL,
    ADD COLUMN display_name TEXT CHECK (char_length(display_name) BETWEEN 1 AND 50);
