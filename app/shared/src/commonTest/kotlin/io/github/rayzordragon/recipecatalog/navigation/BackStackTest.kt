package io.github.rayzordragon.recipecatalog.navigation

import androidx.navigation3.runtime.NavKey
import io.github.rayzordragon.recipecatalog.recipes.RecipeDetail
import io.github.rayzordragon.recipecatalog.recipes.RecipeList
import kotlin.test.Test
import kotlin.test.assertEquals

class BackStackTest {

    @Test
    fun openOrReturnTo_keyNotOnTheStack_pushesIt() {
        val stack = mutableListOf<NavKey>(RecipeList, RecipeDetail("apple-pie"))

        stack.openOrReturnTo(RecipeDetail("pie-crust"))

        assertEquals(listOf(RecipeList, RecipeDetail("apple-pie"), RecipeDetail("pie-crust")), stack)
    }

    @Test
    fun openOrReturnTo_keyFurtherDown_removesEverythingAboveIt() {
        val stack = mutableListOf<NavKey>(RecipeList, RecipeDetail("apple-pie"), RecipeDetail("pie-crust"))

        stack.openOrReturnTo(RecipeDetail("apple-pie"))

        assertEquals(listOf(RecipeList, RecipeDetail("apple-pie")), stack)
    }

    @Test
    fun openOrReturnTo_keyOnTop_leavesTheStackAsItIs() {
        val stack = mutableListOf<NavKey>(RecipeList, RecipeDetail("pie-crust"))

        stack.openOrReturnTo(RecipeDetail("pie-crust"))

        assertEquals(listOf(RecipeList, RecipeDetail("pie-crust")), stack)
    }

    @Test
    fun closeRecipe_openInTwoVersions_removesOnlyThatRecipe() {
        val stack = mutableListOf<NavKey>(RecipeList, RecipeDetail("apple-pie"), RecipeDetail("pie-crust", version = 1), RecipeDetail("pie-crust"))

        stack.closeRecipe("pie-crust")

        assertEquals(listOf(RecipeList, RecipeDetail("apple-pie")), stack)
    }
}
