-- RC-23: V12 moved every recipe's free-form text into the structured fields,
-- so the text is no longer read or sent. It's kept, unchanged, as legacy_body
-- in case something was parsed wrong. Recipes added from now on have none.
ALTER TABLE recipes RENAME COLUMN body TO legacy_body;
ALTER TABLE recipes ALTER COLUMN legacy_body DROP NOT NULL;
