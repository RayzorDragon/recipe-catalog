package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ClaudeCodeTranslatorTest {

    @Test
    fun userPrompt_stringsAndExamples_carriesTextNoteAndExistingWording() {
        val strings = listOf(english("retry", "Retry", note = "Button, about 10 letters."))

        val prompt = ClaudeCodeTranslator.userPrompt(strings, mapOf("Save" to "Guardar"))

        listOf("recipes/retry", "Retry", "Button, about 10 letters.", "Guardar").forEach { assertTrue(it in prompt, prompt) }
    }

    @Test
    fun readAnswer_structuredOutput_returnsTextsById() {
        val output = """{"is_error":false,"result":"","structured_output":{"translations":[{"id":"recipes/a","text":"Á"}]}}"""

        val answer = ClaudeCodeTranslator.readAnswer(output)

        assertEquals(mapOf("recipes/a" to "Á"), answer)
    }

    @Test
    fun readAnswer_errorOrUnreadableOutput_throwsTranslatorException() {
        val outputs = listOf("""{"is_error":true,"result":"Not logged in"}""", """{"result":"Hello"}""", "not JSON", "", "[]")

        outputs.forEach { output ->
            assertFailsWith<TranslatorException>(output) { ClaudeCodeTranslator.readAnswer(output) }
        }
    }
}
