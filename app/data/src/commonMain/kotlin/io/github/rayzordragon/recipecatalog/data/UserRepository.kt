package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.rayzordragon.recipecatalog.API_V1_PATH
import io.github.rayzordragon.recipecatalog.PreferredLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** What the server keeps about the signed-in user. */
interface UserRepository {
    /**
     * Stores [languageTag] (such as `es-PR`) as the language of the signed-in
     * user, [userId], on the server (RC-73). Does nothing when it's what this
     * device last stored for them, so a phone that hasn't changed doesn't undo
     * a change made on the user's other phone.
     *
     * @throws DataException if the server can't be reached or answers with an
     *   error; the next call then sends it again.
     */
    suspend fun savePreferredLanguage(userId: String, languageTag: String)
}

/**
 * [UserRepository] backed by the recipe server's HTTP API. What was last
 * stored is remembered in [dataStore], the app's settings file.
 */
class KtorUserRepository(
    private val client: HttpClient,
    baseUrl: String,
    private val authService: AuthService,
    private val dataStore: DataStore<Preferences>,
) : UserRepository {

    private val apiUrl = baseUrl.trimEnd('/') + API_V1_PATH

    override suspend fun savePreferredLanguage(userId: String, languageTag: String) {
        // A tag never has a space, so the pair can't be read two ways.
        val saved = "$languageTag $userId"
        if (lastSaved() == saved) return
        runCatchingData {
            val token = authService.idToken() ?: throw DataException(DataError.Unauthorized)
            client.put("$apiUrl/me/preferred-language") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(PreferredLanguage(languageTag))
            }
        }
        remember(saved)
    }

    private suspend fun lastSaved(): String? =
        try {
            dataStore.data.first()[LAST_SAVED]
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A file that can't be read: send the language again, which is harmless.
            null
        }

    private suspend fun remember(saved: String) {
        try {
            dataStore.edit { it[LAST_SAVED] = saved }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The server has it; not remembering only means sending it again.
        }
    }

    private companion object {
        /** The last language stored and whose it is, as "<tag> <user id>". */
        val LAST_SAVED = stringPreferencesKey("saved_preferred_language")
    }
}
