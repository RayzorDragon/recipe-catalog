package io.github.rayzordragon.recipecatalog.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSData
import platform.Foundation.NSItemProvider
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIImage
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

@Composable
actual fun rememberPhotoPicker(
    maxPhotos: Int,
    onPhotos: (List<PickedPhoto>) -> Unit,
    onCameraBlocked: () -> Unit,
): PhotoPicker {
    val screen = LocalUIViewController.current
    val max by rememberUpdatedState(maxPhotos)
    val photos by rememberUpdatedState(onPhotos)
    val blocked by rememberUpdatedState(onCameraBlocked)
    return remember(screen) { IosPhotoPicker(screen, { max }, { photos(it) }, { blocked() }) }
}

private class IosPhotoPicker(
    private val screen: UIViewController,
    private val maxPhotos: () -> Int,
    private val onPhotos: (List<PickedPhoto>) -> Unit,
    private val onCameraBlocked: () -> Unit,
) : PhotoPicker {

    // UIKit doesn't hold on to its delegates, so this object does.
    private val pickerDelegate = PickerDelegate(onPhotos)
    private val cameraDelegate = CameraDelegate { onPhotos(listOf(it)) }

    override val hasCamera: Boolean = UIImagePickerController.isSourceTypeAvailable(CAMERA)

    override fun choosePhotos() {
        val configuration = PHPickerConfiguration().apply {
            filter = PHPickerFilter.imagesFilter
            selectionLimit = maxPhotos().coerceAtLeast(1).toLong()
        }
        val picker = PHPickerViewController(configuration)
        picker.delegate = pickerDelegate
        screen.presentViewController(picker, animated = true, completion = null)
    }

    /** Asks for the camera the first time. Without permission iOS would only show a black picture. */
    override fun takePhoto() {
        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> openCamera()
            AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { allowed ->
                dispatch_async(dispatch_get_main_queue()) { if (allowed) openCamera() else onCameraBlocked() }
            }
            else -> onCameraBlocked()
        }
    }

    private fun openCamera() {
        val camera = UIImagePickerController()
        camera.sourceType = CAMERA
        camera.delegate = cameraDelegate
        screen.presentViewController(camera, animated = true, completion = null)
    }

    private companion object {
        val CAMERA = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
    }
}

private class PickerDelegate(private val onPhotos: (List<PickedPhoto>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val photos = didFinishPicking.filterIsInstance<PHPickerResult>().map { result ->
            PickedPhoto { result.itemProvider.imageData()?.let { photoAsJpeg(it) } }
        }
        if (photos.isNotEmpty()) onPhotos(photos)
    }
}

private class CameraDelegate(private val onPhoto: (PickedPhoto) -> Unit) :
    NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {

    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val photo = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage ?: return
        onPhoto(PickedPhoto { photoAsJpeg(photo) })
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
    }
}

/** The photo's file as it is in the library; one that's only in iCloud is downloaded first. */
private suspend fun NSItemProvider.imageData(): NSData? = suspendCancellableCoroutine { continuation ->
    val progress = loadDataRepresentationForTypeIdentifier("public.image") { data, _ -> continuation.resume(data) }
    continuation.invokeOnCancellation { progress.cancel() }
}
