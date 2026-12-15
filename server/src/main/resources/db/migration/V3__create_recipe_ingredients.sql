-- Structured ingredients (RC-19): an ordered list per recipe. The free-form
-- body stays until RC-23 moves the existing recipes over, so they start with
-- no rows here.
CREATE TABLE recipe_ingredients (
    recipe_id TEXT             NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    -- 0-based place in the recipe's list.
    position  INTEGER          NOT NULL CHECK (position >= 0),
    name      TEXT             NOT NULL CHECK (btrim(name) <> ''),
    -- A decimal (1.75), or a count when there's no unit. Null: no amount.
    quantity  DOUBLE PRECISION CHECK (quantity > 0),
    -- The fixed list in core's IngredientUnit; adding one needs a migration.
    unit      TEXT             CHECK (unit IN ('g', 'kg', 'ml', 'l', 'tsp', 'tbsp', 'cup', 'oz', 'lb', 'pinch')),
    note      TEXT,
    PRIMARY KEY (recipe_id, position),
    CHECK (unit IS NULL OR quantity IS NOT NULL)
);
