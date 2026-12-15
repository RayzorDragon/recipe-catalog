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
        application { module(InMemoryRecipeRepository(sampleRecipes)) }
        block()
    }

    @Test
    fun rootSaysHello() = testApp {
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Hello, Ktor!", response.bodyAsText())
    }

    @Test
    fun healthReturnsOk() = testApp {
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("OK", response.bodyAsText())
    }

    @Test
    fun recipesReturnsThreeRecipesAsJson() = testApp {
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
    fun sampleRecipesHaveUniqueIdsAndContent() {
        assertEquals(sampleRecipes.size, sampleRecipes.map { it.id }.toSet().size)
        sampleRecipes.forEach {
            assertTrue(it.title.isNotBlank(), "title of ${it.id}")
            assertTrue(it.body.isNotBlank(), "body of ${it.id}")
        }
    }

    @Test
    fun portDefaultsTo8080WhenUnset() {
        assertEquals(8080, portFrom(null))
        assertEquals(8080, portFrom(""))
        assertEquals(8080, portFrom("  "))
    }

    @Test
    fun portIsReadFromTheEnvironmentValue() {
        assertEquals(9000, portFrom("9000"))
        assertEquals(9000, portFrom(" 9000 "))
    }

    @Test
    fun invalidPortFailsWithAClearMessage() {
        listOf("abc", "0", "70000", "-1").forEach { value ->
            val error = assertFailsWith<IllegalArgumentException> { portFrom(value) }
            assertTrue(error.message!!.contains("PORT"), "message for \"$value\"")
        }
    }
}
