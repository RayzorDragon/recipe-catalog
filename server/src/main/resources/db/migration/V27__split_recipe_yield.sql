-- The yield as an amount and an item (RC-118), so a scaled recipe can say "2
-- pies". yield_label stays as written: it's what apps from before this show,
-- and all there is for a yield that can't be split, such as "2-3 dozen".
ALTER TABLE recipes
    ADD COLUMN yield_amount   DOUBLE PRECISION CHECK (yield_amount > 0),
    -- The item's name for one or less ("pie") and for more than one ("pies").
    ADD COLUMN yield_singular TEXT CHECK (btrim(yield_singular) <> ''),
    ADD COLUMN yield_plural   TEXT CHECK (btrim(yield_plural) <> ''),
    ADD CONSTRAINT recipes_yield_item_has_amount
        CHECK ((yield_amount IS NULL) = (yield_singular IS NULL AND yield_plural IS NULL)),
    ADD CONSTRAINT recipes_yield_amount_has_label
        CHECK (yield_amount IS NULL OR yield_label IS NOT NULL);

-- Splits yields that start with a number and then words. Not split: a number
-- with a thousands mark ("1,000 cookies"), a mixed number ("1 1/2 loaves") and
-- a range ("2 to 3 dozen"). The text gives one form of the item; the other
-- stays empty until the cook fills it in, rather than guessing it here. Old
-- versions in recipe_versions never change, so they keep only their text.
UPDATE recipes
SET yield_amount   = split.amount,
    yield_singular = CASE WHEN split.amount <= 1 THEN split.item END,
    yield_plural   = CASE WHEN split.amount > 1 THEN split.item END
FROM (
    SELECT id, replace(parts[1], ',', '.')::DOUBLE PRECISION AS amount, parts[2] AS item
    FROM (
        SELECT id, regexp_match(
            btrim(yield_label),
            '^(\d{1,9}(?:[.,]\d{1,2})?)\s+((?!(?:to|or|and)\s)[^\s\d½⅓⅔¼¾⅛⅜⅝⅞/.,–—-].*)$',
            'i'
        ) AS parts
        FROM recipes
    ) AS matched
    WHERE parts IS NOT NULL
) AS split
WHERE recipes.id = split.id AND split.amount > 0;
