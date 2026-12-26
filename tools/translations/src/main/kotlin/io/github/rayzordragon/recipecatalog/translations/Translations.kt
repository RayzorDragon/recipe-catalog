package io.github.rayzordragon.recipecatalog.translations

import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class ReviewStatus {
    /** Written by the machine; nobody has checked it. */
    @SerialName("needs review")
    NEEDS_REVIEW,

    /** Written or approved by a person. The tool never replaces it. */
    @SerialName("reviewed")
    REVIEWED,

    /** Reviewed, but the English changed later: the wording stays until a person looks again. */
    @SerialName("needs review: English changed")
    ENGLISH_CHANGED,
}

/** A machine draft offered beside wording that a person reviewed for an earlier English text. */
@Serializable
data class Suggestion(val english: String, val text: String)

@Serializable
data class Translation(
    /** The English text this was translated from or reviewed against. */
    val english: String,
    val text: String,
    val status: ReviewStatus,
    val suggestion: Suggestion? = null,
)

/**
 * One language's translations by [EnglishString.id], kept in
 * `translations/<tag>.json`. That file is the source; the app's
 * `values-<tag>/strings.xml` files are written from it.
 */
@Serializable
data class Translations(val strings: Map<String, Translation> = emptyMap()) {

    /**
     * Brings the statuses in step with the English of today: drops strings
     * that are gone, and flags reviewed ones whose English changed (or
     * unflags them if it changed back).
     */
    fun syncedWith(english: List<EnglishString>): Translations = Translations(
        english.mapNotNull { source ->
            val current = strings[source.id] ?: return@mapNotNull null
            val changed = current.english != source.text
            source.id to when (current.status) {
                ReviewStatus.NEEDS_REVIEW -> current
                ReviewStatus.REVIEWED -> if (changed) current.copy(status = ReviewStatus.ENGLISH_CHANGED) else current
                ReviewStatus.ENGLISH_CHANGED ->
                    if (changed) current else current.copy(status = ReviewStatus.REVIEWED, suggestion = null)
            }
        }.toMap(),
    )

    /** The strings the machine should draft: new ones, and ones whose English changed. Call on a synced copy. */
    fun toDraft(english: List<EnglishString>): List<EnglishString> = english.filter { source ->
        val current = strings[source.id]
        when (current?.status) {
            null -> true
            ReviewStatus.NEEDS_REVIEW -> current.english != source.text
            ReviewStatus.REVIEWED -> false
            ReviewStatus.ENGLISH_CHANGED -> current.suggestion?.english != source.text
        }
    }

    /** Adds a machine draft. Wording a person reviewed is kept, with the draft beside it as a suggestion. */
    fun withDraft(source: EnglishString, text: String): Translations {
        val current = strings[source.id]
        val updated = when (current?.status) {
            null, ReviewStatus.NEEDS_REVIEW -> Translation(source.text, text, ReviewStatus.NEEDS_REVIEW)
            ReviewStatus.REVIEWED -> current
            ReviewStatus.ENGLISH_CHANGED -> current.copy(suggestion = Suggestion(source.text, text))
        }
        return Translations(strings + (source.id to updated))
    }

    fun save(root: File, language: Language) {
        fileFor(root, language).apply { parentFile.mkdirs() }.writeText(JSON.encodeToString(this) + "\n")
    }

    companion object {
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        private val JSON = Json {
            prettyPrint = true
            prettyPrintIndent = "  "
        }

        fun fileFor(root: File, language: Language) = File(root, "translations/${language.tag}.json")

        fun load(root: File, language: Language): Translations =
            fileFor(root, language).takeIf(File::exists)?.let { JSON.decodeFromString(it.readText()) } ?: Translations()
    }
}
