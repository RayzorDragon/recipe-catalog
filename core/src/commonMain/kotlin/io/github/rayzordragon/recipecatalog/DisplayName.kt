package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/** The longest display name, in characters as people count them: an emoji or accented letter outside the basic set is one. */
const val MAX_DISPLAY_NAME_LENGTH = 50

/**
 * The body of `/me/display-name` (RC-129): the name others see on the
 * signed-in user's recipes. It's one they typed, never their Apple or Google
 * name, and two people may have the same.
 *
 * @param displayName the name, or null in an answer when they haven't set one.
 */
@Serializable
data class DisplayName(val displayName: String? = null)

/** [name] as it's stored: no spaces around it, and one between words. */
fun normalizeDisplayName(name: String): String =
    name.map { if (it.isWhitespace()) ' ' else it }.joinToString("").trim().replace(SPACES, " ")

/**
 * What's wrong with [name] as a display name, or null when it can be stored
 * (after [normalizeDisplayName]). Line breaks and characters that don't show
 * or that change the text's direction are rejected, since they can make a name
 * look like something else. Every script and emoji is fine.
 */
fun displayNameError(name: String): FieldErrorCode? {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> FieldErrorCode.DISPLAY_NAME_REQUIRED
        trimmed.indices.any { trimmed.hasHiddenCharacterAt(it) } -> FieldErrorCode.INVALID_DISPLAY_NAME
        trimmed.none { it.canStandAlone() } -> FieldErrorCode.DISPLAY_NAME_REQUIRED
        normalizeDisplayName(trimmed).characterCount() > MAX_DISPLAY_NAME_LENGTH -> FieldErrorCode.DISPLAY_NAME_TOO_LONG
        else -> null
    }
}

/** The English text sent with a display name's [code]. */
fun displayNameMessage(code: FieldErrorCode): String = when (code) {
    FieldErrorCode.DISPLAY_NAME_REQUIRED -> "Enter a name."
    FieldErrorCode.DISPLAY_NAME_TOO_LONG -> "The name can have up to $MAX_DISPLAY_NAME_LENGTH characters."
    else -> "The name can't have line breaks or hidden characters."
}

private val SPACES = Regex(" +")

/** Zero-width non-joiner and joiner: Persian and Indian scripts spell with them, and emoji are built with them. */
private const val JOINERS = "\u200C\u200D"

/** Letters and marks that Unicode doesn't call invisible, though nothing shows. */
private const val BLANK_LETTERS = "\u034F\u115F\u1160\u17B4\u17B5\u2800\u3164\uFFA0"

/** First halves of the characters from U+E0000 on: invisible tags, then private use. */
private val HIDDEN_PLANES = '\uDB40'..'\uDBFF'

private fun String.hasHiddenCharacterAt(index: Int): Boolean {
    val char = this[index]
    return when {
        // A joiner belongs between two characters that show.
        char in JOINERS -> !(getOrNull(index - 1).showsText() && getOrNull(index + 1).showsText())
        char in BLANK_LETTERS || char in HIDDEN_PLANES -> true
        char.isHighSurrogate() -> getOrNull(index + 1)?.isLowSurrogate() != true
        char.isLowSurrogate() -> getOrNull(index - 1)?.isHighSurrogate() != true
        else -> char.category in HIDDEN_CATEGORIES
    }
}

private val HIDDEN_CATEGORIES = setOf(
    CharCategory.CONTROL,
    CharCategory.FORMAT,
    CharCategory.LINE_SEPARATOR,
    CharCategory.PARAGRAPH_SEPARATOR,
    CharCategory.PRIVATE_USE,
)

private fun Char?.showsText() = this != null && !isWhitespace() && this !in JOINERS

/** False for spaces, joiners and accents, which show nothing without a letter. */
private fun Char.canStandAlone() = showsText() && category !in MARKS

private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.ENCLOSING_MARK, CharCategory.COMBINING_SPACING_MARK)

private fun String.characterCount() = count { !it.isLowSurrogate() }
