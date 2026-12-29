package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerializationException
import io.ktor.serialization.ContentConvertException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Why a data request failed, as far as the UI needs to know. ViewModels turn
 * it into UI state; screens pick the localized message.
 */
sealed interface DataError {
    /** The server couldn't be reached, or didn't answer in time. */
    data object Network : DataError

    /** The server has no such item (404). */
    data object NotFound : DataError

    /** The request needs a sign-in, or this user may not do it (401, 403). */
    data object Unauthorized : DataError

    /** Too many requests in a short time (429); waiting a minute helps. */
    data object TooManyRequests : DataError

    /** This user has asked for as many new translations as one may in a day (RC-81). */
    data object DailyTranslationLimit : DataError

    /** Nobody gets new translations until next month: this month's spending reached its limit (RC-81). */
    data object TranslationsPaused : DataError

    /**
     * The server rejected what was sent (400), naming each invalid field
     * ([FieldError.field], such as `title` or `ingredients[0].name`).
     */
    data class Invalid(val errors: List<FieldError>) : DataError

    /**
     * The recipe was saved somewhere else after this edit started (409,
     * RC-46). [current] is the recipe as it's stored now, to load instead or
     * to save over.
     */
    data class Conflict(val current: Recipe) : DataError

    /**
     * The server turned the request down for a reason this version of the app
     * doesn't know (RC-68). [message] is the server's own text, in English.
     */
    data class Rejected(val message: String) : DataError

    /** The server failed or answered with something the app can't read. */
    data object Server : DataError
}

/** Thrown by repositories: a failure already sorted into a [DataError]. */
class DataException(val error: DataError, cause: Throwable? = null) : Exception(error.toString(), cause)

/**
 * Runs [block] and turns any failure into a [DataException], so callers only
 * handle [DataError]s. Rethrows [CancellationException] untouched, so a
 * cancelled screen stops loading instead of showing an error.
 */
internal suspend fun <T> runCatchingData(block: suspend () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: DataException) {
        throw e
    } catch (e: Exception) {
        throw DataException(e.toDataError(), e)
    }

private suspend fun Exception.toDataError(): DataError = when (this) {
    is ResponseException -> toDataError(apiError())
    is SerializationException, is ContentConvertException -> DataError.Server
    // Engine errors differ by platform (OkHttp's IOException, Darwin's
    // NSError wrapper, timeouts); all mean the server wasn't reached.
    else -> DataError.Network
}

/**
 * Sorts an error answer by what its [body] holds, then by its status. A code
 * this app doesn't know wins over the status: the server's text says more
 * than a guess.
 */
private fun ResponseException.toDataError(body: ApiError?): DataError {
    val current = body?.current
    val code = body?.code
    return when {
        body != null && body.errors.isNotEmpty() -> DataError.Invalid(body.errors)
        current != null -> DataError.Conflict(current)
        code == ApiErrorCode.DAILY_TRANSLATION_LIMIT.name -> DataError.DailyTranslationLimit
        code == ApiErrorCode.TRANSLATIONS_PAUSED.name -> DataError.TranslationsPaused
        code != null && ApiErrorCode.fromName(code) == null && body.message.isNotBlank() -> DataError.Rejected(body.message)
        else -> when (response.status) {
            HttpStatusCode.TooManyRequests -> DataError.TooManyRequests
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> DataError.Unauthorized
            HttpStatusCode.NotFound -> DataError.NotFound
            else -> DataError.Server
        }
    }
}

/** The answer's [ApiError], or null when it has none, such as a proxy's error page. */
private suspend fun ResponseException.apiError(): ApiError? =
    try {
        response.body<ApiError>()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
