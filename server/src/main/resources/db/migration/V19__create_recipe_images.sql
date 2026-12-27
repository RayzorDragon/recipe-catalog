-- A recipe's photos (RC-29), in order: position 0 is the cover, the rest the
-- gallery. Only their descriptions are here; the photos themselves are files
-- named after the id, in the folder IMAGES_DIR.
CREATE TABLE recipe_images (
    -- A random UUID picked by the server.
    id        TEXT    PRIMARY KEY,
    recipe_id TEXT    NOT NULL REFERENCES recipes (id) ON DELETE CASCADE,
    position  INTEGER NOT NULL CHECK (position >= 0),
    -- What the photo shows, for screen readers. NULL to use the recipe's title.
    alt_text  TEXT    CHECK (btrim(alt_text) <> ''),
    UNIQUE (recipe_id, position)
);
