package io.github.rayzordragon.recipecatalog.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.test.runTest
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIRectFill
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalForeignApi::class)
class PhotoToJpegTest {

    private fun photo(width: Int, height: Int): UIImage {
        val format = UIGraphicsImageRendererFormat().apply { scale = 1.0 }
        return UIGraphicsImageRenderer(CGSizeMake(width.toDouble(), height.toDouble()), format).imageWithActions {
            UIColor.redColor.setFill()
            UIRectFill(CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()))
        }
    }

    /** Width and height in pixels, once it's clear that it's a JPEG. */
    private fun sizeOf(jpeg: ByteArray?): Pair<Int, Int> {
        val bytes = assertNotNull(jpeg)
        assertEquals(listOf(0xFF, 0xD8), bytes.take(2).map { it.toInt() and 0xFF })
        return assertNotNull(UIImage.imageWithData(bytes.toData())).size.useContents { width.roundToInt() to height.roundToInt() }
    }

    private fun ByteArray.toData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

    @Test
    fun photoAsJpeg_largePngFile_shrinksItToTheUploadedSize() = runTest {
        val file = assertNotNull(UIImagePNGRepresentation(photo(3000, 1500)))

        val jpeg = photoAsJpeg(file)

        assertEquals(2048 to 1024, sizeOf(jpeg))
    }

    @Test
    fun photoAsJpeg_smallCameraPhoto_keepsItsSize() = runTest {
        val jpeg = photoAsJpeg(photo(300, 400))

        assertEquals(300 to 400, sizeOf(jpeg))
    }

    @Test
    fun photoAsJpeg_notAPhoto_returnsNull() = runTest {
        val jpeg = photoAsJpeg("not a photo".encodeToByteArray().toData())

        assertNull(jpeg)
    }
}
