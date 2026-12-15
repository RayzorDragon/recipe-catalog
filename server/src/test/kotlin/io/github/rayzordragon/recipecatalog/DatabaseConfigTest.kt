package io.github.rayzordragon.recipecatalog

import kotlin.test.*

class DatabaseConfigTest {

    private fun configFrom(vararg vars: Pair<String, String>) = DatabaseConfig.fromEnvironment(mapOf(*vars)::get)

    @Test
    fun readsAllThreeVariables() {
        val config = configFrom(
            "DATABASE_URL" to "jdbc:postgresql://db:5432/recipe_catalog",
            "DATABASE_USER" to "recipe_catalog",
            "DATABASE_PASSWORD" to "s3cret",
        )
        assertEquals(DatabaseConfig("jdbc:postgresql://db:5432/recipe_catalog", "recipe_catalog", "s3cret"), config)
    }

    @Test
    fun passwordIsOptional() {
        val config = configFrom("DATABASE_URL" to "jdbc:postgresql://localhost/x", "DATABASE_USER" to "x")
        assertNull(config.password)
    }

    @Test
    fun missingUrlOrUserFailsWithTheVariableName() {
        val noUrl = assertFailsWith<IllegalArgumentException> { configFrom("DATABASE_USER" to "x") }
        assertTrue(noUrl.message!!.contains("DATABASE_URL"))
        val noUser = assertFailsWith<IllegalArgumentException> { configFrom("DATABASE_URL" to "jdbc:postgresql://localhost/x") }
        assertTrue(noUser.message!!.contains("DATABASE_USER"))
    }

    @Test
    fun nonPostgresUrlIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            configFrom("DATABASE_URL" to "postgres://localhost/x", "DATABASE_USER" to "x")
        }
    }

    @Test
    fun toStringHidesThePassword() {
        val config = DatabaseConfig("jdbc:postgresql://localhost/x", "x", "s3cret")
        assertFalse(config.toString().contains("s3cret"))
    }
}
