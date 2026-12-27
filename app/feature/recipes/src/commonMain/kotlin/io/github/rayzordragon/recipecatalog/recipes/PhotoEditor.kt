package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import coil3.compose.AsyncImage
import io.github.rayzordragon.recipecatalog.MAX_RECIPE_IMAGES
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DraftPhoto
import io.github.rayzordragon.recipecatalog.data.RecipePhoto
import io.github.rayzordragon.recipecatalog.designsystem.InitialsTile
import io.github.rayzordragon.recipecatalog.designsystem.PictureFieldRow
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ic_delete
import recipecatalog.app.feature.recipes.generated.resources.ic_drag_handle
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_down
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_up
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_add
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_camera_blocked
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_choose
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_cover
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_error_failed
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_error_network
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_full
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_make_cover
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_make_cover_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_preparing
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_retry
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_retry_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_take
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_text
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_text_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_unreadable
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_uploading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photos_heading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photos_hint
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photos_left
import sh.calvin.reorderable.ReorderableColumn

/** What the photo rows report. Keys are [PhotoDraft.key]s. */
class PhotoEditorCallbacks(
    val onChoose: () -> Unit = {},
    val onTake: () -> Unit = {},
    val onTextChange: (key: Long, text: String) -> Unit = { _, _ -> },
    val onRemove: (key: Long) -> Unit = {},
    val onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    val onMakeCover: (key: Long) -> Unit = {},
    val onRetry: (key: Long) -> Unit = {},
)

/**
 * The heading above the photos. With [photosLeft], after a save that stored
 * the recipe without all its photos, it says so and scrolls into view: Save
 * works from anywhere in the form, and nothing else shows that it's not done.
 */
@Composable
fun PhotosHeading(photosLeft: Boolean) {
    val view = remember { BringIntoViewRequester() }
    Column(Modifier.bringIntoViewRequester(view)) {
        SectionHeading(Res.string.new_recipe_photos_heading)
        if (photosLeft) ErrorText(stringResource(Res.string.new_recipe_photos_left))
    }
    LaunchedEffect(photosLeft) { if (photosLeft) view.bringIntoView() }
}

/**
 * The photos of the recipe form (RC-50): a row for each with its picture, a
 * description for people who can't see it, and a button to remove it. The
 * first is the cover; the others have a button to become it. Rows move by
 * dragging their handle, or by a screen reader's actions on the description.
 * A photo that couldn't be uploaded says so and offers to try again. Below
 * them a button adds photos, from the phone or with the camera ([hasCamera]).
 * While the form is saving the rows only show how far it is.
 */
@Composable
fun PhotoEditor(uiState: RecipeFormUiState, hasCamera: Boolean, callbacks: PhotoEditorCallbacks) {
    val photos = uiState.photos
    val enabled = !uiState.saving
    if (photos.isNotEmpty()) {
        Text(stringResource(Res.string.new_recipe_photos_hint), style = MaterialTheme.typography.bodyMedium)
        ReorderableColumn(
            list = photos,
            onSettle = callbacks.onMove,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
        ) { index, photo, isDragging ->
            key(photo.key) {
                ReorderableItem {
                    val background = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
                    Row(Modifier.background(background), verticalAlignment = Alignment.Top) {
                        // Screen readers move rows with the actions on the description instead.
                        Box(
                            Modifier.minimumInteractiveComponentSize().draggableHandle(enabled = enabled).clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(Res.drawable.ic_drag_handle), contentDescription = null)
                        }
                        Column(Modifier.weight(1f)) {
                            PhotoFields(photo, index, photos.size, enabled, callbacks)
                            PhotoStatus(photo, index, uiState.photoUploads[photo.key], enabled, callbacks)
                        }
                    }
                }
            }
        }
    }
    if (uiState.preparingPhotos > 0) StatusText(stringResource(Res.string.new_recipe_photo_preparing))
    when (uiState.photoProblem) {
        PhotoProblem.Unreadable -> ErrorText(stringResource(Res.string.new_recipe_photo_unreadable))
        PhotoProblem.CameraBlocked -> ErrorText(stringResource(Res.string.new_recipe_photo_camera_blocked))
        null -> Unit
    }
    if (photos.size >= MAX_RECIPE_IMAGES) {
        StatusText(pluralStringResource(Res.plurals.new_recipe_photo_full, MAX_RECIPE_IMAGES, MAX_RECIPE_IMAGES.toString()))
    } else {
        AddPhotoButton(enabled = enabled && uiState.photoRoom > 0, hasCamera, callbacks)
    }
}

