package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KtorUserRepositoryTest {

    private val fileSystem = FakeFileSystem()
    private val path = "/app/settings.preferences_pb".toPath()
    private val requests = mutableListOf<HttpRequestData>()
    private var status = HttpStatusCode.NoContent
    private val signedIn = FakeAuthService(user = AuthUser("ada", "Ada", null))

    private fun TestScope.repository(authService: FakeAuthService = signedIn): KtorUserRepository {
        val engine = MockEngine { request ->
            requests += request
            respond("", status)
        }
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            storage = OkioStorage(fileSystem, PreferencesSerializer) { path },
            scope = backgroundScope,
        )
        return KtorUserRepository(createHttpClient(engine), "http://test-server/", authService, dataStore)
    }

    private fun sentBodies() = requests.map { (it.body as TextContent).text }

    @Test
    fun savePreferredLanguage_signedIn_putsItWithTheIdToken() = runTest {
        val repository = repository()

        repository.savePreferredLanguage("ada", "es-PR")

        val request = requests.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("http://test-server/api/v1/me/preferred-language", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
        assertEquals("""{"preferredLanguage":"es-PR"}""", sentBodies().single())
    }

    @Test
    fun savePreferredLanguage_sameAsLastSaved_sendsNothing() = runTest {
        val repository = repository()
        repository.savePreferredLanguage("ada", "es")

        repository.savePreferredLanguage("ada", "es")

        assertEquals(1, requests.size)
    }

    @Test
    fun savePreferredLanguage_changedLanguage_sendsTheNewOne() = runTest {
        val repository = repository()
        repository.savePreferredLanguage("ada", "es")

        repository.savePreferredLanguage("ada", "en")

        assertEquals(listOf("""{"preferredLanguage":"es"}""", """{"preferredLanguage":"en"}"""), sentBodies())
    }

    @Test
    fun savePreferredLanguage_anotherUserSameLanguage_sendsIt() = runTest {
        val repository = repository()
        repository.savePreferredLanguage("ada", "es")

        repository.savePreferredLanguage("grace", "es")

        assertEquals(2, requests.size)
    }

    @Test
    fun savePreferredLanguage_afterAFailure_sendsItAgain() = runTest {
        val repository = repository()
        status = HttpStatusCode.InternalServerError
        val error = assertFailsWith<DataException> { repository.savePreferredLanguage("ada", "es") }.error
        status = HttpStatusCode.NoContent

        repository.savePreferredLanguage("ada", "es")

        assertEquals(DataError.Server, error)
        assertEquals(2, requests.size)
    }

    @Test
    fun savePreferredLanguage_signedOut_failsWithUnauthorizedWithoutAsking() = runTest {
        val repository = repository(FakeAuthService())

        val error = assertFailsWith<DataException> { repository.savePreferredLanguage("ada", "es") }.error

        assertEquals(DataError.Unauthorized, error)
        assertEquals(emptyList(), requests)
    }

    @Test
    fun savePreferredLanguage_unreadableFile_stillSendsIt() = runTest {
        fileSystem.createDirectories(path.parent!!)
        fileSystem.write(path) { writeUtf8("not a preferences file") }
        val repository = repository()

        repository.savePreferredLanguage("ada", "es")

        assertEquals(1, requests.size)
    }
}
