package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rayzordragon.recipecatalog.AdaptedFrom
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.data.DataError
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.recipe_adapted_from
import recipecatalog.app.feature.recipes.generated.resources.recipe_adapted_from_by
import recipecatalog.app.feature.recipes.generated.resources.recipe_adapted_from_former_member
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_copy_sign_in
import recipecatalog.app.feature.recipes.generated.resources.recipe_copying
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_sign_in
import recipecatalog.app.feature.recipes.generated.resources.retry

/** Where copying someone else's recipe to one's own is (RC-43). */
sealed interface CopyState {
    /** Nobody has asked for it yet. */
    data object Idle : CopyState

    data object InProgress : CopyState

    /** Only people who are signed in have recipes of their own. */
    data object NeedsSignIn : CopyState

    data class Failed(val error: DataError) : CopyState

    /** The copy is stored as [recipeId]; the app opens it. */
    data class Copied(val recipeId: String) : CopyState
}

/** What the reader can do about copying a recipe. */
class CopyCallbacks(
    /** Makes the copy, the first time or again after a failure. */
    val onCopy: () -> Unit = {},
    val onSignIn: () -> Unit = {},
)

/** Whether the reader can copy the recipe: someone else's, as it is now. An older version leads to the newest one instead. */
internal fun Recipe.canBeCopied() = !canEdit && newerVersion == null

/** The button that copies the recipe, or how copying it is going. Screen readers hear every change. */
@Composable
internal fun CopyBar(state: CopyState, callbacks: CopyCallbacks, modifier: Modifier = Modifier) {
    when (state) {
        CopyState.Idle -> OutlinedButton(onClick = callbacks.onCopy, modifier) { Text(stringResource(Res.string.recipe_copy)) }
        // Copied stays only until the copy opens on top.
        CopyState.InProgress, is CopyState.Copied -> ProgressMessage(stringResource(Res.string.recipe_copying), modifier)
        CopyState.NeedsSignIn -> MessageWithButton(
            stringResource(Res.string.recipe_copy_sign_in),
            stringResource(Res.string.recipe_list_sign_in),
            callbacks.onSignIn,
            modifier,
        )
        is CopyState.Failed -> MessageWithButton(
            copyErrorText(state.error),
            stringResource(Res.string.retry),
            callbacks.onCopy,
            modifier,
        )
    }
}

/** Why a copy couldn't be made, for the reader. */
@Composable
internal fun copyErrorText(error: DataError): String =
    if (error is DataError.Rejected) error.message else stringResource(copyErrorMessage(error))

private fun copyErrorMessage(error: DataError): StringResource = when (error) {
    DataError.Network -> Res.string.recipe_copy_error_network
    DataError.TooManyRequests -> Res.string.error_too_many_requests
    else -> Res.string.recipe_copy_error_server
}

/** "Adapted from Apple Pie by Chef Ana", a link to the original while it exists (RC-43). */
@Composable
internal fun AdaptedFromCredit(credit: AdaptedFrom, onOpenRecipe: (recipeId: String) -> Unit, modifier: Modifier = Modifier) {
    val author = credit.author
    val text = when {
        credit.formerMember -> stringResource(Res.string.recipe_adapted_from_former_member, credit.title)
        !author.isNullOrBlank() -> stringResource(Res.string.recipe_adapted_from_by, credit.title, author)
        else -> stringResource(Res.string.recipe_adapted_from, credit.title)
    }
    val originalId = credit.recipeId
    if (originalId == null) {
        Text(text, modifier, style = MaterialTheme.typography.bodyLarge)
    } else {
        RecipeLink(text, onClick = { onOpenRecipe(originalId) }, modifier)
    }
}
