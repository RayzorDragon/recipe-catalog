package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DisplayNameTest {

    @Test
    fun displayNameError_namesInManyScripts_isNull() {
        val names = listOf(
            "Maria", "José Ñ.", "Chef Ada 2", "O’Brien-Smith", "李小龍", "محمد", "אבי", "किशोर", "ปิยะ",
            "می\u200Cخواهم", "Baker 🍰", "👩\u200D🍳", "❤\uFE0F Cook", "  Ada  ",
        )

        val errors = names.map(::displayNameError)

        assertEquals(names.map { null }, errors)
    }

    @Test
    fun displayNameError_nothingToRead_isRequired() {
        val names = listOf("", "   ", "\n", "\u00A0", "\u0301", "\uFE0F")

        val errors = names.map(::displayNameError)

        assertEquals(names.map { FieldErrorCode.DISPLAY_NAME_REQUIRED }, errors)
    }

    @Test
    fun displayNameError_hiddenCharacters_isInvalid() {
        val names = listOf(
            "Ada\nLovelace", "Ada\tLovelace", "Ada\u2028Lovelace", "Ada\u0000",
            "Ada\u200B", "\u202Eada", "\u2066Ada", "A\u00ADda", "\uFEFFAda", "\u3164", "\u2800",
            "Ada\u200D", "Ada \u200D Lovelace", "Ada\uDB40\uDC41", "Ada\uD83C", "\uDF70Ada", "Ada\uE000",
        )

        val errors = names.map(::displayNameError)

        assertEquals(names.map { FieldErrorCode.INVALID_DISPLAY_NAME }, errors)
    }

    @Test
    fun displayNameError_fiftyCharacters_isNull() {
        val names = listOf("a".repeat(50), "🍰".repeat(50), "  " + "a".repeat(50) + "  ")

        val errors = names.map(::displayNameError)

        assertEquals(listOf(null, null, null), errors)
    }

    @Test
    fun displayNameError_fiftyOneCharacters_isTooLong() {
        val names = listOf("a".repeat(51), "🍰".repeat(51))

        val errors = names.map(::displayNameError)

        assertEquals(names.map { FieldErrorCode.DISPLAY_NAME_TOO_LONG }, errors)
    }

    @Test
    fun normalizeDisplayName_extraSpaces_keepsOneBetweenWords() {
        val name = normalizeDisplayName("  Chef \u00A0  Ada ")

        assertEquals("Chef Ada", name)
    }

    @Test
    fun displayNameError_normalizedName_staysValid() {
        val normalized = normalizeDisplayName(" Chef  Ada ")

        val error = displayNameError(normalized)

        assertNull(error)
    }
}
