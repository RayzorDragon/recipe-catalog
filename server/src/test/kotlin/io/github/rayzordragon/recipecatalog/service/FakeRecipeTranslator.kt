package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.data.RecipeText

/** Gives [answers] in turn and keeps what it was asked. Without answers left it fails the test. */
class FakeRecipeTranslator(vararg answers: TranslatorAnswer) : RecipeTranslator {
    data class Request(val text: RecipeText, val from: String, val to: String)

    private val answers = ArrayDeque(answers.toList())
    val requests = mutableListOf<Request>()

    override suspend fun translate(text: RecipeText, from: String, to: String): TranslatorAnswer {
        requests += Request(text, from, to)
        return answers.removeFirst()
    }
}
