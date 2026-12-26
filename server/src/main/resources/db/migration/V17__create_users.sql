-- What the server knows about a signed-in user (RC-73), by Firebase uid. A
-- user gets a row the first time the app sends their language, so other
-- tables' owner ids may have none here.
CREATE TABLE users (
    id                 TEXT PRIMARY KEY CHECK (id <> ''),
    preferred_language TEXT NOT NULL CHECK (preferred_language <> '')
);
