package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.data.RecipePhoto
import io.github.rayzordragon.recipecatalog.designsystem.InitialsTile
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.recipe_photo_position
import recipecatalog.app.feature.recipes.generated.resources.recipe_photo_position_spoken

/** Photos are shown 4 wide by 3 high, the shape phones take them in, and cropped to it. */
private const val PHOTO_HEIGHT_TO_WIDTH = 3f / 4f

/**
 * A recipe's cover in the list, as a small tile (RC-29). Without one, while it
 * loads and when it can't load, the tile shows the title's initials, so rows
 * never change size. Screen readers hear the cook's description, if there is
 * one; the title is in the row already.
 */
@Composable
internal fun RecipeThumbnail(recipe: Recipe) {
    val cover = recipe.images.firstOrNull()
    InitialsTile(titleInitials(recipe.title)) {
        if (cover != null) {
            AsyncImage(
                RecipePhoto(cover.id, thumbnail = true),
                contentDescription = cover.altText,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/**
 * A recipe's photos, cover first, at the top of its screen (RC-29): swipe
 * sideways for the rest, with a "1 of 4" counter when there's more than one.
 * The space is taken before the photos load, so nothing below moves. It's never
 * higher than [maxHeight], so a phone on its side still shows some of the recipe.
 */
@Composable
internal fun PhotoGallery(images: List<RecipeImage>, title: String, maxHeight: Dp, modifier: Modifier = Modifier) {
    val pager = rememberPagerState { images.size }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(minOf(maxWidth * PHOTO_HEIGHT_TO_WIDTH, maxHeight))) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { images[it].id }) { page ->
                val image = images[page]
                AsyncImage(
                    RecipePhoto(image.id, thumbnail = false),
                    contentDescription = image.altText ?: title,
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop,
                )
            }
            if (images.size > 1) {
                PhotoCounter(pager.currentPage + 1, images.size, Modifier.align(Alignment.BottomEnd).padding(MaterialTheme.spacing.small))
            }
        }
    }
}

@Composable
private fun PhotoCounter(position: Int, count: Int, modifier: Modifier) {
    val spoken = stringResource(Res.string.recipe_photo_position_spoken, position.toString(), count.toString())
    // On a surface of its own, so it can be read on top of any photo.
    Surface(modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface) {
        Text(
            stringResource(Res.string.recipe_photo_position, position.toString(), count.toString()),
            Modifier
                .padding(horizontal = MaterialTheme.spacing.small, vertical = MaterialTheme.spacing.extraSmall)
                .semantics { contentDescription = spoken },
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/**
 * The first letter or digit of each word of [title], at most two: "R" for Rice,
 * "PC" for Potato Casserole. Words without any, like the "&" in "Mac & Cheese"
 * ("MC"), don't count.
 */
internal fun titleInitials(title: String): String =
    title.split(' ')
        .mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
        .take(2)
        .joinToString("") { it.uppercaseChar().toString() }
