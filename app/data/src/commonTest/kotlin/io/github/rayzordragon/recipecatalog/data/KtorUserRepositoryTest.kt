package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import io.github.rayzordragon.recipecatalog.EmailSettings
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KtorUserRepositoryTest {

    private val fileSystem = FakeFileSystem()
    private val path = "/app/settings.preferences_pb".toPath()
    private val requests = mutableListOf<HttpRequestData>()
    private var status = HttpStatusCode.NoContent
    private var answer = ""
    private val signedIn = FakeAuthService(user = AuthUser("ada", "Ada", null))

    private fun TestScope.repository(authService: FakeAuthService = signedIn): KtorUserRepository {
        val engine = MockEngine { request ->
            requests += request
            respond(answer, status, headersOf(HttpHeaders.ContentType, "application/json"))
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
    fun displayName_set_getsItWithTheIdToken() = runTest {
        status = HttpStatusCode.OK
        answer = """{"displayName":"Chef Ada"}"""

        val name = repository().displayName()

        val request = requests.single()
        assertEquals("Chef Ada", name)
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("http://test-server/api/v1/me/display-name", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun displayName_neverSet_isNull() = runTest {
        status = HttpStatusCode.OK
        answer = """{"displayName":null}"""

        val name = repository().displayName()

        assertNull(name)
    }

    @Test
    fun saveDisplayName_valid_putsItAndReturnsItAsStored() = runTest {
        status = HttpStatusCode.OK
        answer = """{"displayName":"Chef Ada"}"""

        val stored = repository().saveDisplayName(" Chef  Ada ")

        assertEquals("Chef Ada", stored)
        assertEquals(HttpMethod.Put, requests.single().method)
        assertEquals("""{"displayName":" Chef  Ada "}""", sentBodies().single())
    }

    @Test
    fun saveDisplayName_rejected_failsWithTheFieldError() = runTest {
        status = HttpStatusCode.BadRequest
        answer = """{"code":"INVALID_REQUEST","errors":[{"field":"displayName","message":"Too long","code":"DISPLAY_NAME_TOO_LONG"}]}"""

        val error = assertFailsWith<DataException> { repository().saveDisplayName("Ada") }.error

        assertEquals(DataError.Invalid(listOf(FieldError("displayName", "Too long", "DISPLAY_NAME_TOO_LONG"))), error)
    }

    @Test
    fun clearDisplayName_signedIn_deletesItWithTheIdToken() = runTest {
        repository().clearDisplayName()

        val request = requests.single()
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("http://test-server/api/v1/me/display-name", request.url.toString())
        assertEquals("Bearer fake-id-token", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun displayName_signedOut_failsWithUnauthorizedWithoutAsking() = runTest {
        val repository = repository(FakeAuthService())

        val error = assertFailsWith<DataException> { repository.displayName() }.error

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

    // Notifications by email (RC-42).

    @Test
    fun emailSettings_signedIn_returnsThem() = runTest {
        status = HttpStatusCode.OK
        answer = """{"recipeUpdates":true,"address":"ada@example.com"}"""

        val settings = repository().emailSettings()

        assertEquals(EmailSettings(true, "ada@example.com"), settings)
        assertEquals("http://test-server/api/v1/me/email-settings", requests.single().url.toString())
        assertEquals("Bearer fake-id-token", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun emailSettings_serverSendsNoEmails_returnsNull() = runTest {
        status = HttpStatusCode.NotFound

        val settings = repository().emailSettings()

        assertNull(settings)
    }

    @Test
    fun emailSettings_serverFails_failsWithServer() = runTest {
        status = HttpStatusCode.InternalServerError

        val error = assertFailsWith<DataException> { repository().emailSettings() }.error

        assertEquals(DataError.Server, error)
    }

    @Test
    fun setRecipeUpdateEmails_on_putsItAndReturnsWhatIsStored() = runTest {
        status = HttpStatusCode.OK
        answer = """{"recipeUpdates":true,"address":"ada@example.com"}"""

        val stored = repository().setRecipeUpdateEmails(true)

        assertEquals(EmailSettings(true, "ada@example.com"), stored)
        assertEquals(HttpMethod.Put, requests.single().method)
        assertEquals("""{"recipeUpdates":true}""", sentBodies().single())
    }
}
