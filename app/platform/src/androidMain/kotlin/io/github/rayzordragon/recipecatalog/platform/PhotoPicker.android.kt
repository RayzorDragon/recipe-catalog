package io.github.rayzordragon.recipecatalog.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

@Composable
actual fun rememberPhotoPicker(
    maxPhotos: Int,
    onPhotos: (List<PickedPhoto>) -> Unit,
    onCameraBlocked: () -> Unit,
): PhotoPicker {
    // The application's: a picked photo is read after a turned phone has replaced the activity.
    val context = LocalContext.current.applicationContext
    fun picked(uri: Uri) = PickedPhoto { readPhotoAsJpeg(context, uri) }

    // The contract for several refuses a limit of one.
    val chooseOne = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) onPhotos(listOf(picked(uri))) }
    val chooseSeveral = rememberLauncherForActivityResult(
        remember(maxPhotos) { PickMultipleVisualMedia(maxPhotos.coerceAtLeast(2)) },
    ) { uris -> if (uris.isNotEmpty()) onPhotos(uris.map(::picked)) }

    // Saved, because Android may close the app while the camera is open. The photo then still arrives here.
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken ->
        val file = cameraFile?.let(::File)
        cameraFile = null
        when {
            file == null -> Unit
            taken -> onPhotos(listOf(PickedPhoto { readPhotoAsJpeg(context, Uri.fromFile(file)).also { file.delete() } }))
            else -> file.delete()
        }
    }

    return object : PhotoPicker {
        override val hasCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

        override fun choosePhotos() {
            val photosOnly = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
            if (maxPhotos > 1) chooseSeveral.launch(photosOnly) else chooseOne.launch(photosOnly)
        }

        override fun takePhoto() {
            val file = newCameraFile(context)
            cameraFile = file.path
            try {
                // The camera app takes the photo, so this app needs no camera permission.
                camera.launch(cameraFileUri(context, file))
            } catch (_: ActivityNotFoundException) {
                onCameraBlocked()
            } catch (_: SecurityException) {
                onCameraBlocked()
            }
        }
    }
}

/** [file] as an address the camera app may write to, through the provider in the app's manifest. */
private fun cameraFileUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.photos", file)

/** An empty spot for the camera app, in the folder that `camera_photo_paths.xml` shares. Clears out what earlier ones left. */
private fun newCameraFile(context: Context): File {
    val folder = context.cacheDir.resolve("camera")
    folder.deleteRecursively()
    folder.mkdirs()
    return folder.resolve("${UUID.randomUUID()}.jpg")
}
