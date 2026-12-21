-- End-to-end fixture (RC-122): a recipe owned by the Auth Emulator's second
-- test account (user id test-cook-2, see deploy/dev/firebase/seed), so a flow
-- can check that the first test account can't edit it. Loaded after the server
-- has migrated the database, by .github/scripts/load-e2e-fixtures.sh. Only for
-- test databases, never the NAS. Safe to load twice: existing rows are left alone.
INSERT INTO recipes (id, title, servings, owner_id)
VALUES ('e2e-green-salad', 'Green Salad', 2, 'test-cook-2')
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note, linked_recipe_id)
VALUES ('e2e-green-salad', 0, 'lettuce', 1, NULL, NULL, NULL)
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-green-salad', 0, 'Wash and dress the lettuce.')
ON CONFLICT (recipe_id, position) DO NOTHING;
