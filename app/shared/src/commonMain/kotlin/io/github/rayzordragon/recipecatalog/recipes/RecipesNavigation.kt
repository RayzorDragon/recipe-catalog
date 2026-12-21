package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.modules.subclass
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The recipe list, where the app starts. */
@Serializable
data object RecipeList : NavKey

/** One recipe. Carries the id, never the recipe, so it survives process death (ADR 5). */
@Serializable
data class RecipeDetail(val recipeId: String) : NavKey

/** The new recipe form (RC-45). */
@Serializable
data object NewRecipe : NavKey

/** Registers this feature's keys so the back stack can be saved on every platform. */
fun PolymorphicModuleBuilder<NavKey>.recipesNavKeys() {
    subclass(RecipeList::class)
    subclass(RecipeDetail::class)
    subclass(NewRecipe::class)
}

/**
 * This feature's destinations. Moving within the feature or out of it is
 * reported through the callbacks; the app root changes the back stack (ADR 5).
 */
fun EntryProviderScope<NavKey>.recipesEntries(
    onOpenRecipe: (recipeId: String) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewRecipe: () -> Unit,
    onRecipeCreated: (recipeId: String) -> Unit,
    onBack: () -> Unit,
) {
    entry<RecipeList> { RecipeListRoute(onOpenRecipe, onOpenAccount, onOpenSettings, onNewRecipe) }
    entry<RecipeDetail> { key -> RecipeDetailRoute(key.recipeId, onOpenRecipe, onBack) }
    entry<NewRecipe> { NewRecipeRoute(onRecipeCreated, onBack) }
}

/** Koin bindings for this feature's ViewModels (ADR 4). */
val recipesModule = module {
    viewModelOf(::RecipeListViewModel)
    viewModelOf(::RecipeDetailViewModel)
    viewModelOf(::NewRecipeViewModel)
}

/** Connects the list screen to its ViewModel. */
@Composable
fun RecipeListRoute(
    onOpenRecipe: (recipeId: String) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewRecipe: () -> Unit,
) {
    val viewModel = koinViewModel<RecipeListViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RecipeListScreen(
        uiState = uiState,
        onRetry = viewModel::load,
        onRecipeClick = { onOpenRecipe(it.id) },
        onTagClick = viewModel::selectTag,
        onClearFilter = viewModel::clearFilter,
        onAccountClick = onOpenAccount,
        onSettingsClick = onOpenSettings,
        onNewRecipeClick = onNewRecipe,
    )
}

/**
 * Connects the detail screen to a ViewModel for [recipeId]. Opening a linked
 * recipe adds it on top, so Back returns here.
 */
@Composable
fun RecipeDetailRoute(recipeId: String, onOpenRecipe: (recipeId: String) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<RecipeDetailViewModel> { parametersOf(recipeId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RecipeDetailScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::load,
        onOpenRecipe = onOpenRecipe,
        onScale = viewModel::scaleTo,
    )
}

/**
 * Connects the new recipe form to its ViewModel. Once saved, reports the new
 * recipe's id so the app root can show it in the form's place.
 */
@Composable
fun NewRecipeRoute(onRecipeCreated: (recipeId: String) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<NewRecipeViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.createdRecipeId) {
        uiState.createdRecipeId?.let { id ->
            viewModel.createdRecipeOpened()
            onRecipeCreated(id)
        }
    }
    NewRecipeScreen(
        uiState = uiState,
        onBack = onBack,
        onTitleChange = viewModel::setTitle,
        onServingsChange = viewModel::setServings,
        onLanguageChange = viewModel::setLanguage,
        ingredientCallbacks = remember(viewModel) {
            IngredientEditorCallbacks(
                onNameChange = viewModel::setIngredientName,
                onQuantityChange = viewModel::setIngredientQuantity,
                onUnitChange = viewModel::setIngredientUnit,
                onNoteChange = viewModel::setIngredientNote,
                onRemove = viewModel::removeIngredient,
                onMove = viewModel::moveIngredient,
            )
        },
        onAddIngredient = viewModel::addIngredient,
        onStepChange = viewModel::setStep,
        onAddStep = viewModel::addStep,
        onSave = viewModel::save,
    )
}
