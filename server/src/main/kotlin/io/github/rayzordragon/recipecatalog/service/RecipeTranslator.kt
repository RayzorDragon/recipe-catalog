package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.RecipeText

/** What a [RecipeTranslator] came back with. */
sealed interface TranslatorAnswer {
    /** What asking cost, in millionths of a US dollar (RC-81), also without a usable answer. */
    val costMicros: Long

    data class Translated(val text: RecipeText, override val costMicros: Long = 0) : TranslatorAnswer

    /** It answered with something that isn't a recipe's text. Asking again can go better. */
    data class Unusable(override val costMicros: Long = 0) : TranslatorAnswer

    /** It couldn't be reached or won't do it. Asking again right away is no use. */
    data class Unavailable(override val costMicros: Long = 0) : TranslatorAnswer
}

/** Turns a recipe's text into another language by machine. */
fun interface RecipeTranslator {
    /**
     * Translates [text] from the language [from] into [to], both BCP 47 tags.
     * Reports failures instead of throwing. Nothing guarantees that an answer
     * has all of the recipe's parts: [RecipeTranslationService] checks it.
     */
    suspend fun translate(text: RecipeText, from: String, to: String): TranslatorAnswer
}
