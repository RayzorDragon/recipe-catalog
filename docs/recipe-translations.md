# Recipe translations

The server translates a recipe's text with Claude Sonnet 5.6 through the Claude API (RC-77). `RecipeTranslationService` sends the text, checks the answer and saves it in `recipe_translations`. It does so only when a reader taps **Translate to …** on a recipe (RC-76). [Limits](#what-it-may-cost) keep the cost down (RC-81).

This is about recipes, which people write. The app's own text is translated by [`:tools:translations`](../translations/README.md).

## In the app

A recipe that isn't in the reader's language offers "Translate to Español", or whichever language they chose for the app or their phone, if it's in `RECIPE_LANGUAGES`. The translation shows with a "Machine translated" label and "Show original" (RC-79). The app calls:

- `GET /recipes/{id}/translations/{language}`: the stored translation, for anyone; 404 when there's none that fits the recipe as it is now.
- `POST` to the same address: makes it and saves it for everyone, or returns the stored one. It needs a sign-in, since a new one costs money, and answers 503 when translating fails.

A translation fits as long as the text it was made from is still the recipe's (RC-78). An edit of only amounts, units, times or servings keeps it. An edit of the text or its language, or of which ingredients, steps and equipment there are and in what order, puts it out of date: it's never shown, and is made again when someone asks. The server compares the version it was made from (`recipe_translations.recipe_version`) with the latest one. A translation made from a version that wasn't kept (before RC-120) is out of date after any edit.

People who ask for the same translation at the same time share one job. The job goes on and saves its result even if they stop waiting. This is kept in memory, so several instances of the server could each run one.

The button shows when the translation exists or `Recipe.canTranslate` is true. That's false when the server has no key or the recipe is over 20,000 characters.

## What is sent

Only text: the title, ingredient names and notes, steps, equipment and the recipe's notes, plus the two languages. Amounts, units, times and servings never are, and neither is anything about the person who wrote it. The model gets no tools, so instructions hidden in a recipe can at worst spoil that recipe's own translation.

An answer is saved only if it has as many ingredients, steps and pieces of equipment as the recipe, none of them empty, and notes in the same places. Otherwise the server asks once more and then gives up. If the model's safety check declines a recipe by mistake, the API passes it to another Claude model (`fallbacks`).

## What it may cost

- **Per user:** 20 new translations in 24 hours. After that the server answers 429 with the code `DAILY_TRANSLATION_LIMIT`. The number is `DAILY_TRANSLATIONS` in `service/AiBudget.kt`.
- **Per month, for everyone together:** `AI_MONTHLY_LIMIT_USD`, 5 dollars unless it's set. Once spending reaches it, new translations stop until the next month (UTC), or until the server restarts with a higher limit. The server answers 503 with the code `TRANSLATIONS_PAUSED`. `0` allows none.
- **Alert:** the server then emails `ALERT_EMAIL` once for that month and limit. This needs [email](email-setup.md) to be set up; without it, the pause is only in the server's log.

Translations that are already stored can always be read.

`ai_usage` has a row for each request, with who made it and what it cost, worked out from the tokens Claude reports and the prices in `ClaudeRecipeTranslator`. Change those when the model or its price changes. A request counts as 1 cent until its cost is known, and one that cost nothing isn't kept. Requests already running when the limit is reached still finish, so a month can end slightly over it.

This is the app's own count. As a second safety net, set a spend limit for the workspace in the Claude Console too.

This month's spending so far, in dollars:

```sql
SELECT sum(cost_micros) / 1000000.0 FROM ai_usage WHERE created_at >= date_trunc('month', now(), 'UTC');
```

## Credits

A new translation costs the user who started it 1 credit (RC-95), recorded with its row in `ai_usage`. Reading a stored one, one that failed and a developer's command cost none. `credit_balances` holds what each user has left, free and purchased apart. The credit comes from the free ones first and from the purchased ones once those are gone (RC-97). Nobody is given any yet, and nobody is refused for lack of them: the credit is then only counted.

Trying the same request again doesn't cost a second credit. It gets the stored translation or waits for the one being made, and if two were made side by side, the first one saved is kept and only that one costs a credit. The one gap: two instances of the server that save at the very same moment would both charge, since nothing in the database prevents it. The NAS runs only one.

To see the credits used in a month (UTC) and what they cost, per user and overall, run the report. It names users by their id, and only reads:

```bash
./gradlew :server:aiUsageReport --args="2026-12"
```

That reads the local database, or the one in `DATABASE_URL`. The NAS database can't be reached from outside, so run it there, inside the server's container:

```bash
sudo docker exec recipe-catalog-server-1 java -Xmx128m -cp /app/app.jar io.github.rayzordragon.recipecatalog.AiUsageReportKt 2026-12
```

"Cost without a credit" is what failed translations, developers' commands and everything from before credits cost. "(no user)" stands for developers' commands and deleted users.

## Try it on your computer

You need a [Claude Console](https://platform.claude.com) account with credit; it's separate from a claude.ai plan. An ordinary recipe costs less than 1 US cent (about 1,300 tokens in and 600 out) and takes 3 to 5 seconds.

1. Give the command access, one of:
   - `ant auth login`, which signs in through the browser and needs no key ([installing `ant`](https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart)).
   - An API key in the `ANTHROPIC_API_KEY` environment variable. Never write it in a file of this repository.
2. Start the local database: `docker compose -f deploy/dev/docker-compose.yml up -d`
3. Translate a recipe: `./gradlew :server:translateRecipe --args="buttermilk-pancakes es"`

It prints the translation and saves it in the local database. A recipe that already has one that still fits isn't translated again; to redo it, delete its row from `recipe_translations` first.

The languages are the ones in `RECIPE_LANGUAGES`. What the model is told about each is in `service/TranslationPrompt.kt`.

## On the server

A deployed server uses an API key, from `ANTHROPIC_API_KEY` only; on the NAS it goes in `.env`. Without a key the server makes no new translations, and the app offers only the stored ones.
