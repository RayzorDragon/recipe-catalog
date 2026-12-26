-- End-to-end fixture (RC-31): a pastry cream with milk and eggs, and a fruit
-- tart made from it that its cook, the Auth Emulator's first test account
-- (user id test-cook-1, see deploy/dev/firebase/seed), wrongly labeled vegan.
-- Loaded after the server has migrated the database, by
-- .github/scripts/load-e2e-fixtures.sh. Only for test databases, never the NAS.
-- Safe to load twice: existing rows are left alone.
INSERT INTO recipes (id, title, servings, owner_id, dietary_labels)
VALUES ('e2e-pastry-cream', 'Pastry Cream', 4, NULL, '{vegetarian}'),
       ('e2e-fruit-tart', 'Fruit Tart', 8, 'test-cook-1', '{vegan}')
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note, linked_recipe_id, allergens)
VALUES ('e2e-pastry-cream', 0, 'milk', 2, 'cup', NULL, NULL, '{milk}'),
       ('e2e-pastry-cream', 1, 'egg yolks', 4, NULL, NULL, NULL, '{eggs}'),
       ('e2e-fruit-tart', 0, 'flour', 2, 'cup', NULL, NULL, '{wheat}'),
       ('e2e-fruit-tart', 1, 'pastry cream', 1, NULL, NULL, 'e2e-pastry-cream', '{}')
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-pastry-cream', 0, 'Whisk over low heat until thick.'),
       ('e2e-fruit-tart', 0, 'Fill the crust and top with fruit.')
ON CONFLICT (recipe_id, position) DO NOTHING;
