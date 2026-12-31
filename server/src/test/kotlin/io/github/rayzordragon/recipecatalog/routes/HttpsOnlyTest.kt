package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.data.FakeDeviceRepository
import io.github.rayzordragon.recipecatalog.data.FakeRecipeRepository
import io.github.rayzordragon.recipecatalog.data.FakeUserRepository
import io.github.rayzordragon.recipecatalog.data.sampleRecipes
import io.github.rayzordragon.recipecatalog.module
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlin.test.*

class HttpsOnlyTest {

    private var writes = 0

    /** The app with a stand-in write route that counts what reaches it. */
    private fun testApp(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application {
            module(FakeRecipeRepository(sampleRecipes), FakeUserRepository(), FakeDeviceRepository())
            routing {
                post("/write") {
                    writes++
                    call.respondText("saved")
                }
            }
        }
        block(createClient { followRedirects = false })
    }

    private fun HttpRequestBuilder.cameOver(scheme: String) {
        header(HttpHeaders.Host, "api.example.com")
        header(HttpHeaders.XForwardedProto, scheme)
    }

    @Test
    fun getRecipes_overPlainHttp_redirectsToTheSameAddressOnHttps() = testApp { client ->
        val response = client.get("/api/v1/recipes?label=vegan") { cameOver("http") }

        assertEquals(HttpStatusCode.MovedPermanently, response.status)
        assertEquals("https://api.example.com/api/v1/recipes?label=vegan", response.headers[HttpHeaders.Location])
    }

    @Test
    fun postWrite_overPlainHttp_isRefusedBeforeTheRouteRuns() = testApp { client ->
        val response = client.post("/write") { cameOver("http") }

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(0, writes)
    }

    @Test
    fun postWrite_overHttps_reachesTheRoute() = testApp { client ->
        val response = client.post("/write") { cameOver("https") }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(1, writes)
    }

    @Test
    fun getRecipes_overHttps_succeeds() = testApp { client ->
        val response = client.get("/api/v1/recipes") { cameOver("https") }

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun getHealth_noProxyInFront_succeeds() = testApp { client ->
        val response = client.get("/health")

        assertEquals(HttpStatusCode.OK, response.status)
    }
}
