-- The app's own key for an upload (RC-50), so that sending a photo again after
-- a timeout doesn't add it twice. NULL for photos sent without one.
ALTER TABLE recipe_images ADD COLUMN upload_key TEXT;
ALTER TABLE recipe_images ADD UNIQUE (recipe_id, upload_key);
