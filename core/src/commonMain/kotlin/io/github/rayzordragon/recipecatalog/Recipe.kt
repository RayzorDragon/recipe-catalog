package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * A recipe as exchanged between the server and the apps.
 *
 * For the MVP the content is a single free-form [body]; structured fields
 * (ingredients, steps, servings) and per-language content replace it later.
 */
@Serializable
data class Recipe(
    val id: String,
    val title: String,
    val body: String,
)
