-- Which open recipe form saved a recipe (RC-126), so a retry after a timeout
-- goes over the form's own earlier save instead of adding a copy. created_key
-- is the form that added the recipe and never changes; save_key and
-- save_attempt are the last save. All are null for saves without a key.
ALTER TABLE recipes
    ADD COLUMN created_key  TEXT,
    ADD COLUMN save_key     TEXT,
    ADD COLUMN save_attempt INTEGER,
    ADD CHECK ((save_key IS NULL) = (save_attempt IS NULL));

-- One recipe per form. Per owner, so a key says nothing about other people's recipes.
CREATE UNIQUE INDEX recipes_owner_id_created_key_idx
    ON recipes (owner_id, created_key)
    WHERE created_key IS NOT NULL;
