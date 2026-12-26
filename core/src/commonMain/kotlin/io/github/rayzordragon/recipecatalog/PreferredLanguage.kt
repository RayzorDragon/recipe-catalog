package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * The body of `PUT /me/preferred-language` (RC-73): the language the signed-in
 * user wants to be written to in, such as in notifications.
 *
 * @param preferredLanguage a BCP 47 tag, such as `es` or `pt-BR` ([isLanguageTag]).
 *   It may be a language the app has no translation for: it's what the user
 *   wants, and whoever writes to them picks the closest one there is.
 */
@Serializable
data class PreferredLanguage(val preferredLanguage: String)

/**
 * The BCP 47 tags the app needs: a 2–3 letter language, then optionally a
 * script (`zh-Hant`) and a region (`pt-BR`, `es-419`). Case matters, as the
 * standard writes it, so each language has one spelling.
 */
private const val LANGUAGE_TAG = "[a-z]{2,3}(-[A-Z][a-z]{3})?(-([A-Z]{2}|[0-9]{3}))?"
private val WHOLE_TAG = Regex(LANGUAGE_TAG)
private val START_OF_TAG = Regex("^$LANGUAGE_TAG(?=-|$)")

/** True when [tag] is a language tag the server stores: language, script and region only. */
fun isLanguageTag(tag: String): Boolean = WHOLE_TAG.matches(tag)

/**
 * A phone's language [tag] without what follows the region, such as Android's
 * `en-US-u-fw-mon` for weeks that start on Monday. Null when it doesn't start
 * with a language.
 */
fun languageTagOf(tag: String): String? = START_OF_TAG.find(tag)?.value
