package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.pluralCount
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeSource
import io.github.rayzordragon.recipecatalog.designsystem.BackButton
import io.github.rayzordragon.recipecatalog.designsystem.LoadingState
import io.github.rayzordragon.recipecatalog.designsystem.languageText
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.LocalNumberFormat
import io.github.rayzordragon.recipecatalog.totalTimeMinutes
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ic_edit
import recipecatalog.app.feature.recipes.generated.resources.ic_share
import recipecatalog.app.feature.recipes.generated.resources.ingredient_linked_spoken
import recipecatalog.app.feature.recipes.generated.resources.list_bullet_item
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_edit
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_loading
import recipecatalog.app.feature.recipes.generated.resources.recipe_detail_share
import recipecatalog.app.feature.recipes.generated.resources.recipe_equipment_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_ingredients_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_language
import recipecatalog.app.feature.recipes.generated.resources.recipe_languages_pair
import recipecatalog.app.feature.recipes.generated.resources.recipe_languages_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_languages_spoken_pair
import recipecatalog.app.feature.recipes.generated.resources.recipe_notes_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_owner_name
import recipecatalog.app.feature.recipes.generated.resources.recipe_related_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_serves
import recipecatalog.app.feature.recipes.generated.resources.recipe_serves_and_yield
import recipecatalog.app.feature.recipes.generated.resources.recipe_source_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_steps_heading
import recipecatalog.app.feature.recipes.generated.resources.recipe_used_in_heading
import recipecatalog.app.feature.recipes.generated.resources.source_by_author
import recipecatalog.app.feature.recipes.generated.resources.source_name_by_author
import recipecatalog.app.feature.recipes.generated.resources.step_number

/**
 * One recipe, or a loading indicator, or why it couldn't be loaded. A recipe
 * that no longer exists offers no retry; other errors do. Back is always there.
 * [onOpenRecipe] opens another recipe: one an ingredient is made from, one
 * that uses this recipe (RC-30), or a related one (RC-117); [onOpenVersion]
 * does so at the version an ingredient stays on, or an older one of this recipe (RC-120). [onScale] picks the batch size (RC-26).
 * [onEdit] opens the form; its button shows only when [Recipe.canEdit] (RC-46).
 * [onShare] opens the share sheet with a link to it; its button shows for the latest version (RC-44).
 * [translation] is for reading it in one's own language (RC-76), and [copy]
 * for making one's own copy of someone else's recipe (RC-43). [onSaveLinkedCopy]
 * does so for a linked recipe that's going away, on one's own recipe (RC-40).
 * [removal] deletes one's own recipe, from a menu in the top bar, or keeps it after all (RC-54).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    uiState: RecipeDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenRecipe: (recipeId: String) -> Unit = {},
    onOpenVersion: (recipeId: String, version: Int) -> Unit = { _, _ -> },
    onScale: (RecipeScale) -> Unit = {},
    onEdit: () -> Unit = {},
    onShare: () -> Unit = {},
    translation: TranslationCallbacks = TranslationCallbacks(),
    copy: CopyCallbacks = CopyCallbacks(),
    onSaveLinkedCopy: (linkedId: String) -> Unit = {},
    removal: RemovalCallbacks = RemovalCallbacks(),
) {
    if (uiState is RecipeDetailUiState.Success && uiState.removal is RemovalState.Asking && uiState.recipe.canBeDeleted()) {
        DeleteDialog(uiState.recipe, uiState.shown.title, uiState.removal, removal)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { if (uiState is RecipeDetailUiState.Success) Text(uiState.shown.title) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (uiState is RecipeDetailUiState.Success && uiState.canBeShared) {
                        IconButton(onClick = onShare) {
                            Icon(painterResource(Res.drawable.ic_share), contentDescription = stringResource(Res.string.recipe_detail_share))
                        }
                    }
                    if (uiState is RecipeDetailUiState.Success && uiState.recipe.canEdit) {
                        IconButton(onClick = onEdit) {
                            Icon(painterResource(Res.drawable.ic_edit), contentDescription = stringResource(Res.string.recipe_detail_edit))
                        }
                    }
                    if (uiState is RecipeDetailUiState.Success && uiState.recipe.canBeDeleted()) RecipeMenu(onDelete = removal.onAsk)
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val halfHeight = maxHeight / 2
            when (uiState) {
                RecipeDetailUiState.Loading -> LoadingState(stringResource(Res.string.recipe_detail_loading))
                is RecipeDetailUiState.Error -> LoadError(uiState.error, LoadSubject.Recipe, onRetry)
                is RecipeDetailUiState.Success -> RecipeContent(uiState, maxPhotoHeight = halfHeight, onScale, onOpenRecipe, onOpenVersion, translation, copy, onSaveLinkedCopy, removal.onKeep)
            }
        }
    }
}

/**
 * The recipe's content: its photos, if any (RC-29), until when one's own recipe is there if it's being deleted (RC-54), a note when it's an older version (RC-120), the name its cook chose to
 * show, if any (RC-129), what it was copied from or the button to copy it (RC-43), the languages it can be
 * read in when there's more than one (RC-74), the way to read it in the reader's own (RC-76), how many it serves, how long it takes and the
 * language it's written in (by name, RC-108), its dietary labels and
 * allergens (RC-31), the special equipment it needs, its ingredient list and numbered steps, its text, and its
 * notes and source, its related recipes (RC-117) and the recipes that use it. Sections the recipe has no
 * content for are left out, not shown empty. Servings, yield and ingredient
 * amounts are shown at the state's scale; a recipe with no amounts to scale has no
 * batch size chips.
 */
