-- Ordered instruction steps (RC-20). Like ingredients, existing recipes have
-- none until RC-23 moves their body text over. "At least one step" is checked
-- when a recipe is validated, since a row constraint can't count rows.
CREATE TABLE recipe_steps (
    recipe_id TEXT    NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    -- 0-based place in the recipe; shown as 1, 2, 3...
    position  INTEGER NOT NULL CHECK (position >= 0),
    text      TEXT    NOT NULL CHECK (btrim(text) <> ''),
    PRIMARY KEY (recipe_id, position)
);
