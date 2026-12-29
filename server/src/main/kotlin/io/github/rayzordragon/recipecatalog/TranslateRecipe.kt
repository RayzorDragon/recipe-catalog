package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.DatabaseConfig
import io.github.rayzordragon.recipecatalog.data.PostgresAiUsageRepository
import io.github.rayzordragon.recipecatalog.data.PostgresRecipeRepository
import io.github.rayzordragon.recipecatalog.data.RecipeText
import io.github.rayzordragon.recipecatalog.data.openDatabase
import io.github.rayzordragon.recipecatalog.service.AiBudget
import io.github.rayzordragon.recipecatalog.service.AiBudgetConfig
import io.github.rayzordragon.recipecatalog.service.ClaudeRecipeTranslator
import io.github.rayzordragon.recipecatalog.service.RecipeTranslationService
import io.github.rayzordragon.recipecatalog.service.TranslateResult
import kotlinx.coroutines.runBlocking
import kotlin.system.exitProcess
import kotlin.time.measureTimedValue

/**
 * A developer's command (RC-77) that translates one recipe of the local
 * database for real, which costs a little, and prints it:
 * `./gradlew :server:translateRecipe --args="buttermilk-pancakes es"`.
 * See docs/recipe-translations.md.
 */
fun main(args: Array<String>) {
    if (args.size != 2) {
        System.err.println("Usage: translateRecipe --args=\"<recipe id> <language tag>\", such as \"buttermilk-pancakes es\"")
        exitProcess(2)
    }
    val (id, language) = args
    val (result, time) = openDatabase(DatabaseConfig.fromEnvironment()).use { database ->
        val recipes = PostgresRecipeRepository(database)
        measureTimedValue {
            runBlocking {
                val budget = AiBudget(PostgresAiUsageRepository(database), AiBudgetConfig.fromEnvironment(), emails = null, scope = this)
                RecipeTranslationService(recipes, ClaudeRecipeTranslator.forDeveloper(), budget, scope = this).translate(id, language, userId = null)
            }
        }
    }
    if (result !is TranslateResult.Done) {
        System.err.println("Not translated: $result")
        exitProcess(1)
    }
    println(result.translation.text.readable())
    println("\nSaved, made from version ${result.translation.recipeVersion}, in $time")
}

private fun RecipeText.readable(): String = buildString {
    appendLine("# $title")
    ingredients.forEach { appendLine("- ${it.name}${it.note?.let { note -> " ($note)" }.orEmpty()}") }
    equipment.forEach { appendLine("* $it") }
    steps.forEachIndexed { index, step -> appendLine("${index + 1}. $step") }
    notes?.let { appendLine(it) }
}.trimEnd()
