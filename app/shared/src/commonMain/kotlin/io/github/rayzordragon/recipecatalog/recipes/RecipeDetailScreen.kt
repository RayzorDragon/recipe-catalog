package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import io.github.rayzordragon.recipecatalog.data.DataError
import recipecatalog.app.shared.generated.resources.recipe_detail_edit
import recipecatalog.app.shared.generated.resources.recipe_detail_error
import recipecatalog.app.shared.generated.resources.recipe_detail_not_found
import recipecatalog.app.shared.generated.resources.error_too_many_requests
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.designsystem.languageText
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.totalTimeMinutes
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.ic_arrow_back
import recipecatalog.app.shared.generated.resources.ic_edit
import recipecatalog.app.shared.generated.resources.list_bullet_item
import recipecatalog.app.shared.generated.resources.navigate_back
import recipecatalog.app.shared.generated.resources.recipe_equipment_heading
import recipecatalog.app.shared.generated.resources.recipe_ingredients_heading
import recipecatalog.app.shared.generated.resources.recipe_notes_heading
import recipecatalog.app.shared.generated.resources.recipe_serves
import recipecatalog.app.shared.generated.resources.recipe_serves_and_yield
import recipecatalog.app.shared.generated.resources.recipe_source_heading
import recipecatalog.app.shared.generated.resources.source_by_author
import recipecatalog.app.shared.generated.resources.source_name_by_author
import recipecatalog.app.shared.generated.resources.recipe_steps_heading
import recipecatalog.app.shared.generated.resources.recipe_used_in_heading
import recipecatalog.app.shared.generated.resources.step_number
import recipecatalog.app.shared.generated.resources.recipe_language

/**
 * One recipe, or a loading indicator, or why it couldn't be loaded. A recipe
 * that no longer exists offers no retry; other errors do. Back is always there.
 * [onOpenRecipe] opens another recipe: one an ingredient is made from, or one
 * that uses this recipe (RC-30). [onScale] picks the batch size (RC-26).
 * [onEdit] opens the form; its button shows only when [Recipe.canEdit] (RC-46).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    uiState: RecipeDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenRecipe: (recipeId: String) -> Unit = {},
    onScale: (RecipeScale) -> Unit = {},
    onEdit: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { if (uiState is RecipeDetailUiState.Success) Text(uiState.recipe.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(Res.drawable.ic_arrow_back),
                            contentDescription = stringResource(Res.string.navigate_back),
                        )
                    }
                },
                actions = {
                    if (uiState is RecipeDetailUiState.Success && uiState.recipe.canEdit) {
                        IconButton(onClick = onEdit) {
                            Icon(painterResource(Res.drawable.ic_edit), contentDescription = stringResource(Res.string.recipe_detail_edit))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (uiState) {
                RecipeDetailUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is RecipeDetailUiState.Error -> when (uiState.error) {
                    DataError.NotFound -> LoadError(Res.string.recipe_detail_not_found, onRetry = null, Modifier.align(Alignment.Center))
                    DataError.TooManyRequests -> LoadError(Res.string.error_too_many_requests, onRetry, Modifier.align(Alignment.Center))
                    else -> LoadError(Res.string.recipe_detail_error, onRetry, Modifier.align(Alignment.Center))
                }
                is RecipeDetailUiState.Success -> RecipeContent(uiState.recipe, uiState.language, uiState.scale, onScale, onOpenRecipe)
            }
        }
    }
}

/**
 * The recipe's content: how many it serves, how long it takes and the
 * [language] it's written in (by name, RC-108), the special
 * equipment it needs, its ingredient list and numbered steps, its text, and its
 * notes and source, and the recipes that use it. Sections the recipe has no
 * content for are left out, not shown empty. Servings, yield and ingredient
 * amounts are shown at [scale]; a recipe with no amounts to scale has no
 * batch size chips.
 */
