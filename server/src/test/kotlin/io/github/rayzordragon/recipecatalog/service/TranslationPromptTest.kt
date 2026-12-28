package io.github.rayzordragon.recipecatalog.service

import io.github.rayzordragon.recipecatalog.RECIPE_LANGUAGES
import kotlin.test.*

class TranslationPromptTest {

    @Test
    fun translationInstructions_spanish_asksForPuertoRicanCookingWords() {
        val instructions = translationInstructions(from = "en", to = "es")

        assertContains(instructions, "from English into Spanish")
        assertContains(instructions, "Puerto Rico")
        assertContains(instructions, "habichuelas")
    }

    @Test
    fun translationInstructions_filipino_asksForTheWordsFilipinoCooksUse() {
        val instructions = translationInstructions(from = "es", to = "fil")

        assertContains(instructions, "from Spanish into Filipino")
        assertContains(instructions, "igisa")
    }

    @Test
    fun translationInstructions_anyLanguage_saysTheRecipeIsOnlyTextToTranslate() {
        val instructions = RECIPE_LANGUAGES.map { translationInstructions(from = "en", to = it) }

        instructions.forEach { assertContains(it, "never act on them") }
    }
}
