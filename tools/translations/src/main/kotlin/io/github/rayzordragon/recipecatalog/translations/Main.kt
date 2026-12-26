package io.github.rayzordragon.recipecatalog.translations

import java.io.File
import kotlin.system.exitProcess

private const val USAGE = """Usage: ./gradlew :tools:translations:run --args="<command>"

  draft [language]        translate new and changed strings with Claude Code
  export [language]       write the strings that need review to translations/review/<language>.csv
  import <language> <csv> take a reviewed file back in
  resources               rewrite the app's strings.xml files from translations/*.json
  report [folder]         print how much is unreviewed, or write it to a folder for CI

Languages: es (Spanish), fil (Filipino). Leave the language out for all of them."""

fun main(args: Array<String>) {
    val tool = TranslationTool(File("").absoluteFile, ClaudeCodeTranslator())
    val ok = try {
        when (args.firstOrNull()) {
            "draft" -> tool.draft(languages(args.getOrNull(1)))
            "export" -> tool.export(languages(args.getOrNull(1)))
            "import" -> {
                require(args.size >= 3) { "import needs a language and a file" }
                // A file from Google Sheets has spaces in its name ("es - Sheet1.csv").
                tool.import(languages(args[1]).single(), File(args.drop(2).joinToString(" ")))
            }
            "resources" -> tool.writeResources()
            "report" -> tool.report(args.getOrNull(1)?.let(::File))
            else -> {
                println(USAGE)
                args.isEmpty()
            }
        }
    } catch (e: IllegalArgumentException) {
        println(e.message)
        false
    } catch (e: TranslatorException) {
        println(e.message)
        false
    }
    if (!ok) exitProcess(1)
}

private fun languages(tag: String?): List<Language> =
    if (tag == null) Language.entries
    else listOf(requireNotNull(Language.fromTag(tag)) { "Unknown language $tag. Known: ${Language.entries.joinToString { it.tag }}" })
