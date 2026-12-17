-- Component recipes (RC-30): an ingredient can be made from another recipe,
-- such as a pie crust used by several pies. Null for a plain ingredient.
-- The reference blocks deleting a recipe that others still use; RC-40 decides
-- what deleting does to those links.
ALTER TABLE recipe_ingredients
    ADD COLUMN linked_recipe_id TEXT REFERENCES recipes (id);

-- "Used in" looks recipes up by the recipe they link to.
CREATE INDEX recipe_ingredients_linked_recipe_id_idx
    ON recipe_ingredients (linked_recipe_id)
    WHERE linked_recipe_id IS NOT NULL;