@Composable
private fun RecipeContent(
    state: RecipeDetailUiState.Success,
    maxPhotoHeight: Dp,
    onScale: (RecipeScale) -> Unit,
    onOpenRecipe: (recipeId: String) -> Unit,
    onOpenVersion: (recipeId: String, version: Int) -> Unit,
    translation: TranslationCallbacks,
    copy: CopyCallbacks,
    onSaveLinkedCopy: (linkedId: String) -> Unit,
    onKeep: () -> Unit,
) {
    val recipe = state.shown
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (recipe.images.isNotEmpty()) {
            PhotoGallery(recipe.images, recipe.title, maxPhotoHeight, Modifier.padding(bottom = MaterialTheme.spacing.small))
        }
        RecipeText(state, onScale, onOpenRecipe, onOpenVersion, translation, copy, onSaveLinkedCopy, onKeep)
    }
}

/** Everything in [RecipeContent] but the photos, which reach the screen's edges. */
@Composable
private fun RecipeText(
    state: RecipeDetailUiState.Success,
    onScale: (RecipeScale) -> Unit,
    onOpenRecipe: (recipeId: String) -> Unit,
    onOpenVersion: (recipeId: String, version: Int) -> Unit,
    translation: TranslationCallbacks,
    copy: CopyCallbacks,
    onSaveLinkedCopy: (linkedId: String) -> Unit,
    onKeep: () -> Unit,
) {
    val recipe = state.shown
    val language = state.shownLanguage
    val scale = state.scale
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
    ) {
        val removalDate = recipe.removalDate
        if (recipe.canEdit && removalDate != null) {
            RemovalNote(removalDate, state.removal, onKeep)
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (recipe.newerVersion != null) {
            OlderVersionNote(recipe.version, onOpenNewest = { onOpenRecipe(recipe.id) })
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        val ownerName = recipe.ownerName
        if (!ownerName.isNullOrBlank()) {
            Text(
                stringResource(Res.string.recipe_owner_name, ownerName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        recipe.adaptedFrom?.let {
            AdaptedFromCredit(it, onOpenRecipe)
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (recipe.canBeCopied()) {
            CopyBar(state.copy, copy)
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        if (state.availableLanguages.size > 1) {
            LanguagesBadge(state.availableLanguages)
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        state.translation?.let {
            TranslationBar(it, translation)
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
        }
        val servings = recipe.servings?.let { scaleQuantity(it.toDouble(), unit = null, scale) }
        val yieldLabel = scaleYield(recipe, scale, LocalNumberFormat.current)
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
        if (recipe.hasAllergenInfo()) {
            AllergenInfo(recipe)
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
                val linkedVersion = ingredient.recipeVersion
                IngredientRow(
                    ingredient.copy(quantity = ingredient.quantity?.let { scaleQuantity(it, ingredient.unit, scale) }),
                    Modifier.padding(vertical = MaterialTheme.spacing.extraSmall),
                    onOpenRecipe = linkedId?.let { { if (linkedVersion == null) onOpenRecipe(it) else onOpenVersion(it, linkedVersion) } },
                )
                if (linkedId != null) {
                    IngredientVersion(ingredient, onOpenNewest = { onOpenRecipe(linkedId) })
                    LinkedRemoval(ingredient, state.linkedCopy, onSaveCopy = { onSaveLinkedCopy(linkedId) }.takeIf { recipe.canEdit })
                }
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
        if (recipe.relatedRecipes.isNotEmpty()) {
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
            SectionHeading(stringResource(Res.string.recipe_related_heading))
            recipe.relatedRecipes.forEach { related ->
                val spoken = stringResource(Res.string.ingredient_linked_spoken, related.title)
                RecipeLink(related.title, onClick = { onOpenRecipe(related.id) }, Modifier.semantics { contentDescription = spoken })
            }
        }
        if (recipe.usedIn.isNotEmpty()) {
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
            SectionHeading(stringResource(Res.string.recipe_used_in_heading))
            recipe.usedIn.forEach { user ->
                RecipeLink(user.title, onClick = { onOpenRecipe(user.id) })
            }
        }
        if (recipe.olderVersions.isNotEmpty()) {
            Spacer(Modifier.height(MaterialTheme.spacing.medium))
            OlderVersionsButton(recipe.olderVersions, onOpenVersion = { onOpenVersion(recipe.id, it) })
        }
    }
}

/**
 * "English · Español": the languages the recipe can be read in, each by its
 * own name, never its code (RC-74). Joined two at a time, so a language can
 * write its lists its own way.
 */
@Composable
private fun LanguagesBadge(languages: List<LanguageLabel>) {
    var text = languages.first().name
    var names = text
    languages.drop(1).forEach {
        text = stringResource(Res.string.recipe_languages_pair, text, it.name)
        names = stringResource(Res.string.recipe_languages_spoken_pair, names, it.name)
    }
    val spoken = stringResource(Res.string.recipe_languages_spoken, names)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text,
            modifier = Modifier.padding(MaterialTheme.spacing.small).semantics { contentDescription = spoken },
            style = MaterialTheme.typography.labelLarge,
        )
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
        pluralStringResource(Res.plurals.recipe_serves, pluralCount(it), quantityText(it, unit = null, spoken))
    }
    val made = yieldLabel?.takeIf { it.isNotBlank() }
    return when {
        serves != null && made != null -> stringResource(Res.string.recipe_serves_and_yield, serves, made)
        else -> serves ?: made
    }
}
