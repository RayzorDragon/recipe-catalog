package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import io.github.rayzordragon.recipecatalog.platform.AuthUser
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KtorNotificationRepositoryTest {

    private val requests = mutableListOf<String>()
    private var status = HttpStatusCode.NoContent
    private var offline = false

    private fun TestScope.repository(
        authService: FakeAuthService = FakeAuthService(user = AuthUser("ada", "Ada", null)),
    ): KtorNotificationRepository {
        val engine = MockEngine { request ->
            val body = (request.body as TextContent).text
            requests += "${request.method.value} ${request.url} ${request.headers[HttpHeaders.Authorization]} $body"
            if (offline) throw IOException("offline")
            respond("", status)
        }
        val dataStore = PreferenceDataStoreFactory.create(
            storage = OkioStorage(FakeFileSystem(), PreferencesSerializer) { "/app/settings.preferences_pb".toPath() },
            scope = backgroundScope,
        )
        return KtorNotificationRepository(createHttpClient(engine), "http://test-server/", authService, dataStore)
    }

    private val registration = """PUT http://test-server/api/v1/me/device Bearer fake-id-token {"token":"phone"}"""
    private val removal = """POST http://test-server/api/v1/devices/unregister null {"token":"phone"}"""

    @Test
    fun recipeUpdates_oneUserDecided_leavesTheOthersUndecided() = runTest {
        val repository = repository()

        repository.setRecipeUpdates("ada", false)

        assertEquals(false, repository.recipeUpdates("ada").first())
        assertNull(repository.recipeUpdates("grace").first())
    }

    @Test
    fun registerPhone_twice_asksTheServerOnce() = runTest {
        val repository = repository()

        repeat(2) { repository.registerPhone("ada", "phone") }

        assertEquals(listOf(registration), requests)
    }

    @Test
    fun registerPhone_noIdToken_failsWithoutARequest() = runTest {
        val repository = repository(FakeAuthService())

        val failure = assertFailsWith<DataException> { repository.registerPhone("ada", "phone") }

        assertEquals(DataError.Unauthorized, failure.error)
        assertEquals(emptyList(), requests)
    }

    @Test
    fun unregisterPhone_neverRegistered_asksNothing() = runTest {
        val repository = repository()

        repository.unregisterPhone()

        assertEquals(emptyList(), requests)
    }

    @Test
    fun unregisterPhone_registered_removesItOnceWithoutTheIdToken() = runTest {
        val repository = repository()
        repository.registerPhone("ada", "phone")

        repeat(2) { repository.unregisterPhone() }

        assertEquals(listOf(registration, removal), requests)
    }

    @Test
    fun unregisterPhone_registrationHadNoAnswer_stillRemovesIt() = runTest {
        val repository = repository()
        offline = true
        assertFailsWith<DataException> { repository.registerPhone("ada", "phone") }
        offline = false

        repository.unregisterPhone()

        assertEquals(listOf(registration, removal), requests)
    }

    @Test
    fun unregisterPhone_serverFails_triesAgainNextTime() = runTest {
        val repository = repository()
        repository.registerPhone("ada", "phone")
        status = HttpStatusCode.InternalServerError
        assertFailsWith<DataException> { repository.unregisterPhone() }
        status = HttpStatusCode.NoContent

        repository.unregisterPhone()

        assertEquals(listOf(registration, removal, removal), requests)
    }
}
