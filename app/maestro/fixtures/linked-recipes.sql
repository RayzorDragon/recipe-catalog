-- End-to-end fixture (RC-30): a pie crust and an apple pie whose crust links
-- to it. Loaded after the server has migrated the database, by
-- .github/scripts/load-e2e-fixtures.sh. Only for test databases, never the NAS.
-- Safe to load twice: existing rows are left alone.
INSERT INTO recipes (id, title, servings, yield_label, yield_amount, yield_singular, yield_plural)
VALUES ('e2e-pie-crust', 'Pie Crust', 8, '1 crust', 1, 'crust', 'crusts'),
       ('e2e-apple-pie', 'Apple Pie', 8, '1 pie', 1, 'pie', 'pies')
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note, linked_recipe_id)
VALUES ('e2e-pie-crust', 0, 'flour', 2.5, 'cup', NULL, NULL),
       ('e2e-pie-crust', 1, 'butter', 1, 'cup', 'cold', NULL),
       ('e2e-apple-pie', 0, 'pie crust', 1, NULL, NULL, 'e2e-pie-crust'),
       ('e2e-apple-pie', 1, 'apples', 6, NULL, 'sliced', NULL)
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-pie-crust', 0, 'Rub the butter into the flour and chill.'),
       ('e2e-apple-pie', 0, 'Fill the crust with apples and bake.')
ON CONFLICT (recipe_id, position) DO NOTHING;
