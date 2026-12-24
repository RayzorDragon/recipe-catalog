package io.github.rayzordragon.recipecatalog.architecture

import io.github.rayzordragon.recipecatalog.architecture.ArchitectureTest.Companion.productionFiles
import io.github.rayzordragon.recipecatalog.architecture.ArchitectureTest.Companion.projectRoot
import io.github.rayzordragon.recipecatalog.architecture.ArchitectureTest.Companion.relativePath
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Localization rules (RC-64): UI text comes from Compose resources, counts
 * use plurals, values go in through positional placeholders, and every
 * translation matches English. A string a language lacks falls back to
 * English at runtime; [translations_everyLanguage_reportsMissingStrings]
 * lists those in the CI log and job summary without failing the build.
 */
class LocalizationTest {

    @Test
    fun composables_appSource_showNoHardCodedText() {
        val composables = productionFiles
            .filter { it.relativePath().startsWith("app/") }
            .flatMap { file ->
                file.functions(includeNested = true, includeLocal = true)
                    .filter { function -> function.annotations.any { it.name == "Composable" } }
                    .map { file to it }
            }
        if (composables.isEmpty()) fail("Found no composables in app/; update LocalizationTest if the code moved")

        val violations = composables.flatMap { (file, function) ->
            val firstLine = function.location.split(":").let { it[it.size - 2].toInt() }
            HardCodedText.find(function.text).map { found ->
                val line = firstLine + found.substringBefore(':').toInt() - 1
                "${file.relativePath()}:$line in ${function.name}: ${found.substringAfter(": ")}"
            } + CONCATENATED_RESOURCE.findAll(function.text).map {
                "${file.relativePath()} in ${function.name} joins resource text with +: ${it.value.trim()}"
            }
        }.distinct()
        assertNone(
            rule = "Composables show text from Compose resources (stringResource / pluralStringResource), " +
                "with values passed as format arguments, never hard-coded or joined with +. Text no user " +
                "sees can end its line with `// not translated: <reason>`",
            violations = violations,
        )
    }

    @Test
    fun stringResources_everyLanguage_usePositionalPlaceholdersAndPlurals() {
        val files = stringFiles()

        val violations = files.flatMap { file ->
            file.entries.flatMap { (name, entry) ->
                entry.texts.mapNotNull { text ->
                    when {
                        !StringResources.hasOnlyPositionalPlaceholders(text) ->
                            "${file.path} $name: number each placeholder (%1\$s, %2\$s) so translators can reorder them: \"$text\""
                        !entry.isPlural && StringResources.isCountInWords(text) ->
                            "${file.path} $name: a count with words needs <plurals>, so each language can inflect it: \"$text\""
                        "\\'" in text || "\\\"" in text ->
                            "${file.path} $name: Compose shows \\' and \\\" with the backslash; write ’ or “ ” instead: \"$text\""
                        else -> null
                    }
                }
            } + file.entries.filter { (_, entry) -> entry.isPlural && "other" !in entry.quantities }
                .map { (name, _) -> "${file.path} $name: <plurals> needs an \"other\" item" }
        }
        assertNone("String resources use positional placeholders, counts use plurals, and quotes need no backslash", violations)
    }

    @Test
    fun translations_everyLanguage_matchEnglishNamesAndPlaceholders() {
        val groups = resourceGroups()

        val violations = groups.flatMap { (english, translations) ->
            translations.flatMap { file -> translationErrors(english, file) }
        }
        assertNone("Each translation matches an English string, with the same placeholders", violations)
    }

    @Test
    fun translations_everyLanguage_reportsMissingStrings() {
        val groups = resourceGroups()

        val report = groups.joinToString("\n") { (english, translations) -> missingTranslationsReport(english, translations) }

        // CI prints the annotations file, so GitHub shows each line as a
        // warning on the run, and adds the report to the job summary (ci.yml).
        val annotations = groups.flatMap { (english, translations) ->
            translations.mapNotNull { file ->
                val missing = missingNames(english, file)
                if (missing.isEmpty()) null
                else "::warning file=${file.path},title=Missing translations::${file.language} falls back to " +
                    "English for ${missing.size}: ${missing.joinToString(", ")}"
            }
        }
        System.getProperty("translationReportDir")?.let(::File)?.apply {
            mkdirs()
            resolve("missing.md").writeText(report)
            resolve("annotations.txt").writeText(annotations.joinToString("\n", postfix = "\n").trimStart())
        }
        assertTrue(report.startsWith("## Translations"), report)
    }