@Composable
private fun RecipeContent(
    recipe: Recipe,
    language: LanguageLabel?,
    scale: RecipeScale,
    onScale: (RecipeScale) -> Unit,
    onOpenRecipe: (recipeId: String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
    ) {
        val servings = recipe.servings?.let { scaleQuantity(it.toDouble(), unit = null, scale) }
        val yieldLabel = scaleYield(recipe.yieldLabel, scale)
        val servingsLine = servingsLine(servings, yieldLabel, spoken = false)
        if (servingsLine != null) {
            val spokenLine = servingsLine(servings, yieldLabel, spoken = true).orEmpty()
            Text(
                servingsLine,
                modifier = Modifier.semantics { contentDescription = spokenLine },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (recipe.ingredients.any { it.quantity != null }) {
            RecipeScaleChips(scale, onScale)
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (recipe.totalTimeMinutes() != null) {
            RecipeTimesRow(recipe)
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (language != null) {
            val spoken = stringResource(Res.string.recipe_language, languageText(language, spoken = true))
            Text(
                stringResource(Res.string.recipe_language, languageText(language, spoken = false)),
                modifier = Modifier.semantics { contentDescription = spoken },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        val equipment = recipe.equipment.filter { it.isNotBlank() }
        if (equipment.isNotEmpty()) {
            SectionHeading(stringResource(Res.string.recipe_equipment_heading))
            equipment.forEach { item ->
                Text(
                    stringResource(Res.string.list_bullet_item, item),
                    modifier = Modifier.padding(vertical = MaterialTheme.spacing.extraSmall),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (recipe.ingredients.isNotEmpty()) {
            SectionHeading(stringResource(Res.string.recipe_ingredients_heading))
            recipe.ingredients.forEach { ingredient ->
                val linkedId = ingredient.recipeId
                IngredientRow(
                    ingredient.copy(quantity = ingredient.quantity?.let { scaleQuantity(it, ingredient.unit, scale) }),
                    Modifier.padding(vertical = MaterialTheme.spacing.extraSmall),
                    onOpenRecipe = linkedId?.let { { onOpenRecipe(it) } },
                )
            }
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (recipe.steps.isNotEmpty()) {
            SectionHeading(stringResource(Res.string.recipe_steps_heading))
            recipe.steps.forEachIndexed { index, step ->
                StepRow(number = index + 1, text = step, Modifier.padding(vertical = MaterialTheme.spacing.extraSmall))
            }
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        val notes = recipe.notes
        if (!notes.isNullOrBlank()) {
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
            SectionHeading(stringResource(Res.string.recipe_notes_heading))
            Text(notes, style = MaterialTheme.typography.bodyLarge)
        }
        val source = recipe.source
        val credit = source?.creditText()
        if (source != null && (credit != null || !source.url.isNullOrBlank())) {
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
            SectionHeading(stringResource(Res.string.recipe_source_heading))
            SourceCredit(credit, source.url)
        }
        if (recipe.usedIn.isNotEmpty()) {
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
            SectionHeading(stringResource(Res.string.recipe_used_in_heading))
            recipe.usedIn.forEach { user ->
                RecipeLink(user.title, onClick = { onOpenRecipe(user.id) })
            }
        }
    }
}

/**
 * "1." and the step's text, wrapped beside the number so the number column
 * stays clear at any text size. Screen readers read the row as one item.
 */
@Composable
private fun StepRow(number: Int, text: String, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) {}) {
        Text(stringResource(Res.string.step_number, number), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(MaterialTheme.spacing.small))
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(text, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

/** "Name, by Author", "Name" or "By Author"; null when the source names neither. */
@Composable
private fun RecipeSource.creditText(): String? {
    val name = name?.takeIf { it.isNotBlank() }
    val author = author?.takeIf { it.isNotBlank() }
    return when {
        name != null && author != null -> stringResource(Res.string.source_name_by_author, name, author)
        name != null -> name
        author != null -> stringResource(Res.string.source_by_author, author)
        else -> null
    }
}

/**
 * The credit line. With a [url] the whole line is a link that opens in the
 * browser (through the platform's UriHandler); without a credit the address
 * itself is the link text.
 */
@Composable
private fun SourceCredit(credit: String?, url: String?) {
    val style = MaterialTheme.typography.bodyLarge
    if (url.isNullOrBlank()) {
        Text(credit.orEmpty(), style = style)
        return
    }
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    val text = buildAnnotatedString {
        withLink(LinkAnnotation.Url(url, linkStyles)) { append(credit ?: url) }
    }
    Text(text, style = style)
}

/**
 * "Serves 4", "Serves 8 · 1 pie" or just the yield; null when the recipe has
 * neither. Halved servings can have a fraction ("Serves 1 ½"), which the
 * [spoken] version says in words.
 */
@Composable
private fun servingsLine(servings: Double?, yieldLabel: String?, spoken: Boolean): String? {
    val serves = servings?.let {
        val count = if (it == 1.0) 1 else 2
        pluralStringResource(Res.plurals.recipe_serves, count, quantityText(it, unit = null, spoken))
    }
    val made = yieldLabel?.takeIf { it.isNotBlank() }
    return when {
        serves != null && made != null -> stringResource(Res.string.recipe_serves_and_yield, serves, made)
        else -> serves ?: made
    }
}
