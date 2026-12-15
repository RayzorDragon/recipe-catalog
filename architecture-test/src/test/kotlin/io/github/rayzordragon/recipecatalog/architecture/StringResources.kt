package io.github.rayzordragon.recipecatalog.architecture

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * One `strings.xml` from Compose resources: `values/` is English (the
 * fallback for every language), `values-es/` is Spanish, and so on.
 */
internal data class StringResourceFile(
    /** The folder's qualifier, e.g. `es` or `pt-rBR`; empty for English. */
    val language: String,
    val path: String,
    /** Each `<string>` and `<plurals>` name with its texts (one, or one per plural quantity). */
    val entries: Map<String, ResourceEntry>,
)

internal data class ResourceEntry(val texts: List<String>, val isPlural: Boolean, val quantities: Set<String> = emptySet())

internal object StringResources {

    /** `%1$s`, `%2$d`, `%.1f`, `%s`; `%%` is a literal percent sign, not a placeholder. */
    private val PLACEHOLDER = Regex("""%(?:(\d+)\$)?[-#+ 0,(]*\d*(?:\.\d+)?([a-zA-Z%])""")

    /**
     * Every strings.xml in a composeResources `values` folder under [dir],
     * skipping build output; paths are relative to [root].
     */
    fun findAll(root: File, dir: File = root): List<StringResourceFile> =
        dir.walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.name == "strings.xml" && it.parentFile.name.startsWith("values") && it.parentFile.parentFile.name == "composeResources" }
            .map { parse(it.readText(), it.parentFile.name.removePrefix("values").removePrefix("-"), it.relativeTo(root).invariantSeparatorsPath) }
            .sortedBy { it.path }
            .toList()

    fun parse(xml: String, language: String, path: String): StringResourceFile {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
        val root = document.documentElement
        val entries = linkedMapOf<String, ResourceEntry>()
        for (element in root.childElements()) {
            val name = element.getAttribute("name")
            when (element.tagName) {
                "string" -> entries[name] = ResourceEntry(listOf(element.textContent), isPlural = false)
                "plurals" -> {
                    val items = element.childElements().filter { it.tagName == "item" }
                    entries[name] = ResourceEntry(
                        texts = items.map { it.textContent },
                        isPlural = true,
                        quantities = items.map { it.getAttribute("quantity") }.toSet(),
                    )
                }
            }
        }
        return StringResourceFile(language, path, entries)
    }

    /** The placeholders in [text], e.g. `["%1$s", "%2$d"]`; `%%` is left out. */
    fun placeholders(text: String): List<String> =
        PLACEHOLDER.findAll(text).filter { it.groupValues[2] != "%" }.map { it.value }.toList()

    /** True if every placeholder in [text] says which argument it takes (`%1$s`, not `%s`). */
    fun hasOnlyPositionalPlaceholders(text: String): Boolean =
        PLACEHOLDER.findAll(text).filter { it.groupValues[2] != "%" }.all { it.groupValues[1].isNotEmpty() }

    /** True if [text] is a count followed or preceded by words, like "%1$d recipes": that needs `<plurals>`. */
    fun isCountInWords(text: String): Boolean =
        PLACEHOLDER.findAll(text).any { it.groupValues[2] == "d" } &&
            PLACEHOLDER.replace(text, "").any { it.isLetter() }

    private fun Element.childElements(): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()
}

/**
 * Finds string literals with words in them in Kotlin source: the text a
 * composable shows must come from Compose resources so it can be translated.
 * Template parts (`$name`, `${expr}`) are not words, so `"$whole $fraction"`
 * passes. Comments are skipped, and so is a line ending in
 * `// not translated: <reason>` (for test tags and other text no user sees).
 */
internal object HardCodedText {

    private const val EXEMPTION = "// not translated:"
    private val TEMPLATE = Regex("""\$\{[^}]*}|\$[A-Za-z_][A-Za-z0-9_]*""")

    /** Each literal with words, as `line: "literal"` (1-based line within [source]). */
    fun find(source: String): List<String> {
        val found = mutableListOf<String>()
        val lines = source.lines()
        var i = 0
        var line = 1
        fun at(offset: Int) = source.getOrNull(i + offset)
        while (i < source.length) {
            val c = source[i]
            when {
                c == '\n' -> { line++; i++ }
                c == '/' && at(1) == '/' -> while (i < source.length && source[i] != '\n') i++
                c == '/' && at(1) == '*' -> {
                    val end = source.indexOf("*/", i + 2).let { if (it < 0) source.length else it + 2 }
                    line += source.substring(i, end).count { it == '\n' }
                    i = end
                }
                c == '\'' -> {
                    // A char literal, e.g. '"' or '\n': skip it so its quote isn't read as a string.
                    val end = source.indexOf('\'', i + if (at(1) == '\\') 3 else 2)
                    i = if (end < 0) source.length else end + 1
                }
                c == '"' -> {
                    val startLine = line
                    val raw = at(1) == '"' && at(2) == '"'
                    val content = StringBuilder()
                    i += if (raw) 3 else 1
                    while (i < source.length) {
                        val d = source[i]
                        if (raw && source.startsWith("\"\"\"", i)) { i += 3; break }
                        if (!raw && d == '\\') { content.append(d).append(at(1) ?: ' '); i += 2; continue }
                        if (!raw && d == '"') { i++; break }
                        if (d == '$' && at(1) == '{') {
                            // Copy a template expression whole, so quotes inside it don't end the string.
                            content.append(d); i++
                            var depth = 0
                            do {
                                if (source[i] == '{') depth++ else if (source[i] == '}') depth--
                                content.append(source[i]); i++
                            } while (i < source.length && depth > 0)
                            continue
                        }
                        if (d == '\n') line++
                        content.append(d); i++
                    }
                    val words = TEMPLATE.replace(content, "").replace(Regex("""\\."""), "")
                    val exempt = lines.getOrNull(startLine - 1)?.contains(EXEMPTION) == true
                    if (words.any { it.isLetter() } && !exempt) found += "$startLine: \"$content\""
                }
                else -> i++
            }
        }
        return found
    }
}
