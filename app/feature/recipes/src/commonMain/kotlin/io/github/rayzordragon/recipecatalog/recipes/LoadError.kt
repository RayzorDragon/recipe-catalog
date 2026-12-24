package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.designsystem.MessageState
import io.github.rayzordragon.recipecatalog.designsystem.StateAction
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.error_too_many_requests
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_error_server
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_not_found
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_error_network
import recipecatalog.app.feature.recipes.generated.resources.recipe_list_error_server
import recipecatalog.app.feature.recipes.generated.resources.retry

/** What failed to load, which picks the words of [LoadError]. */
internal enum class LoadSubject { Recipes, Recipe }

/**
 * Why [subject] didn't load, with Retry. The message says whether the server
 * couldn't be reached or answered with an error (RC-62). A recipe that no
 * longer exists offers no retry. A reason this app doesn't know shows in the
 * server's own words (RC-68). Retrying is always the user's choice;
 * screens never retry on their own (ADR 2).
 */
@Composable
internal fun LoadError(error: DataError, subject: LoadSubject, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val notFound = error == DataError.NotFound && subject == LoadSubject.Recipe
    val retry = if (notFound) null else StateAction(stringResource(Res.string.retry), onRetry)
    val message = if (error is DataError.Rejected) error.message else stringResource(loadErrorMessage(error, subject))
    MessageState(message, modifier, retry)
}

internal fun loadErrorMessage(error: DataError, subject: LoadSubject): StringResource = when {
    error == DataError.TooManyRequests -> Res.string.error_too_many_requests
    error == DataError.NotFound && subject == LoadSubject.Recipe -> Res.string.recipe_detail_not_found
    error == DataError.Network -> when (subject) {
        LoadSubject.Recipes -> Res.string.recipe_list_error_network
        LoadSubject.Recipe -> Res.string.recipe_detail_error_network
    }
    else -> when (subject) {
        LoadSubject.Recipes -> Res.string.recipe_list_error_server
        LoadSubject.Recipe -> Res.string.recipe_detail_error_server
    }
}
