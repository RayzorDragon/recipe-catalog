-- Notes, language and source credit (RC-21). Existing recipes are English and
-- have no notes or source. Translations (RC-17) read language as the original.
ALTER TABLE recipes
    ADD COLUMN notes         TEXT,
    -- BCP 47 tag, same pattern as core's RecipeValidation.
    ADD COLUMN language      TEXT NOT NULL DEFAULT 'en'
        CHECK (language ~ '^[a-z]{2,3}(-[A-Z][a-z]{3})?(-([A-Z]{2}|[0-9]{3}))?$'),
    ADD COLUMN source_name   TEXT,
    ADD COLUMN source_author TEXT,
    ADD COLUMN source_url    TEXT CHECK (source_url ~* '^https?://[^\s/?#]+\S*$');
