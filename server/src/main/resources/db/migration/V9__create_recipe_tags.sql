-- Tags to find recipes by (RC-28). Stored normalized, trimmed and lower-case,
-- so "Dessert " and "dessert" are one tag; the primary key keeps each tag once
-- per recipe. GET /recipes?tag= looks recipes up by tag, hence the index.
CREATE TABLE recipe_tags (
    recipe_id TEXT NOT NULL REFERENCES recipes(id) ON DELETE CASCADE,
    tag       TEXT NOT NULL CHECK (tag <> '' AND tag = lower(btrim(tag))),
    PRIMARY KEY (recipe_id, tag)
);

CREATE INDEX recipe_tags_tag ON recipe_tags (tag);
