-- Which save of a recipe this is (RC-46): 1 when added, one more on each edit.
-- An edit names the version it started from, so the server can refuse one made
-- from an older copy (409) instead of silently overwriting someone's changes.
ALTER TABLE recipes ADD COLUMN version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0);
