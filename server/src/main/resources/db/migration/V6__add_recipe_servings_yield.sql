-- Servings and yield (RC-25). Existing recipes have neither until RC-23 moves
-- their body text over; "servings is required" is checked when a recipe is
-- validated, like "at least one step".
ALTER TABLE recipes
    ADD COLUMN servings    INTEGER CHECK (servings > 0),
    -- What the recipe makes, e.g. "1 loaf". Sent in the API as "yield".
    ADD COLUMN yield_label TEXT    CHECK (btrim(yield_label) <> '');
