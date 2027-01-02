package io.github.rayzordragon.recipecatalog.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import io.github.rayzordragon.recipecatalog.account.Account
import io.github.rayzordragon.recipecatalog.account.accountEntries
import io.github.rayzordragon.recipecatalog.account.accountNavKeys
import io.github.rayzordragon.recipecatalog.platform.RecipeToOpen
import io.github.rayzordragon.recipecatalog.recipes.NewRecipe
import io.github.rayzordragon.recipecatalog.recipes.RecipeDetail
import io.github.rayzordragon.recipecatalog.recipes.RecipeList
import io.github.rayzordragon.recipecatalog.recipes.EditRecipe
import io.github.rayzordragon.recipecatalog.recipes.recipesEntries
import io.github.rayzordragon.recipecatalog.recipes.recipesNavKeys
import io.github.rayzordragon.recipecatalog.settings.Settings
import io.github.rayzordragon.recipecatalog.settings.settingsEntries
import io.github.rayzordragon.recipecatalog.settings.settingsNavKeys
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

/**
 * Every destination's key, registered so the back stack can be saved and
 * restored after process death on iOS as well as Android (ADR 5).
 */
internal val navKeys = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            recipesNavKeys()
            accountNavKeys()
            settingsNavKeys()
        }
    }
}

/**
 * The app's one back stack and its destinations (ADR 5). Features report where
 * the user wants to go through callbacks; only this function changes the stack.
 * Each destination gets its own ViewModels, cleared when it's popped.
 *
 * @param recipeToOpen what a tapped notification (RC-41) or shared link (RC-44) asks for. It opens on top, or returns to the
 * recipe if it's already open; a recipe form left that way keeps its draft.
 */
@Composable
fun AppNavigation(recipeToOpen: RecipeToOpen) {
    val backStack = rememberNavBackStack(navKeys, RecipeList)
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    val askedRecipeId by recipeToOpen.id.collectAsStateWithLifecycle()
    LaunchedEffect(askedRecipeId) {
        askedRecipeId?.let {
            backStack.openOrReturnTo(RecipeDetail(it))
            recipeToOpen.opened()
        }
    }
    NavDisplay(
        backStack = backStack,
        onBack = back,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            recipesEntries(
                onOpenRecipe = { backStack.openOrReturnTo(RecipeDetail(it)) },
                onOpenVersion = { id, version -> backStack.openOrReturnTo(RecipeDetail(id, version)) },
                onOpenAccount = { backStack.add(Account) },
                onOpenSettings = { backStack.add(Settings) },
                onNewRecipe = { backStack.add(NewRecipe) },
                // The saved recipe takes the form's place, so Back goes to the list.
                onRecipeCreated = { id -> backStack[backStack.lastIndex] = RecipeDetail(id) },
                onEditRecipe = { id -> backStack.add(EditRecipe(id)) },
                onRecipeDeleted = { id -> backStack.closeRecipe(id) },
                onBack = back,
            )
            accountEntries(onOpenSettings = { backStack.add(Settings) }, onBack = back)
            settingsEntries(onBack = back)
        },
    )
}
