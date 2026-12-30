package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.isWebUrl
import io.github.rayzordragon.recipecatalog.normalizeTag
import kotlinx.serialization.Serializable

/** The recipe's three times (RC-49). */
enum class TimeKind { Prep, Cook, Total }

/** Why the optional details can't be saved yet (RC-49). */
enum class DetailsProblem {
    /** The source URL isn't an http or https address. */
    SourceUrl,

    /** A time's hours or minutes aren't whole numbers of 0 or more. */
    PrepTime,
    CookTime,
    TotalTime,

    /** The total time is less than prep and cook together. */
    TotalTooShort,
}

/**
 * A time as typed in the form: hours and minutes, either one empty (RC-49).
 * Stored as whole minutes.
 */
@Serializable
data class DurationDraft(val hours: String = "", val minutes: String = "") {
    val isBlank: Boolean get() = hours.isBlank() && minutes.isBlank()

    /** The time in minutes, or null when it's blank or not whole numbers. */
    val totalMinutes: Int?
        get() {
            if (isBlank) return null
            val h = wholeNumber(hours, MAX_HOURS) ?: return null
            val m = wholeNumber(minutes, MAX_MINUTES) ?: return null
            return h * 60 + m
        }

    /** True when it's blank or a time. */
    val isValid: Boolean get() = isBlank || totalMinutes != null

    companion object {
        private const val MAX_HOURS = 999
        private const val MAX_MINUTES = 99_999

        /** [minutes] as hours and minutes: 90 is 1 h 30, 60 is 1 h, 45 is 45 min, 0 is 0 min. */
        fun from(minutes: Int?): DurationDraft {
            if (minutes == null) return DurationDraft()
            val h = minutes / 60
            val m = minutes % 60
            return DurationDraft(
                hours = if (h > 0) h.toString() else "",
                minutes = if (m > 0 || h == 0) m.toString() else "",
            )
        }

        /** An empty part counts as 0. */
        private fun wholeNumber(text: String, max: Int): Int? {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return 0
            if (!trimmed.all { it in '0'..'9' }) return null
            return trimmed.toIntOrNull()?.takeIf { it <= max }
        }
    }
}

/** One equipment row of the recipe form; [key] stays with the row (RC-49). */
@Serializable
data class EquipmentDraft(val key: Long, val text: String = "")

/**
 * The recipe's optional details as typed in the form (RC-49): notes, source,
 * yield, equipment, times and tags. Blank fields are saved as missing.
 *
 * @param otherYieldForm the yield's plural or singular once the cook changed
 * it; until then it's suggested ([otherYieldFormText], RC-118).
 * @param tags the tags added so far, normalized ([normalizeTag]).
 * @param tagInput a tag being typed; it's added when saving too.
 */
