package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.RECIPE_LANGUAGES
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.IngredientText
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.RecipeText
import io.github.rayzordragon.recipecatalog.data.RecipeTranslation
import org.slf4j.LoggerFactory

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

    /** The translator couldn't be reached or gave no usable answer. Nothing was saved. */
    data object Failed : TranslateResult
}

/** Translates recipes by machine and saves the result (RC-77). */
class RecipeTranslationService(private val recipes: RecipeRepository, private val translator: RecipeTranslator) {
    private val log = LoggerFactory.getLogger("io.github.rayzordragon.recipecatalog.Translation")

    /**
     * Recipe [id] in [language], a BCP 47 tag. A translation of the recipe's
     * current version is returned as it is, so nothing is paid for twice and
     * one a person has reviewed isn't replaced.
     */
    suspend fun translate(id: String, language: String): TranslateResult {
        val recipe = recipes.byId(id) ?: return TranslateResult.MissingRecipe
        if (language !in RECIPE_LANGUAGES || language == recipe.language) return TranslateResult.WrongLanguage
        recipes.translations(id)[language]?.takeIf { it.recipeVersion == recipe.version }?.let { return TranslateResult.Done(it) }

        val original = recipe.text()
        if (original.length() > MAX_TRANSLATED_CHARACTERS) return TranslateResult.TooLong
        val text = translatedText(original, recipe.language, language) ?: return TranslateResult.Failed
        val translation = RecipeTranslation(text, machineTranslated = true, reviewed = false, recipeVersion = recipe.version)
        recipes.saveTranslation(id, language, translation)
        return TranslateResult.Done(translation)
    }

    private suspend fun translatedText(original: RecipeText, from: String, to: String): RecipeText? {
        repeat(ATTEMPTS) {
            when (val answer = translator.translate(original, from, to)) {
                is TranslatorAnswer.Translated -> {
                    val text = answer.text.withoutBlanks()
                    if (text.hasSamePartsAs(original)) return text
                    log.warn("A translation into {} didn't have the same parts as the recipe", to)
                }
                TranslatorAnswer.Unusable -> Unit
                TranslatorAnswer.Unavailable -> return null
            }
        }
        return null
    }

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
