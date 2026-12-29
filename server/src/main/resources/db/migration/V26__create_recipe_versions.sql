-- Earlier versions of recipes (RC-120). Every save that replaces a recipe first
-- copies what it replaces here, and the copy never changes. The current version
-- isn't here but in recipes and its tables, so recipes from before this table
-- have one version: the one they're at. Deleting a recipe deletes its versions.
CREATE TABLE recipe_versions (
    recipe_id TEXT    NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    version   INTEGER NOT NULL CHECK (version > 0),
    -- The recipe as the API writes it, without what isn't part of a version:
    -- photos, translations and everything worked out from other recipes.
    content   JSONB   NOT NULL,
    saved_over_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (recipe_id, version)
);

-- The version of the linked recipe an ingredient stays on, or null to follow
-- the latest, which every link from before this does.
ALTER TABLE recipe_ingredients
    ADD COLUMN linked_version INTEGER CHECK (linked_version > 0),
    ADD CONSTRAINT recipe_ingredients_version_needs_link CHECK (linked_version IS NULL OR linked_recipe_id IS NOT NULL);
