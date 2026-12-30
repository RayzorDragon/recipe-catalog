-- End-to-end fixture (RC-43): a recipe of the Auth Emulator's second test
-- account, who shows others the name Chef Bo, for the first one to copy. Its own
-- recipe, since each run leaves a copy with the same title in the list. Loaded
-- after the server has migrated the database, by
-- .github/scripts/load-e2e-fixtures.sh. Only for test databases, never the NAS.
-- Safe to load twice.
INSERT INTO users (id, display_name)
VALUES ('test-cook-2', 'Chef Bo')
ON CONFLICT (id) DO UPDATE SET display_name = EXCLUDED.display_name;

INSERT INTO recipes (id, title, servings, owner_id)
VALUES ('e2e-rice-pudding', 'Rice Pudding', 4, 'test-cook-2')
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note, linked_recipe_id)
VALUES ('e2e-rice-pudding', 0, 'short-grain rice', 1, 'cup', NULL, NULL)
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-rice-pudding', 0, 'Simmer the rice in milk.')
ON CONFLICT (recipe_id, position) DO NOTHING;
