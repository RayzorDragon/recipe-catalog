package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.runtime.Composable
import io.github.rayzordragon.recipecatalog.FieldError
import io.github.rayzordragon.recipecatalog.FieldErrorCode
import io.github.rayzordragon.recipecatalog.platform.LocalNumberFormat
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_amount_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_allergen
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_blank
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_dietary_label
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_language
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_link_loop
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_link_going_away
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_link_missing
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_linked_version
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_related_to_itself
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_related_twice
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_source_empty
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_error_unit
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_name_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_ingredient_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_servings_not_a_number
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_source_url_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_step_required
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_invalid
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_time_total_too_short
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_unit_needs_amount

/**
 * What's wrong with a field the server rejected, in the app's language
 * (RC-68). A code this version of the app doesn't know, or none, shows the
 * server's own text.
 */
@Composable
internal fun FieldError.text(): String = when (code?.let(FieldErrorCode::fromName)) {
    null,
    // Not about a recipe: the Account screen has their text (RC-129).
    FieldErrorCode.DISPLAY_NAME_REQUIRED,
    FieldErrorCode.DISPLAY_NAME_TOO_LONG,
    FieldErrorCode.INVALID_DISPLAY_NAME,
    -> message
    FieldErrorCode.TITLE_REQUIRED, FieldErrorCode.SERVINGS_REQUIRED -> stringResource(Res.string.new_recipe_required)
    FieldErrorCode.INGREDIENT_REQUIRED -> stringResource(Res.string.new_recipe_ingredient_required)
    FieldErrorCode.STEP_REQUIRED -> stringResource(Res.string.new_recipe_step_required)
    FieldErrorCode.STEP_EMPTY,
    FieldErrorCode.YIELD_EMPTY,
    FieldErrorCode.EQUIPMENT_EMPTY,
    FieldErrorCode.TAG_EMPTY,
    -> stringResource(Res.string.new_recipe_error_blank)
    FieldErrorCode.INVALID_SERVINGS -> stringResource(Res.string.new_recipe_servings_not_a_number)
    FieldErrorCode.INVALID_TIME -> stringResource(Res.string.new_recipe_time_invalid)
    FieldErrorCode.TOTAL_TIME_TOO_SHORT -> stringResource(Res.string.new_recipe_time_total_too_short)
    FieldErrorCode.INVALID_LANGUAGE -> stringResource(Res.string.new_recipe_error_language)
    FieldErrorCode.SOURCE_EMPTY -> stringResource(Res.string.new_recipe_error_source_empty)
    FieldErrorCode.INVALID_SOURCE_URL -> stringResource(Res.string.new_recipe_source_url_invalid)
    FieldErrorCode.INGREDIENT_NAME_REQUIRED -> stringResource(Res.string.new_recipe_ingredient_name_required)
    FieldErrorCode.INVALID_QUANTITY -> stringResource(Res.string.new_recipe_amount_invalid, LocalNumberFormat.current.format(1.5))
    FieldErrorCode.INVALID_UNIT -> stringResource(Res.string.new_recipe_error_unit)
    FieldErrorCode.UNIT_NEEDS_QUANTITY -> stringResource(Res.string.new_recipe_unit_needs_amount)
    FieldErrorCode.LINKED_RECIPE_ID_EMPTY, FieldErrorCode.LINKED_RECIPE_MISSING -> stringResource(Res.string.new_recipe_error_link_missing)
    FieldErrorCode.LINKED_RECIPE_GOING_AWAY -> stringResource(Res.string.new_recipe_error_link_going_away)
    FieldErrorCode.LINK_LOOP -> stringResource(Res.string.new_recipe_error_link_loop)
    FieldErrorCode.INVALID_LINKED_VERSION -> stringResource(Res.string.new_recipe_error_linked_version)
    FieldErrorCode.INVALID_ALLERGEN -> stringResource(Res.string.new_recipe_error_allergen)
    FieldErrorCode.INVALID_DIETARY_LABEL -> stringResource(Res.string.new_recipe_error_dietary_label)
    FieldErrorCode.RELATED_TO_ITSELF -> stringResource(Res.string.new_recipe_error_related_to_itself)
    FieldErrorCode.RELATED_TWICE -> stringResource(Res.string.new_recipe_error_related_twice)
}
