package io.github.rayzordragon.recipecatalog.recipes

import kotlinx.serialization.Serializable

/**
 * One step row of the recipe form, as typed (RC-48).
 *
 * @param key stays with the row when rows move, so errors and focus follow it.
 */
@Serializable
data class StepDraft(val key: Long, val text: String = "")

/** "Step 3", "Step 3:" or "step 3 -" at the start of a line. */
private val STEP_WORD = Regex("""^step\s*\d{1,3}\s*[.):\-–]?\s*""", RegexOption.IGNORE_CASE)

/** "1.", "2)" or "3:" at the start of a line, then a space. */
private val NUMBER = Regex("""^\d{1,3}\s*[.):]\s+""")

/** A bullet ("•", "*", "-", "–") at the start of a line, then a space. */
private val BULLET = Regex("""^[•*\-–]\s+""")

/**
 * The steps [text] splits into, one per line (RC-48 AC2): blank lines are
 * dropped, and so is numbering at the start of a line ("1.", "2)", "Step 3:")
 * or a bullet, since the form numbers steps itself. A line that was only
 * numbering, such as a "Step 1" heading above its text, is dropped too.
 */
fun splitIntoSteps(text: String): List<String> =
    text.lines()
        .map { line ->
            val trimmed = line.trim()
            listOf(BULLET, STEP_WORD, NUMBER)
                .fold(trimmed) { rest, prefix -> prefix.find(rest)?.let { rest.substring(it.range.last + 1) } ?: rest }
                .trim()
        }
        .filter { it.isNotEmpty() }

/**
 * Whether changing a step from [old] to [new] pasted lines worth offering to
 * split (RC-48 AC2): one change put in more than a typed line break, with a
 * line break among it, and the step now splits into two or more steps. Typing
 * Return adds one character at a time, so it never counts.
 */
fun isMultiLinePaste(old: String, new: String): Boolean {
    val prefix = old.commonPrefixWith(new).length
    val suffix = old.substring(prefix).commonSuffixWith(new.substring(prefix)).length
    val inserted = new.substring(prefix, new.length - suffix)
    return inserted.length > 1 && '\n' in inserted && splitIntoSteps(new).size >= 2
}
