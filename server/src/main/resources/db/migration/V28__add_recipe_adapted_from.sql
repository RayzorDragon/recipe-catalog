-- What a recipe was copied from (RC-43). Set when the copy is made and never
-- changed by a save, so the credit can't be edited away. All null or false for
-- a recipe that isn't a copy.
ALTER TABLE recipes
    -- The original, for the link. Deleting the original only takes the link away.
    ADD COLUMN adapted_from_id TEXT REFERENCES recipes (id) ON DELETE SET NULL,
    -- The original's title when it was copied, which stays when it's deleted.
    ADD COLUMN adapted_from_title TEXT,
    -- The Firebase uid of the original's owner; null when it had none. Not their
    -- name: that's looked up, so it's always the one they show now, if any.
    ADD COLUMN adapted_from_owner_id TEXT CHECK (adapted_from_owner_id <> ''),
    -- True once the original's owner deleted their account. Whatever deletes a
    -- user sets this and clears their uid above.
    ADD COLUMN adapted_from_former_member BOOLEAN NOT NULL DEFAULT false,
    ADD CONSTRAINT recipes_adapted_from_needs_title CHECK (
        adapted_from_title IS NOT NULL
        OR (adapted_from_id IS NULL AND adapted_from_owner_id IS NULL AND NOT adapted_from_former_member)
    ),
    ADD CONSTRAINT recipes_former_member_has_no_id CHECK (NOT adapted_from_former_member OR adapted_from_owner_id IS NULL);

-- Deleting a recipe looks up its copies.
CREATE INDEX recipes_adapted_from_id_idx ON recipes (adapted_from_id);
