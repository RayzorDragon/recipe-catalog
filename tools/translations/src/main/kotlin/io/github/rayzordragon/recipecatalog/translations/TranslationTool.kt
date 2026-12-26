package io.github.rayzordragon.recipecatalog.translations

import java.io.File

/** The commands of [main], on the repository at [root]. Each returns false if something needs attention. */
class TranslationTool(
    private val root: File,
    private val translator: Translator,
    private val print: (String) -> Unit = ::println,
) {
    private val modules = EnglishStrings.findModules(root)
    private val english = modules.flatMap { it.strings }

    fun draft(languages: List<Language>): Boolean {
        val withoutNote = english.filter { it.note == null }
        require(withoutNote.isEmpty()) {
            "Write a note for translators in the line above each of these strings first:\n" +
                withoutNote.joinToString("\n") { "  ${it.id}" }
        }
        val failed = languages.flatMap { language ->
            print("${language.displayName}: drafting…")
            val result = Drafting(translator).draft(english, Translations.load(root, language), language) { it.save(root, language) }
            print("${language.displayName}: ${result.drafted} drafted, ${result.failed.size} failed")
            result.failed.forEach { (id, reason) -> print("  $id: $reason") }
            result.failed.keys
        }
        writeResources()
        return failed.isEmpty()
    }

    fun export(languages: List<Language>): Boolean {
        for (language in languages) {
            val sheet = ReviewSheet.export(english, Translations.load(root, language))
            val file = File(root, "translations/review/${language.tag}.csv")
            file.parentFile.mkdirs()
            file.writeText(sheet)
            print("${language.displayName}: ${Csv.read(sheet).size - 1} strings to review in ${file.relativeTo(root)}")
        }
        return true
    }

    fun import(language: Language, file: File): Boolean {
        require(file.isFile) { "There's no file $file" }
        val result = ReviewSheet.import(file.readText(), english, Translations.load(root, language), language)
        result.translations.save(root, language)
        print("${language.displayName}: ${result.approved} approved, ${result.corrected} corrected, ${result.skipped.size} skipped")
        result.skipped.forEach { (id, reason) -> print("  $id: $reason") }
        writeResources()
        return result.skipped.isEmpty()
    }

    /** Writes strings.xml for the languages the app offers; the others wait in translations/. */
    fun writeResources(): Boolean {
        val offered = AppResources.appLanguages(root)
        for (language in Language.entries.filter { it.tag in offered }) {
            AppResources.files(modules, Translations.load(root, language), language).forEach { (file, content) ->
                file.parentFile.mkdirs()
                file.writeText(content)
            }
        }
        return true
    }

    fun report(folder: File?): Boolean {
        val offered = AppResources.appLanguages(root)
        val progress = Language.entries.map {
            ReviewProgress.of(english, Translations.load(root, it), it, inApp = it.tag in offered)
        }
        if (folder == null) {
            print(ReviewReport.markdown(progress))
        } else {
            folder.mkdirs()
            File(folder, "review.md").writeText(ReviewReport.markdown(progress))
            File(folder, "review-annotations.txt").writeText(ReviewReport.annotations(progress))
        }
        return true
    }
}
