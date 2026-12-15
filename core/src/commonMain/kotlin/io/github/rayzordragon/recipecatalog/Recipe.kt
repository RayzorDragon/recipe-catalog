package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A recipe as exchanged between the server and the apps.
 *
 * The MVP's content is a single free-form [body]. Structured fields replace
 * it one story at a time (epic RC-12); RC-23 moves existing recipes over and
 * retires the body.
 */
@Serializable
data class Recipe(
    val id: String,
    val title: String,
    val body: String,
    /** In the order they're listed in the recipe. Empty for recipes not yet structured. */
    val ingredients: List<Ingredient> = emptyList(),
    /**
     * The instructions, one string per step, in order. [validate] requires at
     * least one; recipes not yet structured (RC-23) have none.
     */
    val steps: List<String> = emptyList(),
    /** Tips and variations, in the author's words. Null when there are none. */
    val notes: String? = null,
    /**
     * The language the recipe is written in, as a BCP 47 tag such as `en` or
     * `pt-BR` ([validate] checks the form). Translations (RC-17) treat this as
     * the original language, so it never changes when a translation is added.
     */
    val language: String = DEFAULT_LANGUAGE,
    /** Where the recipe came from, for credit. Null when it's the cook's own. */
    val source: RecipeSource? = null,
    /**
     * How many people it serves, a whole number above 0. [validate] requires
     * it; recipes not yet structured (RC-23) have none. Scaling (RC-26) starts
     * from this number.
     */
    val servings: Int? = null,
    /** What the recipe makes, such as "1 loaf" or "24 cookies". Sent as `yield`. */
    @SerialName("yield")
    val yieldLabel: String? = null,
) {
    companion object {
        /** The language of recipes written before [language] existed. */
        const val DEFAULT_LANGUAGE = "en"
    }
}

/** Credit for a recipe taken from elsewhere: a book, site or person. Any part may be missing. */
@Serializable
data class RecipeSource(
    /** The book, site or publication, e.g. "Salt, Fat, Acid, Heat". */
    val name: String? = null,
    val author: String? = null,
    /** A web page for the recipe; [validate] allows only http and https. */
    val url: String? = null,
)
