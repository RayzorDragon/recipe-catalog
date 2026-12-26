-- A recipe's text in other languages (RC-74): one row per recipe and
-- language. The recipe itself stays in its original language
-- (recipes.language); amounts, units, times and servings aren't text, so they
-- are only there. Nothing writes translations yet (RC-77).
CREATE TABLE recipe_translations (
    recipe_id          TEXT    NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    -- A BCP 47 tag, like recipes.language.
    language           TEXT    NOT NULL CHECK (language <> ''),
    title              TEXT    NOT NULL CHECK (btrim(title) <> ''),
    -- One name and one note per ingredient, in the recipe's order. A NULL
    -- note is an ingredient without one.
    ingredient_names   TEXT[]  NOT NULL DEFAULT '{}',
    ingredient_notes   TEXT[]  NOT NULL DEFAULT '{}',
    steps              TEXT[]  NOT NULL DEFAULT '{}',
    equipment          TEXT[]  NOT NULL DEFAULT '{}',
    notes              TEXT,
    -- Whether a machine wrote it, and whether a person has approved it.
    machine_translated BOOLEAN NOT NULL,
    reviewed           BOOLEAN NOT NULL,
    -- The recipes.version it was made from; older than the recipe's when the
    -- original has been edited since.
    recipe_version     INTEGER NOT NULL CHECK (recipe_version > 0),
    PRIMARY KEY (recipe_id, language),
    CHECK (cardinality(ingredient_names) = cardinality(ingredient_notes))
);
