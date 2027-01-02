-- End-to-end fixture (RC-40): a recipe that the Auth Emulator's second test
-- account removed, with 30 days' notice, for the first one's recipes to link
-- to. Nothing in the app removes recipes yet (RC-54). Loaded after the server
-- has migrated the database, by .github/scripts/load-e2e-fixtures.sh. Only for
-- test databases, never the NAS. Safe to load twice: that starts the 30 days again.
INSERT INTO users (id, display_name)
VALUES ('test-cook-2', 'Chef Bo')
ON CONFLICT (id) DO UPDATE SET display_name = EXCLUDED.display_name;

INSERT INTO recipes (id, title, servings, owner_id)
VALUES ('e2e-lemon-curd', 'Lemon Curd', 4, 'test-cook-2')
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note, linked_recipe_id)
VALUES ('e2e-lemon-curd', 0, 'lemons', 3, NULL, NULL, NULL)
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-lemon-curd', 0, 'Stir over low heat until thick.')
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_removals (recipe_id, removal_date, announced)
VALUES ('e2e-lemon-curd', current_date + 30, true)
ON CONFLICT (recipe_id) DO UPDATE SET removal_date = EXCLUDED.removal_date;
