package io.github.rayzordragon.recipecatalog.data

/** Who owns a recipe that exists; [ownerId] is null for recipes from before sign-in. */
data class RecipeOwnership(val ownerId: String?)
