-- Special equipment a recipe needs (RC-22), in the order listed. Existing
-- recipes need none. Each item is stored once per recipe, ignoring case and
-- surrounding spaces: the server drops duplicates before saving, and the
-- unique index makes sure of it.
CREATE TABLE recipe_equipment (
    recipe_id TEXT    NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    -- 0-based place in the list.
    position  INTEGER NOT NULL CHECK (position >= 0),
    name      TEXT    NOT NULL CHECK (btrim(name) <> ''),
    PRIMARY KEY (recipe_id, position)
);

CREATE UNIQUE INDEX recipe_equipment_name_once ON recipe_equipment (recipe_id, lower(btrim(name)));
