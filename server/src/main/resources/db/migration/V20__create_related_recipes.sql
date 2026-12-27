-- Related recipes (RC-117): recipes the author picked to go with this one, in
-- their order, such as a gravy for a roast. Apart from the recipes its
-- ingredients link to. A recipe can't be related to itself or listed twice.
-- Deleting a recipe takes it off the lists it's on.
CREATE TABLE related_recipes (
    recipe_id         TEXT    NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    -- 0-based place in the list.
    position          INTEGER NOT NULL CHECK (position >= 0),
    related_recipe_id TEXT    NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    PRIMARY KEY (recipe_id, position),
    CONSTRAINT related_recipes_once UNIQUE (recipe_id, related_recipe_id),
    CONSTRAINT related_recipes_not_itself CHECK (related_recipe_id <> recipe_id)
);

-- Deleting a recipe looks up the lists it's on.
CREATE INDEX related_recipes_related_recipe_id_idx ON related_recipes (related_recipe_id);
