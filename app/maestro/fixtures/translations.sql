-- End-to-end fixture (RC-74): a soup written in English with a Spanish
-- translation. Loaded after the server has migrated the database, by
-- .github/scripts/load-e2e-fixtures.sh. Only for test databases, never the NAS.
-- Safe to load twice: existing rows are left alone.
INSERT INTO recipes (id, title, servings)
VALUES ('e2e-tortilla-soup', 'Tortilla Soup', 4)
ON CONFLICT (id) DO NOTHING;

INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note)
VALUES ('e2e-tortilla-soup', 0, 'chicken broth', 6, 'cup', NULL),
       ('e2e-tortilla-soup', 1, 'corn tortillas', 8, NULL, 'cut in strips')
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_steps (recipe_id, position, text)
VALUES ('e2e-tortilla-soup', 0, 'Fry the tortillas and pour the hot broth over them.')
ON CONFLICT (recipe_id, position) DO NOTHING;

INSERT INTO recipe_translations (recipe_id, language, title, ingredient_names, ingredient_notes, steps, machine_translated, reviewed, recipe_version)
VALUES ('e2e-tortilla-soup', 'es', 'Sopa de tortilla', '{caldo de pollo,tortillas de maíz}', '{NULL,cortadas en tiras}',
        '{Fría las tortillas y vierta el caldo caliente encima.}', TRUE, FALSE, 1)
ON CONFLICT (recipe_id, language) DO NOTHING;
