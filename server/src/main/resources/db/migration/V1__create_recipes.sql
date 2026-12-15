-- MVP recipes: one free-form text body each. Structured fields (ingredients,
-- steps, servings) arrive in later migrations (epic RC-12).
CREATE TABLE recipes (
    id          TEXT   PRIMARY KEY,
    title       TEXT   NOT NULL,
    body        TEXT   NOT NULL,
    -- Set by the database on insert; the API lists recipes in this order.
    added_order BIGINT GENERATED ALWAYS AS IDENTITY UNIQUE
);
