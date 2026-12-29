-- End-to-end fixture (RC-120): a shortcrust that was changed once, whose first
-- version is kept, and a quiche whose crust stays on that version. Both belong
-- to the Auth Emulator's first test account. Loaded after the server has
-- migrated the database, by .github/scripts/load-e2e-fixtures.sh. Only for test
-- databases, never the NAS. Safe to load twice: existing rows are left alone.
INSERT INTO recipes (id, title, servings, owner_id, version)
VALUES ('e2e-shortcrust', 'Shortcrust', 8, 'test-cook-1', 2),
       ('e2e-quiche', 'Leek Quiche', 6, 'test-cook-1', 1)
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note, linked_recipe_id, linked_version)
VALUES ('e2e-shortcrust', 0, 'butter', 1, 'cup', NULL, NULL, NULL),
       ('e2e-quiche', 0, 'shortcrust', 1, NULL, NULL, 'e2e-shortcrust', 1),
       ('e2e-quiche', 1, 'leeks', 3, NULL, NULL, NULL, NULL)
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-shortcrust', 0, 'Rub in the butter.'),
       ('e2e-quiche', 0, 'Fill the crust and bake.')
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_versions (recipe_id, version, content)
VALUES ('e2e-shortcrust', 1, '{
  "id": "e2e-shortcrust", "title": "Shortcrust", "servings": 8, "language": "en", "version": 1,
  "ingredients": [{"name": "lard", "quantity": 1, "unit": "cup", "allergens": []}],
  "steps": ["Rub in the lard."]
}')
ON CONFLICT (recipe_id, version) DO NOTHING;
