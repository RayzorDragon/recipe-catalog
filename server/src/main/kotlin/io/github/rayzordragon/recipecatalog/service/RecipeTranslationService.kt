package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.RECIPE_LANGUAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.IngredientText
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.RecipeText
import io.github.rayzordragon.recipecatalog.data.RecipeTranslation
import io.github.rayzordragon.recipecatalog.data.UsageDecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

/** The longest recipe that's translated, in characters: many times a long one, but it keeps the cost of one bounded. */
const val MAX_TRANSLATED_CHARACTERS = 20_000

/** How asking for a translation went. */
sealed interface TranslateResult {
    /** The recipe has [translation], made just now or before. */
    data class Done(val translation: RecipeTranslation) : TranslateResult

    data object MissingRecipe : TranslateResult

    /** The language isn't one of [RECIPE_LANGUAGES], or it's the recipe's own. */
    data object WrongLanguage : TranslateResult

    /** The recipe's text is over [MAX_TRANSLATED_CHARACTERS]. */
    data object TooLong : TranslateResult

    /** This user asked for [DAILY_TRANSLATIONS] new ones in the last 24 hours. */
    data object DailyLimitReached : TranslateResult

    /** This month's spending reached the limit: no new ones for anyone until the next month (RC-81). */
    data object Paused : TranslateResult

    /** There's no translator, or it couldn't be reached or gave no usable answer. Nothing was saved. */
    data object Failed : TranslateResult
}

/**
 * Translates recipes by machine and saves the result (RC-77).
 *
 * @param translator null when the server has none; it then only gives out the translations it has.
 * @param budget what limits the cost (RC-81); a [translator] needs one.
 * @param scope where translating runs. It outlives the request, so one that's
 *   been paid for is saved even if the reader has given up waiting.
 */
