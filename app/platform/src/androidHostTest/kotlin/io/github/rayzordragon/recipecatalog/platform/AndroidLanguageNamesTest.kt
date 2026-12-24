package io.github.rayzordragon.recipecatalog.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Checks the names really come from the platform's locale data (RC-108 AC4). */
class AndroidLanguageNamesTest {

    private val names = AndroidLanguageNames()

    @Test
    fun nameOf_offeredLanguagesInThemselves_givesTheirOwnNames() {
        val tags = listOf("en", "es", "fr", "pt-BR")

        val own = tags.map { names.nameOf(it, it)?.lowercase() }

        assertEquals(listOf("english", "español", "français", "português (brasil)"), own)
    }

    @Test
    fun nameOf_spanishInEnglish_givesSpanish() {
        val name = names.nameOf("es", "en")

        assertEquals("Spanish", name)
    }

    @Test
    fun nameOf_madeUpLanguage_isNull() {
        val name = names.nameOf("qqq", "en")

        assertNull(name)
    }
}
