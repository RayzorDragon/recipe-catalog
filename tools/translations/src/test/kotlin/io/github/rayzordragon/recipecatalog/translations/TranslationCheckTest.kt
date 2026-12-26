package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TranslationCheckTest {

    @Test
    fun problem_samePlaceholdersInAnotherOrder_findsNothing() {
        val source = english("source", "%1\$s, by %2\$s")

        val problem = TranslationCheck.problem(source, "De %2\$s: %1\$s", Language.SPANISH)

        assertNull(problem)
    }

    @Test
    fun problem_textThatWouldShowWrongly_findsEachKind() {
        val source = english("source", "By %1\$s")
        val broken = listOf("", "Por", "Por %1\$s y %2\$s", "Por %1\$s, 100%", "Por \\'%1\$s\\'", "Por\n%1\$s", "Por % 1\$s")

        val problems = broken.associateWith { TranslationCheck.problem(source, it, Language.SPANISH) }

        assertEquals(emptyMap(), problems.filterValues { it == null })
    }

    @Test
    fun problem_singularWithoutItsNumber_isWrongOnlyWhereOneMeansMoreThanOne() {
        val source = english("steps", "%1\$s step", "one")

        val spanish = TranslationCheck.problem(source, "Un paso", Language.SPANISH)
        val filipino = TranslationCheck.problem(source, "Isang hakbang", Language.FILIPINO)

        assertNull(spanish)
        assertNotNull(filipino)
    }
}
