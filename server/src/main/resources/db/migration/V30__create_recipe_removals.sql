-- Recipes that are going to be deleted (RC-40): their owner removed them while
-- other people's recipes still linked to them. Deleting one drops its row, and
-- dropping the row alone would keep the recipe.
CREATE TABLE recipe_removals (
    recipe_id    TEXT    PRIMARY KEY REFERENCES recipes (id) ON DELETE CASCADE,
    -- The last day it's there, whatever the time zone; it's deleted after that.
    removal_date DATE    NOT NULL,
    -- Whether the notifications and emails about it have gone out.
    announced    BOOLEAN NOT NULL DEFAULT false
);
