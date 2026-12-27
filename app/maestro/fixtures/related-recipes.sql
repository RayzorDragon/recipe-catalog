-- End-to-end fixture (RC-117): a roast chicken whose author picked two related
-- recipes, a gravy and the apple pie from linked-recipes.sql, which the
-- alphabet loads before this file. Only for test databases, never the NAS.
-- Safe to load twice: existing rows are left alone.
INSERT INTO recipes (id, title, servings)
VALUES ('e2e-pan-gravy', 'Pan Gravy', 4),
       ('e2e-roast-chicken', 'Roast Chicken', 4)
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit)
VALUES ('e2e-pan-gravy', 0, 'stock', 2, 'cup'),
       ('e2e-roast-chicken', 0, 'chicken', 1, NULL)
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-pan-gravy', 0, 'Simmer the stock until it thickens.'),
       ('e2e-roast-chicken', 0, 'Roast until golden.')
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO related_recipes (recipe_id, position, related_recipe_id)
VALUES ('e2e-roast-chicken', 0, 'e2e-pan-gravy'),
       ('e2e-roast-chicken', 1, 'e2e-apple-pie')
ON CONFLICT (recipe_id, position) DO NOTHING;
