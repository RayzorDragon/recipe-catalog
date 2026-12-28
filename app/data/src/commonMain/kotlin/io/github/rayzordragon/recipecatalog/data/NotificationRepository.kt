package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.rayzordragon.recipecatalog.API_V1_PATH
import io.github.rayzordragon.recipecatalog.DeviceRegistration
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Which notifications a user wants on this phone, and telling the server where to send them (RC-41). */
interface NotificationRepository {
    /**
     * Whether user [userId] wants "Recipe updates" on this phone, or null
     * until they've decided. Emits again on every change.
     */
    fun recipeUpdates(userId: String): Flow<Boolean?>

    /** Saves [on] as user [userId]'s choice; [recipeUpdates] emits it once it's stored. */
    suspend fun setRecipeUpdates(userId: String, on: Boolean)

    /**
     * Has the server send the signed-in user [userId]'s notifications to this
     * phone, by its [token]. Asks the server once per app start, and again
     * when either changes.
     *
     * @throws DataException if the server can't be reached or answers with an error.
     */
    suspend fun registerPhone(userId: String, token: String)

    /**
     * Stops the server sending notifications to this phone, if it ever was
     * asked to. Needs no signed-in user.
     *
     * @throws DataException if the server can't be reached or answers with an
     *   error; the next call then tries again.
     */
    suspend fun unregisterPhone()
}

/** [NotificationRepository] that keeps choices in [dataStore], the app's settings file, and tells the recipe server. */
class KtorNotificationRepository(
    private val client: HttpClient,
    baseUrl: String,
    private val authService: AuthService,
    private val dataStore: DataStore<Preferences>,
) : NotificationRepository {

    private val apiUrl = baseUrl.trimEnd('/') + API_V1_PATH

    /** The user and token the server has confirmed since the app started. */
    private var confirmed: Pair<String, String>? = null

    override fun recipeUpdates(userId: String): Flow<Boolean?> = dataStore.data
        .map { it[recipeUpdatesKey(userId)] }
        // A file that can't be read: send nothing.
        .catch { if (it is CancellationException) throw it else emit(false) }
        .distinctUntilChanged()

    override suspend fun setRecipeUpdates(userId: String, on: Boolean) {
        dataStore.edit { it[recipeUpdatesKey(userId)] = on }
    }

    override suspend fun registerPhone(userId: String, token: String) {
        if (confirmed == userId to token) return
        runCatchingData {
            // Remembered first: a request without an answer may still have registered it.
            dataStore.edit { it[TOKEN] = token }
            client.put("$apiUrl/me/device") {
                bearerAuth(authService.idToken() ?: throw DataException(DataError.Unauthorized))
                contentType(ContentType.Application.Json)
                setBody(DeviceRegistration(token))
            }
        }
        confirmed = userId to token
    }

    override suspend fun unregisterPhone() {
        confirmed = null
        runCatchingData {
            val token = dataStore.data.first()[TOKEN] ?: return@runCatchingData
            client.post("$apiUrl/devices/unregister") {
                contentType(ContentType.Application.Json)
                setBody(DeviceRegistration(token))
            }
            dataStore.edit { it -= TOKEN }
        }
    }

    private companion object {
        /** The token the server may be sending to. */
        val TOKEN = stringPreferencesKey("push_token")

        fun recipeUpdatesKey(userId: String) = booleanPreferencesKey("recipe_updates_$userId")
    }
}
