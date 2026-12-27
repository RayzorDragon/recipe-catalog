package io.github.rayzordragon.recipecatalog

import kotlin.test.*

class ApplicationTest {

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
