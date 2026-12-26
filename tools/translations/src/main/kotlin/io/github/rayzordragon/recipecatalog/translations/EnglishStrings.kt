package io.github.rayzordragon.recipecatalog.translations

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Comment
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.Text

/** One English text to translate: a `<string>`, or one `<item>` of a `<plurals>`. */
data class EnglishString(
    /** The module that shows it, e.g. `recipes`. */
    val module: String,
    val name: String,
    /** The plural form (`one`, `other`), or null for a `<string>`. */
    val quantity: String?,
    val text: String,
    /** What translators need to know; null if nobody wrote it yet. */
    val note: String?,
) {
    /** Identifies the text in the translation and review files: `recipes/retry`, `recipes/unit_cup#one`. */
    val id: String get() = "$module/$name" + quantity?.let { "#$it" }.orEmpty()
}

/** A module's `composeResources` folder and its English strings. */
data class ResourceModule(val composeResources: File, val strings: List<EnglishString>)

object EnglishStrings {

    /** Every module under `app/` that has English strings, in a fixed order. */
    fun findModules(root: File): List<ResourceModule> =
        File(root, "app").walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.name == "strings.xml" && it.parentFile.name == "values" && it.parentFile.parentFile.name == "composeResources" }
            .sortedBy { it.invariantSeparatorsPath }
            .map { file ->
                val composeResources = file.parentFile.parentFile
                // app/feature/recipes/src/commonMain/composeResources -> recipes
                val module = composeResources.parentFile.parentFile.parentFile.name
                ResourceModule(composeResources, parse(file.readText(), module))
            }
            .toList()

    /**
     * Reads a strings.xml. The comment on the line right above an entry is its
     * note for translators; a comment followed by a blank line heads a section
     * and is for developers only.
     */
    fun parse(xml: String, module: String): List<EnglishString> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream()).documentElement
        return root.children().filterIsInstance<Element>().flatMap { element ->
            val name = element.getAttribute("name")
            val note = noteAbove(element)
            when (element.tagName) {
                "string" -> listOf(EnglishString(module, name, null, element.textContent, note))
                "plurals" -> element.children().filterIsInstance<Element>().map { item ->
                    EnglishString(module, name, item.getAttribute("quantity"), item.textContent, note)
                }
                else -> emptyList()
            }
        }
    }

    private fun noteAbove(element: Element): String? {
        var previous: Node? = element.previousSibling
        if (previous is Text) {
            if (previous.data.count { it == '\n' } > 1) return null
            previous = previous.previousSibling
        }
        return (previous as? Comment)?.data?.trim()?.replace(Regex("\\s+"), " ")?.ifEmpty { null }
    }

    private fun Element.children(): List<Node> = (0 until childNodes.length).map(childNodes::item)
}
