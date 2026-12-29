# Recipe translations

The server translates a recipe's text with Claude Sonnet 5.6 through the Claude API (RC-77). `RecipeTranslationService` sends the text, checks the answer and saves it in `recipe_translations`. It does so only when a reader taps **Translate to …** on a recipe (RC-76). The daily limit and spending cap are RC-81.

This is about recipes, which people write. The app's own text is translated by [`:tools:translations`](../translations/README.md).

## In the app

A recipe that isn't in the reader's language offers "Translate to Español", or whichever language they chose for the app or their phone, if it's in `RECIPE_LANGUAGES`. The translation shows with a "Machine translated" label and "Show original" (RC-79). The app calls:

- `GET /recipes/{id}/translations/{language}`: the stored translation of the recipe's current version, for anyone; 404 when there's none.
- `POST` to the same address: makes it and saves it for everyone, or returns the stored one. It needs a sign-in, since a new one costs money, and answers 503 when translating fails.

People who ask for the same translation at the same time share one job. The job goes on and saves its result even if they stop waiting. This is kept in memory, so several instances of the server could each run one.

The button shows when the translation exists or `Recipe.canTranslate` is true. That's false when the server has no key or the recipe is over 20,000 characters.

## What is sent

Only text: the title, ingredient names and notes, steps, equipment and the recipe's notes, plus the two languages. Amounts, units, times and servings never are, and neither is anything about the person who wrote it. The model gets no tools, so instructions hidden in a recipe can at worst spoil that recipe's own translation.

An answer is saved only if it has as many ingredients, steps and pieces of equipment as the recipe, none of them empty, and notes in the same places. Otherwise the server asks once more and then gives up. If the model's safety check declines a recipe by mistake, the API passes it to another Claude model (`fallbacks`).

## Try it on your computer

You need a [Claude Console](https://platform.claude.com) account with credit; it's separate from a claude.ai plan. An ordinary recipe costs less than 1 US cent (about 1,300 tokens in and 600 out) and takes 3 to 5 seconds.

1. Give the command access, one of:
   - `ant auth login`, which signs in through the browser and needs no key ([installing `ant`](https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart)).
   - An API key in the `ANTHROPIC_API_KEY` environment variable. Never write it in a file of this repository.
2. Start the local database: `docker compose -f deploy/dev/docker-compose.yml up -d`
3. Translate a recipe: `./gradlew :server:translateRecipe --args="buttermilk-pancakes es"`

It prints the translation and saves it in the local database. A recipe that already has one of its current version isn't translated again; to redo it, delete its row from `recipe_translations` first.

The languages are the ones in `RECIPE_LANGUAGES`. What the model is told about each is in `service/TranslationPrompt.kt`.

## On the server

A deployed server uses an API key, from `ANTHROPIC_API_KEY` only; on the NAS it goes in `.env`. **Leave it empty until RC-81 is in**: until then the only limit is 60 requests a minute for each signed-in user. Without a key the server makes no new translations, and the app offers only the stored ones.
