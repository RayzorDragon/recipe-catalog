package io.github.rayzordragon.recipecatalog

/**
 * The languages a recipe can be written in, as BCP 47 tags (RC-108). These
 * codes are only what's stored and sent; people always see and pick a name,
 * which each app gets from its platform's locale data. Add a language here
 * to offer it everywhere at once.
 */
val RECIPE_LANGUAGES: List<String> = listOf(
    "en",
    "es",
    "fil",
    "fr",
    "pt-BR",
)
