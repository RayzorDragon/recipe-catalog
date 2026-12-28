package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.rayzordragon.recipecatalog.API_V1_PATH
import io.github.rayzordragon.recipecatalog.DisplayName
import io.github.rayzordragon.recipecatalog.EmailSettings
import io.github.rayzordragon.recipecatalog.PreferredLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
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

    /**
     * The name the signed-in user chose to show others on their recipes
     * (RC-129), or null when they haven't set one.
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun displayName(): String?

    /**
     * Stores [name] as the signed-in user's display name and returns it as
     * stored, without extra spaces.
     *
     * @throws DataException with [DataError.Invalid] if the server rejects the
     *   name, or another [DataError].
     */
    suspend fun saveDisplayName(name: String): String

    /**
     * Clears the signed-in user's display name, so their recipes show none.
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun clearDisplayName()

    /**
     * Which notifications the signed-in user gets by email (RC-42), or null
     * when the server doesn't send any.
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun emailSettings(): EmailSettings?

    /**
     * Turns "Recipe updates" by email on or off for the signed-in user and
     * returns their settings as stored.
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun setRecipeUpdateEmails(on: Boolean): EmailSettings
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
    private val displayNameUrl = "$apiUrl/me/display-name"
    private val emailSettingsUrl = "$apiUrl/me/email-settings"

    override suspend fun savePreferredLanguage(userId: String, languageTag: String) {
        // A tag never has a space, so the pair can't be read two ways.
        val saved = "$languageTag $userId"
        if (lastSaved() == saved) return
        runCatchingData {
            client.put("$apiUrl/me/preferred-language") {
                bearerAuth(token())
                contentType(ContentType.Application.Json)
                setBody(PreferredLanguage(languageTag))
            }
        }
        remember(saved)
    }

    override suspend fun displayName(): String? = runCatchingData {
        client.get(displayNameUrl) { bearerAuth(token()) }.body<DisplayName>().displayName
    }

    override suspend fun saveDisplayName(name: String): String = runCatchingData {
        val answer = client.put(displayNameUrl) {
            bearerAuth(token())
            contentType(ContentType.Application.Json)
            setBody(DisplayName(name))
        }
        answer.body<DisplayName>().displayName ?: name
    }

    override suspend fun clearDisplayName() {
        runCatchingData { client.delete(displayNameUrl) { bearerAuth(token()) } }
    }

    override suspend fun emailSettings(): EmailSettings? =
        try {
            runCatchingData { client.get(emailSettingsUrl) { bearerAuth(token()) }.body<EmailSettings>() }
        } catch (e: DataException) {
            // A server without emails, or from before RC-42, doesn't have the route.
            if (e.error == DataError.NotFound) null else throw e
        }

    override suspend fun setRecipeUpdateEmails(on: Boolean): EmailSettings = runCatchingData {
        client.put(emailSettingsUrl) {
            bearerAuth(token())
            contentType(ContentType.Application.Json)
            setBody(EmailSettings(recipeUpdates = on))
        }.body<EmailSettings>()
    }

    private suspend fun token(): String = authService.idToken() ?: throw DataException(DataError.Unauthorized)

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
