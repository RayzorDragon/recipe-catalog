package io.github.rayzordragon.recipecatalog.data

import kotlin.test.*

class SampleRecipesTest {

    @Test
    fun sampleRecipes_allEntries_haveUniqueIdsAndContent() {
        assertEquals(sampleRecipes.size, sampleRecipes.map { it.id }.toSet().size)
        sampleRecipes.forEach {
            assertTrue(it.title.isNotBlank(), "title of ${it.id}")
            assertTrue(it.steps.isNotEmpty(), "steps of ${it.id}")
        }
    }
}
