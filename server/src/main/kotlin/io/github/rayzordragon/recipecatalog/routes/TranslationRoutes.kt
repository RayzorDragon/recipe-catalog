package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.TranslatedIngredient
import io.github.rayzordragon.recipecatalog.TranslatedRecipe
import io.github.rayzordragon.recipecatalog.data.RecipeTranslation
import io.github.rayzordragon.recipecatalog.service.RecipeTranslationService
import io.github.rayzordragon.recipecatalog.service.TranslateResult
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

private const val PATH = "/recipes/{id}/translations/{language}"

/** A translation the server already has (RC-76), for anyone. 404 when there's none that fits the recipe as it is now. */
fun Route.storedTranslationRoute(translations: RecipeTranslationService) {
    get(PATH) {
        val language = call.parameters["language"]!!
        val translation = translations.stored(call.parameters["id"]!!, language)
        if (translation == null) call.respond(HttpStatusCode.NotFound) else call.respond(translation.toApi(language))
    }
}

/**
 * Translates the recipe, or answers with the translation it already has
 * (RC-76). A new one costs money, so this goes inside [requireSignIn] and has
 * limits (RC-81). It can
 * take many seconds; the answer comes when it's done.
 */
fun Route.translateRoute(translations: RecipeTranslationService) {
    post(PATH) {
        val language = call.parameters["language"]!!
        when (val result = translations.translate(call.parameters["id"]!!, language, call.firebaseUser.uid)) {
            is TranslateResult.Done -> call.respond(result.translation.toApi(language))
            TranslateResult.MissingRecipe -> call.respond(HttpStatusCode.NotFound)
            // The app asks for neither: it knows the languages, and canTranslate is false for a long recipe.
            TranslateResult.WrongLanguage, TranslateResult.TooLong ->
                call.respond(HttpStatusCode.BadRequest, ApiError(ApiErrorCode.INVALID_REQUEST))
            TranslateResult.DailyLimitReached ->
                call.respond(HttpStatusCode.TooManyRequests, ApiError(ApiErrorCode.DAILY_TRANSLATION_LIMIT))
            TranslateResult.Paused ->
                call.respond(HttpStatusCode.ServiceUnavailable, ApiError(ApiErrorCode.TRANSLATIONS_PAUSED))
            TranslateResult.Failed -> call.respond(HttpStatusCode.ServiceUnavailable)
        }
    }
}

private fun RecipeTranslation.toApi(language: String) = TranslatedRecipe(
    language = language,
    recipeVersion = recipeVersion,
    machineTranslated = machineTranslated,
    title = text.title,
    ingredients = text.ingredients.map { TranslatedIngredient(it.name, it.note) },
    steps = text.steps,
    equipment = text.equipment,
    notes = text.notes,
)
