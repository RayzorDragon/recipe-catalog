-- Prep, cook and total time in whole minutes (RC-27), each optional. Total is
-- only stored when it's more than prep plus cook (resting, overnight chilling);
-- otherwise the apps add the two. "Total can't be less than prep plus cook" is
-- checked when a recipe is validated.
ALTER TABLE recipes
    ADD COLUMN prep_minutes  INTEGER CHECK (prep_minutes >= 0),
    ADD COLUMN cook_minutes  INTEGER CHECK (cook_minutes >= 0),
    ADD COLUMN total_minutes INTEGER CHECK (total_minutes >= 0);
