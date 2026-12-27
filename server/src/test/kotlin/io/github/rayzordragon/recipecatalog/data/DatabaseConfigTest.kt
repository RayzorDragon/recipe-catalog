package io.github.rayzordragon.recipecatalog.data

import kotlin.test.*

class DatabaseConfigTest {

    private fun configFrom(vararg vars: Pair<String, String>) = DatabaseConfig.fromEnvironment(mapOf(*vars)::get)

    @Test
    fun fromEnvironment_allVariablesSet_readsAllThree() {
        val config = configFrom(
            "DATABASE_URL" to "jdbc:postgresql://db:5432/recipe_catalog",
            "DATABASE_USER" to "recipe_catalog",
            "DATABASE_PASSWORD" to "s3cret",
        )

        assertEquals(DatabaseConfig("jdbc:postgresql://db:5432/recipe_catalog", "recipe_catalog", "s3cret"), config)
    }

    @Test
    fun fromEnvironment_passwordMissing_hasNullPassword() {
        val config = configFrom("DATABASE_URL" to "jdbc:postgresql://localhost/x", "DATABASE_USER" to "x")

        assertNull(config.password)
    }

    @Test
    fun fromEnvironment_urlOrUserMissing_throwsNamingTheVariable() {
        val noUrl = assertFailsWith<IllegalArgumentException> { configFrom("DATABASE_USER" to "x") }
        val noUser = assertFailsWith<IllegalArgumentException> { configFrom("DATABASE_URL" to "jdbc:postgresql://localhost/x") }

        assertTrue(noUrl.message!!.contains("DATABASE_URL"))
        assertTrue(noUser.message!!.contains("DATABASE_USER"))
    }

    @Test
    fun fromEnvironment_nonJdbcPostgresUrl_throws() {
        assertFailsWith<IllegalArgumentException> {
            configFrom("DATABASE_URL" to "postgres://localhost/x", "DATABASE_USER" to "x")
        }
    }

    @Test
    fun toString_passwordSet_hidesThePassword() {
        val config = DatabaseConfig("jdbc:postgresql://localhost/x", "x", "s3cret")

        val text = config.toString()

        assertFalse(text.contains("s3cret"))
    }
}
