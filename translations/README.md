# Translating the app

The app's text is drafted by machine and reviewed by friends who speak each language. `es.json` (Spanish) and `fil.json` (Filipino) hold every translation with its status, and are the source: once a language is in the app, its `values-<language>/strings.xml` files are written from them. Don't edit those.

| Status | Meaning |
| --- | --- |
| `needs review` | Written by the machine. It still ships. |
| `reviewed` | Approved or written by a person. The tool never replaces it. |
| `needs review: English changed` | A person reviewed it, then the English changed. Their wording stays in the app, and `suggestion` holds a new machine draft. |

## After adding or changing English text

1. Write a note for translators in a comment on the line right above the string: where it appears, what each placeholder stands for, and any length limit. The build fails without one. Friends see it too, so write it for someone who doesn't code.
2. Draft the new and changed strings, and commit the result. This uses the Claude Code signed in on your computer (`claude`), so it needs no API key.

```bash
./gradlew :tools:translations:run --args="draft"
```

You can skip step 2: until the next draft, the app shows new text in English and the old translation of changed text.

## Getting a review

1. Export what needs review to `translations/review/es.csv` and `fil.csv` (not committed).

```bash
./gradlew :tools:translations:run --args="export"
```

2. In Google Sheets, open a blank sheet, choose **File → Import → Upload**, pick the CSV, and **turn off "Convert text to numbers, dates, and formulas"**. Share the sheet with your friend as an editor.
3. Tell your friend: for each row, type **yes** if the translation reads well, or type better wording in the next column. Keep codes like `%1$s`; the app replaces them with a name or number. It's fine to leave rows for later.
4. When they're done, choose **File → Download → Comma-separated values** and import it.

```bash
./gradlew :tools:translations:run --args="import es /path/to/file.csv"
```

Rows left empty still need review. The import lists any answer it couldn't use and why, such as a missing `%1$s`. The same sheet can be imported again after more rows are done.

## Seeing what's left

CI shows the number of unreviewed strings per language on each run's summary. It never fails a build. To see it locally:

```bash
./gradlew :tools:translations:run --args="report"
```

## Adding a language

1. Add it to `Language` in `tools/translations`, with guidance for the translator, and run `draft`.
2. To show it in the app, add its tag to `APP_LANGUAGES`, Android's `locales_config.xml` and iOS's `CFBundleLocalizations`, then write its files:

```bash
./gradlew :tools:translations:run --args="resources"
```
