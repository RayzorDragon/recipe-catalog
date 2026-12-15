package io.github.rayzordragon.recipecatalog

import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlin.test.*

class ApplicationTest {

    private fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application { module(FakeRecipeRepository(sampleRecipes)) }
        block()
    }

    @Test
    fun getRoot_anyRequest_returnsHelloKtor() = testApp {
        val response = client.get("/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Hello, Ktor!", response.bodyAsText())
    }

    @Test
    fun getHealth_serverRunning_returnsOk() = testApp {
        val response = client.get("/health")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("OK", response.bodyAsText())
    }

    @Test
    fun getRecipes_sampleRecipesStored_returnsThemAsJson() = testApp {
        val jsonClient = createClient {
            install(ContentNegotiation) { json() }
        }

        val response = jsonClient.get("/recipes")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.contentType()?.match(ContentType.Application.Json) == true)
        val recipes: List<Recipe> = response.body()
        assertEquals(3, recipes.size)
        assertEquals(sampleRecipes, recipes)
    }

    @Test
    fun sampleRecipes_allEntries_haveUniqueIdsAndContent() {
        assertEquals(sampleRecipes.size, sampleRecipes.map { it.id }.toSet().size)
        sampleRecipes.forEach {
            assertTrue(it.title.isNotBlank(), "title of ${it.id}")
            assertTrue(it.body.isNotBlank(), "body of ${it.id}")
        }
    }

    @Test
    fun portFrom_valueMissingOrBlank_returns8080() {
        assertEquals(8080, portFrom(null))
        assertEquals(8080, portFrom(""))
        assertEquals(8080, portFrom("  "))
    }

    @Test
    fun portFrom_validNumber_returnsItTrimmed() {
        assertEquals(9000, portFrom("9000"))
        assertEquals(9000, portFrom(" 9000 "))
    }

    @Test
    fun portFrom_invalidValue_throwsMessageNamingPort() {
        listOf("abc", "0", "70000", "-1").forEach { value ->
            val error = assertFailsWith<IllegalArgumentException> { portFrom(value) }
            assertTrue(error.message!!.contains("PORT"), "message for \"$value\"")
        }
    }
}