@Composable
private fun PhotoFields(photo: PhotoDraft, index: Int, count: Int, enabled: Boolean, callbacks: PhotoEditorCallbacks) {
    val number = (index + 1).toString()
    val label = stringResource(Res.string.new_recipe_photo_text)
    val spoken = stringResource(Res.string.new_recipe_photo_text_spoken, number)
    val moveUp = stringResource(Res.string.new_recipe_move_up)
    val moveDown = stringResource(Res.string.new_recipe_move_down)
    PictureFieldRow(
        label = label,
        picture = {
            InitialsTile("") {
                AsyncImage(
                    photo.imageId?.let { RecipePhoto(it, thumbnail = true) } ?: DraftPhoto(photo.file.orEmpty()),
                    // The description is in the field next to it.
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        },
        button = {
            IconButton(onClick = { callbacks.onRemove(photo.key) }, enabled = enabled) {
                Icon(painterResource(Res.drawable.ic_delete), contentDescription = stringResource(Res.string.new_recipe_photo_remove, number))
            }
        },
    ) { fieldModifier ->
        OutlinedTextField(
            value = photo.altText,
            onValueChange = { callbacks.onTextChange(photo.key, it) },
            enabled = enabled,
            label = { SpokenLabel(label, spoken) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = fieldModifier.semantics {
                if (!enabled) return@semantics
                customActions = buildList {
                    if (index > 0) add(CustomAccessibilityAction(moveUp) { callbacks.onMove(index, index - 1); true })
                    if (index < count - 1) add(CustomAccessibilityAction(moveDown) { callbacks.onMove(index, index + 1); true })
                }
            },
        )
    }
}

/** Under a photo: how its upload goes, whether it's the cover, and what can be done about either. */
@Composable
private fun PhotoStatus(photo: PhotoDraft, index: Int, upload: PhotoUpload?, enabled: Boolean, callbacks: PhotoEditorCallbacks) {
    val number = (index + 1).toString()
    when (upload) {
        PhotoUpload.Running -> StatusText(stringResource(Res.string.new_recipe_photo_uploading))
        is PhotoUpload.Failed -> {
            val network = upload.error == DataError.Network
            ErrorText(stringResource(if (network) Res.string.new_recipe_photo_error_network else Res.string.new_recipe_photo_error_failed))
            val spoken = stringResource(Res.string.new_recipe_photo_retry_spoken, number)
            TextButton(onClick = { callbacks.onRetry(photo.key) }, enabled = enabled) {
                Text(stringResource(Res.string.new_recipe_photo_retry), Modifier.semantics { contentDescription = spoken })
            }
        }
        null -> Unit
    }
    if (index == 0) {
        Text(
            stringResource(Res.string.new_recipe_photo_cover),
            Modifier.padding(vertical = MaterialTheme.spacing.small),
            style = MaterialTheme.typography.labelLarge,
        )
    } else {
        val spoken = stringResource(Res.string.new_recipe_photo_make_cover_spoken, number)
        TextButton(onClick = { callbacks.onMakeCover(photo.key) }, enabled = enabled) {
            Text(stringResource(Res.string.new_recipe_photo_make_cover), Modifier.semantics { contentDescription = spoken })
        }
    }
}

/** Something that's going on or worth knowing, said by screen readers when it appears. */
@Composable
private fun StatusText(text: String) {
    Text(
        text,
        Modifier.padding(vertical = MaterialTheme.spacing.small).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** Opens a menu with the phone's photos and the camera, or the photos right away on a device without one. */
@Composable
private fun AddPhotoButton(enabled: Boolean, hasCamera: Boolean, callbacks: PhotoEditorCallbacks) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        AddRowButton(Res.string.new_recipe_photo_add, onClick = { if (hasCamera) menuOpen = true else callbacks.onChoose() }, enabled)
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.new_recipe_photo_choose)) },
                onClick = {
                    menuOpen = false
                    callbacks.onChoose()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.new_recipe_photo_take)) },
                onClick = {
                    menuOpen = false
                    callbacks.onTake()
                },
            )
        }
    }
}