    @Test
    fun appLanguages_everyList_matchesTheTranslations() {
        // values-pt-rBR holds pt-BR; plain values holds English.
        val byModule = stringFiles().groupBy({ it.path.substringBeforeLast("/values") }) { it.language.replace("-r", "-").ifEmpty { "en" } }
            .mapValues { (_, languages) -> languages.toSet() }
        val translated = byModule.values.flatten().toSet()

        val lists = mapOf(
            "app/platform/src/commonMain/kotlin/io/github/rayzordragon/recipecatalog/platform/AppLanguage.kt" to
                languagesIn(Regex("""APP_LANGUAGES = listOf\(([^)]*)\)"""), Regex(""""([^"]+)"""")),
            "app/androidApp/src/main/res/xml/locales_config.xml" to
                languagesIn(Regex("""<locale-config([\s\S]*)</locale-config>"""), Regex("""<locale android:name="([^"]+)"""")),
            "app/iosApp/iosApp/Info.plist" to
                languagesIn(Regex("""<key>CFBundleLocalizations</key>\s*<array>([\s\S]*?)</array>"""), Regex("""<string>([^<]+)</string>""")),
        ).mapValues { (path, read) -> read(File(projectRoot, path).readText()) } + byModule

        assertNone(
            rule = "The app's languages are listed the same everywhere: every module's composeResources/values folders, " +
                "APP_LANGUAGES, Android's locales_config.xml and iOS's CFBundleLocalizations",
            violations = lists.filterValues { it != translated }.map { (path, found) -> "$path lists $found, but the app has $translated" },
        )
    }

    @Test
    fun hardCodedText_wordsInLiterals_findsEachLine() {
        val source = """
            Text("Hello")
            Text(text = "Serves ${'$'}count")
            Button(onClick = {}) { Text(""${'"'}Save""${'"'}) }
        """.trimIndent()

        val found = HardCodedText.find(source)

        assertEquals(listOf(1, 2, 3), found.map { it.substringBefore(':').toInt() })
    }

    @Test
    fun hardCodedText_resourcesTemplatesAndComments_findsNothing() {
        val source = """
            // Text("A comment")
            /* Text("Block comment") */
            Text(stringResource(Res.string.retry))
            Text("${'$'}whole ${'$'}{fraction.glyph}")
            Text("·")
            Text("${'$'}{if (a) "x" else "y"}")
            val quote = '"'
            Modifier.testTag("recipe_list") // not translated: test tag
        """.trimIndent()

        val found = HardCodedText.find(source)

        assertEquals(emptyList(), found)
    }

    @Test
    fun placeholders_positionalUnnumberedAndPercent_readsEachKind() {
        val text = "%1\$s of %2\$d, %s at %.1f, 100%%"

        val result = StringResources.placeholders(text)

        assertEquals(listOf("%1\$s", "%2\$d", "%s", "%.1f"), result)
    }

    @Test
    fun hasOnlyPositionalPlaceholders_unnumberedPlaceholder_returnsFalse() {
        val text = "%s by %s"

        val result = StringResources.hasOnlyPositionalPlaceholders(text)

        assertFalse(result)
    }

    @Test
    fun isCountInWords_countWithWordsOrAlone_flagsOnlyWords() {
        val texts = listOf("%1\$d recipes", "%1\$d.", "Serves %1\$s")

        val result = texts.map(StringResources::isCountInWords)

        assertEquals(listOf(true, false, false), result)
    }

    @Test
    fun translationErrors_unknownNameAndWrongPlaceholders_listsBoth() {
        val english = parse("", """<string name="by">By %1${'$'}s</string><plurals name="serves"><item quantity="other">Serves %1${'$'}d</item></plurals>""")
        val spanish = parse("es", """<string name="by">De %2${'$'}s</string><string name="extra">Extra</string><plurals name="serves"><item quantity="other">Para %1${'$'}d</item></plurals>""")

        val errors = translationErrors(english, spanish)

        assertEquals(2, errors.size, errors.toString())
        assertTrue(errors.any { "extra" in it } && errors.any { " by:" in it })
    }

    @Test
    fun missingTranslationsReport_languageLacksStrings_listsThemByLanguage() {
        val english = parse("", """<string name="a">A</string><string name="b">B</string>""")
        val spanish = parse("es", """<string name="a">A</string>""")

        val report = missingTranslationsReport(english, listOf(spanish))

        assertTrue("| es | 1 | b |" in report, report)
    }

    /** Reads every [language] inside the part of a file that [block] matches. */
    private fun languagesIn(block: Regex, language: Regex): (String) -> Set<String> = { text ->
        block.find(text)?.let { found -> language.findAll(found.groupValues[1]).map { it.groupValues[1] }.toSet() }.orEmpty()
    }

    private fun parse(language: String, body: String) =
        StringResources.parse("<resources>$body</resources>", language, "values-$language/strings.xml")

    private fun stringFiles(): List<StringResourceFile> {
        val files = StringResources.findAll(projectRoot, File(projectRoot, "app"))
        if (files.isEmpty()) fail("Found no composeResources strings.xml under app/; update LocalizationTest if they moved")
        return files
    }

    /**
     * Each composeResources folder's English strings with its translations.
     * There is one per module that shows text (ADR 3).
     */
    private fun resourceGroups(): List<Pair<StringResourceFile, List<StringResourceFile>>> =
        stringFiles().groupBy { it.path.substringBeforeLast("/values") }.map { (folder, files) ->
            val english = files.singleOrNull { it.language.isEmpty() }
                ?: fail("$folder has translations but no English values/strings.xml to fall back to")
            english to files.filter { it.language.isNotEmpty() }
        }

    private fun translationErrors(english: StringResourceFile, translation: StringResourceFile): List<String> =
        translation.entries.flatMap { (name, entry) ->
            val source = english.entries[name]
                ?: return@flatMap listOf("${translation.path} $name: no English string has this name")
            val expected = source.texts.flatMap(StringResources::placeholders).toSet()
            entry.texts.mapNotNull { text ->
                val actual = StringResources.placeholders(text).toSet()
                // A plural item may leave out the count ("one recipe"), so only extra placeholders are wrong there.
                val wrong = if (entry.isPlural) !expected.containsAll(actual) else actual != expected
                if (wrong) "${translation.path} $name: placeholders $actual don't match English $expected" else null
            } + listOfNotNull(
                "${translation.path} $name: English uses <plurals> here".takeIf { source.isPlural != entry.isPlural },
            )
        }

    private fun missingNames(english: StringResourceFile, translation: StringResourceFile): List<String> =
        english.entries.keys.filter { it !in translation.entries }

    private fun missingTranslationsReport(english: StringResourceFile, translations: List<StringResourceFile>): String =
        buildString {
            appendLine("## Translations: ${english.path.substringBeforeLast("/values")}")
            appendLine()
            if (translations.isEmpty()) {
                appendLine("No translations yet: the app is English only (${english.entries.size} strings).")
                return@buildString
            }
            appendLine("Strings a language lacks are shown in English. ${english.entries.size} English strings.")
            appendLine()
            appendLine("| Language | Missing | Strings |")
            appendLine("| --- | --- | --- |")
            translations.forEach { file ->
                val missing = missingNames(english, file)
                appendLine("| ${file.language} | ${missing.size} | ${missing.joinToString(", ").ifEmpty { "none" }} |")
            }
        }

    private fun assertNone(rule: String, violations: List<String>) {
        assertTrue(violations.isEmpty(), "Localization rule broken: $rule\n" + violations.joinToString("\n") { "  - $it" })
    }

    private companion object {
        /** `stringResource(...) + ...` or `... + stringResource(...)`: word order a translator can't change. */
        val CONCATENATED_RESOURCE = Regex("""(?:pluralS|s)tringResource\([^()]*(?:\([^()]*\)[^()]*)*\)\s*\+|\+\s*(?:pluralS|s)tringResource\(""")
    }
}
