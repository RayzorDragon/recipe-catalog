package io.github.rayzordragon.recipecatalog.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithData
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIRectFill

private const val JPEG_QUALITY = 0.85

/** The photo in [file], in any format iOS reads, as [PickedPhoto.toJpeg] describes it. */
internal suspend fun photoAsJpeg(file: NSData): ByteArray? = withContext(Dispatchers.Default) {
    smallerPhoto(file)?.toJpeg()
}

/** The same for a photo straight from the camera. */
internal suspend fun photoAsJpeg(photo: UIImage): ByteArray? = withContext(Dispatchers.Default) { photo.toJpeg() }

/** Reads [file] upright and at the size that's kept, without ever holding a 48-megapixel photo in memory. */
@OptIn(ExperimentalForeignApi::class)
@Suppress("UNCHECKED_CAST")
private fun smallerPhoto(file: NSData): UIImage? {
    val data = CFBridgingRetain(file) as CFDataRef?
    val source = CGImageSourceCreateWithData(data, null)
    CFRelease(data)
    if (source == null) return null
    val options = CFBridgingRetain(
        mapOf<Any?, Any?>(
            key(kCGImageSourceCreateThumbnailFromImageAlways) to true,
            key(kCGImageSourceCreateThumbnailWithTransform) to true,
            key(kCGImageSourceThumbnailMaxPixelSize) to UPLOADED_PHOTO_SIDE,
        ),
    ) as CFDictionaryRef?
    val picture = CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
    CFRelease(options)
    CFRelease(source)
    if (picture == null) return null
    return UIImage.imageWithCGImage(picture).also { CGImageRelease(picture) }
}

@OptIn(ExperimentalForeignApi::class)
private fun key(name: CFStringRef?): Any? = CFBridgingRelease(CFRetain(name))

/** Draws the photo anew, upright. JPEG has no transparency, so see-through parts turn white, as on the server. */
@OptIn(ExperimentalForeignApi::class)
private fun UIImage.toJpeg(): ByteArray? {
    val (width, height) = size.useContents { width * scale to height * scale }
    if (width < 1 || height < 1) return null
    val smaller = (UPLOADED_PHOTO_SIDE / maxOf(width, height)).coerceAtMost(1.0)
    val format = UIGraphicsImageRendererFormat().apply {
        // One point is one pixel, rather than the screen's two or three.
        scale = 1.0
        opaque = true
    }
    val area = CGRectMake(0.0, 0.0, width * smaller, height * smaller)
    val jpeg = UIGraphicsImageRenderer(CGSizeMake(width * smaller, height * smaller), format)
        .JPEGDataWithCompressionQuality(JPEG_QUALITY) {
            UIColor.whiteColor.setFill()
            UIRectFill(area)
            drawInRect(area)
        }
    return jpeg.bytes?.readBytes(jpeg.length.toInt())
}
