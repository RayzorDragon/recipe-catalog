package io.github.rayzordragon.recipecatalog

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
)
