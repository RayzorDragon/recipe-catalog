package io.github.rayzordragon.recipecatalog.platform

import androidx.compose.runtime.Composable

/** The longest side of a photo the app uploads, in pixels. The server keeps none larger. */
const val UPLOADED_PHOTO_SIDE = 2048

/**
 * A photo the user picked or took (RC-50), not read yet: that takes a moment,
 * so a ViewModel does it, which outlives a turned phone.
 */
fun interface PickedPhoto {
    /**
     * The photo as an upright JPEG, at most [UPLOADED_PHOTO_SIDE] pixels on its
     * long side, whatever format it was in (HEIC on iPhones). It's drawn anew,
     * so where it was taken and other details stay on the phone. Null when it
     * can't be read. Works once: a photo from the camera is gone afterwards.
     */
    suspend fun toJpeg(): ByteArray?
}

/**
 * The phone's own photo picker and camera (ADR 1, tier 1). The picker needs no
 * permission: the app only sees the photos that were picked.
 */
interface PhotoPicker {
    /** False on a device without a camera. */
    val hasCamera: Boolean

    /** Opens the photo picker. */
    fun choosePhotos()

    /** Opens the camera, for one photo. */
    fun takePhoto()
}

/**
 * A [PhotoPicker] for the current screen.
 *
 * @param maxPhotos how many can be picked at once. Some old phones' pickers
 *   ignore it, so [onPhotos] may get more.
 * @param onPhotos gets what was picked, in order, or the one photo that was
 *   taken. Isn't called when the user cancels.
 * @param onCameraBlocked called instead of opening the camera when it can't be
 *   used, such as when the user has denied the app the camera.
 */
@Composable
expect fun rememberPhotoPicker(
    maxPhotos: Int,
    onPhotos: (List<PickedPhoto>) -> Unit,
    onCameraBlocked: () -> Unit,
): PhotoPicker