class RecipeTranslationService(
    private val recipes: RecipeRepository,
    private val translator: RecipeTranslator?,
    private val budget: AiBudget?,
    private val scope: CoroutineScope,
) {
    init {
        require(translator == null || budget != null) { "Translating costs money, so it needs a budget" }
    }

    private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Translation")

    /** One translation being made: people asking for the same one wait for it together (RC-76). */
    private data class Job(val id: String, val language: String, val recipeVersion: Int)

    /** In memory, so two instances of the server could each make one; the first one saved is then kept. */
    private val running = ConcurrentHashMap<Job, Deferred<TranslateResult>>()

    /** Whether [translate] can make a translation of [recipe]. */
    fun canTranslate(recipe: Recipe): Boolean =
        translator != null && recipe.text().length() <= MAX_TRANSLATED_CHARACTERS

    /** The stored translation that fits recipe [id] as it is now ([current]), or null. */
    suspend fun stored(id: String, language: String): RecipeTranslation? =
        recipes.byId(id)?.let { current(it, language) }

    /**
     * The stored translation of [recipe], its latest version, if the text it
     * was made from is still the recipe's (RC-78): an edit of only amounts,
     * units, times or servings keeps it. Its [RecipeTranslation.recipeVersion]
     * is then [recipe]'s, since the app shows only one that matches. What's
     * stored keeps the version it was made from, so edits never add up unseen.
     */
    private suspend fun current(recipe: Recipe, language: String): RecipeTranslation? {
        val translation = recipes.translations(recipe.id)[language] ?: return null
        if (translation.recipeVersion == recipe.version) return translation
        // Null for a version from before the server kept them (RC-120): what it said isn't known.
        val madeFrom = recipes.byId(recipe.id, translation.recipeVersion) ?: return null
        val isSame = madeFrom.language == recipe.language && madeFrom.text() == recipe.text()
        return if (isSame) translation.copy(recipeVersion = recipe.version) else null
    }

    /**
     * Recipe [id] in [language], a BCP 47 tag. A stored translation that
     * still fits the recipe is returned as it is, so nothing is paid for twice and
     * one a person has reviewed isn't replaced.
     *
     * @param userId who asks, for the daily limit and the credit. They count for the one who
     *   started it, not for others who join in.
     */
    suspend fun translate(id: String, language: String, userId: String?): TranslateResult {
        val recipe = recipes.byId(id) ?: return TranslateResult.MissingRecipe
        if (language !in RECIPE_LANGUAGES || language == recipe.language) return TranslateResult.WrongLanguage
        val job = Job(id, language, recipe.version)
        while (true) {
            var isMine = false
            // Lazy: it starts only once it's in the map, so it can't finish and leave the map before that.
            val running = running.computeIfAbsent(job) {
                isMine = true
                scope.async(start = CoroutineStart.LAZY) {
                    try {
                        storedOrNew(recipe, language, userId)
                    } finally {
                        running.remove(job)
                    }
                }
            }
            val result = running.await()
            // Someone else's daily limit isn't this user's: they start their own.
            if (result != TranslateResult.DailyLimitReached || isMine) return result
        }
    }

    private suspend fun storedOrNew(recipe: Recipe, language: String, userId: String?): TranslateResult {
        // Looked up inside the job: one that just finished has saved its translation by now.
        current(recipe, language)?.let { return TranslateResult.Done(it) }
        if (translator == null || budget == null) return TranslateResult.Failed

        val original = recipe.text()
        if (original.length() > MAX_TRANSLATED_CHARACTERS) return TranslateResult.TooLong
        val use = when (val decision = budget.startTranslation(userId)) {
            is UsageDecision.Allowed -> decision.id
            UsageDecision.DailyLimitReached -> return TranslateResult.DailyLimitReached
            UsageDecision.MonthlyLimitReached -> return TranslateResult.Paused
        }
        val answers = answers(translator, original, recipe.language, language)
        budget.finish(use, answers.sumOf { it.costMicros })
        val text = answers.last().usableText(original) ?: return TranslateResult.Failed
        // The same request tried again can have run beside this one: on another instance of the server, or
        // after an edit of only amounts. The one saved first is kept, and only that one costs a credit (RC-97).
        current(recipe, language)?.let { return TranslateResult.Done(it) }
        val translation = RecipeTranslation(text, machineTranslated = true, reviewed = false, recipeVersion = recipe.version)
        recipes.saveTranslation(recipe.id, language, translation)
        // Only now that it's saved: one that fails is free (RC-95). A developer's command has no credits to use.
        if (userId != null) budget.chargeCredit(use)
        return TranslateResult.Done(translation)
    }

    /** Asks until there's a usable answer or no use in asking again; every one may have cost something. */
    private suspend fun answers(translator: RecipeTranslator, original: RecipeText, from: String, to: String): List<TranslatorAnswer> =
        buildList {
            repeat(ATTEMPTS) {
                val answer = translator.translate(original, from, to)
                add(answer)
                if (answer is TranslatorAnswer.Unavailable || answer.usableText(original) != null) return@buildList
                if (answer is TranslatorAnswer.Translated) log.warn("A translation into {} didn't have the same parts as the recipe", to)
            }
        }

    /** The text it came back with, if it can stand in for [original]. */
    private fun TranslatorAnswer.usableText(original: RecipeText): RecipeText? =
        (this as? TranslatorAnswer.Translated)?.text?.withoutBlanks()?.takeIf { it.hasSamePartsAs(original) }

    private companion object {
        const val ATTEMPTS = 2
    }
}

/** The recipe's own text: only what's translated, so no amounts, units, times or servings. */
internal fun Recipe.text() = RecipeText(
    title = title,
    ingredients = ingredients.map { IngredientText(it.name, it.note) },
    steps = steps,
    equipment = equipment,
    notes = notes,
).withoutBlanks()

private fun RecipeText.length(): Int =
    title.length + ingredients.sumOf { it.name.length + (it.note?.length ?: 0) } +
        steps.sumOf(String::length) + equipment.sumOf(String::length) + (notes?.length ?: 0)

/** The same text with a blank note as no note. */
private fun RecipeText.withoutBlanks() = copy(
    ingredients = ingredients.map { it.copy(note = it.note?.ifBlank { null }) },
    notes = notes?.ifBlank { null },
)

/**
 * Whether this translation can stand in for [original]: as many ingredients,
 * steps and pieces of equipment, none of them empty, and notes where the
 * original has them and nowhere else. Its lists are matched to the recipe's
 * by position, so one entry too few would put the wrong amount on every
 * ingredient after it.
 */
private fun RecipeText.hasSamePartsAs(original: RecipeText): Boolean =
    title.isNotBlank() &&
        ingredients.all { it.name.isNotBlank() } &&
        ingredients.map { it.note != null } == original.ingredients.map { it.note != null } &&
        steps.size == original.steps.size && steps.all(String::isNotBlank) &&
        equipment.size == original.equipment.size && equipment.all(String::isNotBlank) &&
        (notes != null) == (original.notes != null)