@Serializable
data class RecipeDetailsDraft(
    val notes: String = "",
    val sourceName: String = "",
    val sourceAuthor: String = "",
    val sourceUrl: String = "",
    val yieldLabel: String = "",
    val otherYieldForm: OtherYieldForm? = null,
    val equipment: List<EquipmentDraft> = listOf(EquipmentDraft(0)),
    val prep: DurationDraft = DurationDraft(),
    val cook: DurationDraft = DurationDraft(),
    val total: DurationDraft = DurationDraft(),
    val tags: List<String> = emptyList(),
    val tagInput: String = "",
) {
    fun time(kind: TimeKind): DurationDraft = when (kind) {
        TimeKind.Prep -> prep
        TimeKind.Cook -> cook
        TimeKind.Total -> total
    }

    fun withTime(kind: TimeKind, time: DurationDraft): RecipeDetailsDraft = when (kind) {
        TimeKind.Prep -> copy(prep = time)
        TimeKind.Cook -> copy(cook = time)
        TimeKind.Total -> copy(total = time)
    }

    /** The typed yield as an amount and an item, or null while it's only text (RC-118). */
    val splitYield: SplitYield? get() = splitYield(yieldLabel)

    /** The other form of the yield's item, as the cook left it or else suggested for a recipe in [language]. */
    fun otherYieldFormText(language: String): String {
        val split = splitYield ?: return ""
        return otherYieldForm?.takeIf { it.fits(split) }?.text ?: split.suggestedOtherForm(language)
    }

    /** These details with [text] as the other form of the yield's item. */
    fun withOtherYieldForm(text: String): RecipeDetailsDraft {
        val split = splitYield ?: return this
        return copy(otherYieldForm = OtherYieldForm(split.item, split.isPlural, text))
    }

    /** True when nothing is filled in. */
    val isEmpty: Boolean
        get() = listOf(notes, sourceName, sourceAuthor, sourceUrl, yieldLabel, tagInput).all { it.isBlank() } &&
            equipment.all { it.text.isBlank() } && prep.isBlank && cook.isBlank && total.isBlank && tags.isEmpty()

    /** What must be fixed before saving. */
    val problems: Set<DetailsProblem>
        get() = buildSet {
            val url = sourceUrl.trim()
            if (url.isNotEmpty() && !isWebUrl(url)) add(DetailsProblem.SourceUrl)
            if (!prep.isValid) add(DetailsProblem.PrepTime)
            if (!cook.isValid) add(DetailsProblem.CookTime)
            if (!total.isValid) add(DetailsProblem.TotalTime)
            val totalMinutes = total.totalMinutes
            if (totalMinutes != null && totalMinutes < (prep.totalMinutes ?: 0) + (cook.totalMinutes ?: 0)) {
                add(DetailsProblem.TotalTooShort)
            }
        }

    /** The equipment rows to send: the ones with text. */
    val sentEquipment: List<EquipmentDraft> get() = equipment.filter { it.text.isNotBlank() }

    /** [recipe], written in [language], with these details. Call only when there are no [problems]. */
    fun applyTo(recipe: Recipe, language: String): Recipe {
        val source = RecipeSource(sourceName.orNull(), sourceAuthor.orNull(), sourceUrl.orNull())
        return recipe.copy(
            notes = notes.orNull(),
            source = source.takeUnless { it.name == null && it.author == null && it.url == null },
            yieldLabel = yieldLabel.orNull(),
            yieldParts = splitYield?.withOtherForm(otherYieldFormText(language)),
            equipment = sentEquipment.map { it.text.trim() },
            prepMinutes = prep.totalMinutes,
            cookMinutes = cook.totalMinutes,
            totalMinutes = total.totalMinutes,
            tags = (tags + normalizeTag(tagInput)).filter { it.isNotEmpty() }.distinct(),
        )
    }

    companion object {
        /** The details of a stored [recipe], for editing (RC-46); equipment rows get keys from 0. */
        fun from(recipe: Recipe) = RecipeDetailsDraft(
            notes = recipe.notes.orEmpty(),
            sourceName = recipe.source?.name.orEmpty(),
            sourceAuthor = recipe.source?.author.orEmpty(),
            sourceUrl = recipe.source?.url.orEmpty(),
            yieldLabel = recipe.yieldLabel.orEmpty(),
            otherYieldForm = storedOtherForm(recipe),
            equipment = recipe.equipment.mapIndexed { index, item -> EquipmentDraft(index.toLong(), item) }
                .ifEmpty { listOf(EquipmentDraft(0)) },
            prep = DurationDraft.from(recipe.prepMinutes),
            cook = DurationDraft.from(recipe.cookMinutes),
            total = DurationDraft.from(recipe.totalMinutes),
            tags = recipe.tags,
        )

        /**
         * The other form as stored. A missing one starts empty instead of
         * suggested, so saving another change doesn't add a guess the cook
         * may not have seen.
         */
        private fun storedOtherForm(recipe: Recipe): OtherYieldForm? {
            val split = splitYield(recipe.yieldLabel.orEmpty()) ?: return null
            val stored = if (split.isPlural) recipe.yieldParts?.singular else recipe.yieldParts?.plural
            return OtherYieldForm(split.item, split.isPlural, stored.orEmpty())
        }
    }
}

private fun String.orNull(): String? = trim().ifEmpty { null }

/**
 * Up to [limit] of [knownTags] that contain what's typed in [input], those
 * starting with it first, leaving out the ones already added (RC-49 AC3).
 */
fun suggestTags(input: String, knownTags: List<String>, added: List<String>, limit: Int = 6): List<String> {
    val typed = normalizeTag(input)
    if (typed.isEmpty()) return emptyList()
    return knownTags
        .filter { typed in it && it !in added }
        .sortedWith(compareBy<String> { !it.startsWith(typed) }.thenBy { it })
        .take(limit)
}
