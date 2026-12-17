-- Who may change a recipe (RC-36): the Firebase uid of the user who added it.
-- Recipes from before sign-in (the seeded ones) have none, so nobody can edit
-- or delete them through the API; deploy/nas/README.md says how to claim them.
ALTER TABLE recipes ADD COLUMN owner_id TEXT CHECK (owner_id <> '');
