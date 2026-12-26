-- Allergens on each ingredient and dietary labels on each recipe (RC-31), as
-- codes from the fixed lists in core's Allergen and DietaryLabel; adding one
-- needs a migration. Recipes from before this have none: nobody has said.
ALTER TABLE recipe_ingredients
    ADD COLUMN allergens TEXT[] NOT NULL DEFAULT '{}'
        CHECK (allergens <@ ARRAY ['milk', 'eggs', 'fish', 'shellfish', 'tree-nuts', 'peanuts', 'wheat', 'soy', 'sesame']);

ALTER TABLE recipes
    ADD COLUMN dietary_labels TEXT[] NOT NULL DEFAULT '{}'
        CHECK (dietary_labels <@ ARRAY ['vegan', 'vegetarian', 'gluten-free', 'dairy-free', 'nut-free']);
