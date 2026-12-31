package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.platform.ShareService

/** Remembers the recipes shared, as id and title. */
class FakeShareService : ShareService {
    val shared = mutableListOf<Pair<String, String>>()

    override fun shareRecipe(recipeId: String, title: String) {
        shared += recipeId to title
    }
}
