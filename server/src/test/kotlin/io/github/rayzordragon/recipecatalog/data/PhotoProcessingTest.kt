package io.github.rayzordragon.recipecatalog.data

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.Metadata
import com.drew.metadata.exif.ExifDirectoryBase
import com.drew.metadata.exif.GpsDirectory
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.*

class PhotoProcessingTest {

    private fun processed(file: ByteArray): ProcessedPhoto =
        assertIs<PhotoResult.Processed>(runBlocking { processPhoto(file) }).photo

    private fun metadata(file: ByteArray): Metadata = ImageMetadataReader.readMetadata(ByteArrayInputStream(file))

    private fun BufferedImage.size() = width to height

    /** The main colour at a point given as fractions of the width and height; JPEG shifts colours a little. */
    private fun BufferedImage.colorAt(x: Double, y: Double): String {
        val color = Color(getRGB((x * width).toInt(), (y * height).toInt()))
        return when {
            color.red > 200 && color.blue < 60 -> "red"
            color.blue > 200 && color.red < 60 -> "blue"
            else -> color.toString()
        }
    }

    @Test
    fun processPhoto_largePhoto_keepsASmallerOneAndAThumbnail() {
        val photo = processed(testPhoto(4032, 3024))

        assertEquals(2048 to 1536, photo.full.toImage().size())
        assertEquals(400 to 300, photo.thumbnail.toImage().size())
    }

    @Test
    fun processPhoto_photoOf48Megapixels_isReadAtLowerDetail() {
        val photo = processed(testPhoto(8064, 6048))

        assertEquals(2048 to 1536, photo.full.toImage().size())
    }

    @Test
    fun processPhoto_smallPhoto_isNotEnlarged() {
        val photo = processed(testPhoto(40, 20))

        assertEquals(40 to 20, photo.full.toImage().size())
        assertEquals(40 to 20, photo.thumbnail.toImage().size())
    }

    @Test
    fun processPhoto_png_becomesAJpeg() {
        val photo = processed(testPhoto(format = "png"))

        assertContentEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), photo.full.copyOf(2))
    }

    @Test
    fun processPhoto_transparentPng_hasAWhiteBackground() {
        val photo = processed(BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB).toFile("png"))

        assertEquals(Color.WHITE, Color(photo.full.toImage().getRGB(10, 10)))
    }

    @Test
    fun processPhoto_photoFromAPhone_dropsLocationAndCameraDetails() {
        val upload = testPhoto().withPhoneDetails(orientation = 1)
        assertNotNull(metadata(upload).getFirstDirectoryOfType(GpsDirectory::class.java), "The test photo has a location")

        val photo = processed(upload)

        listOf(photo.full, photo.thumbnail).forEach {
            assertTrue(metadata(it).getDirectoriesOfType(ExifDirectoryBase::class.java).isEmpty())
        }
    }

    /** Where the left (red) half of the stored picture ends up, for each of EXIF's orientations. */
    @Test
    fun processPhoto_everyOrientation_turnsThePhotoUpright() {
        val redSide = (1..8).associateWith { orientation ->
            val image = processed(testPhoto(80, 40).withPhoneDetails(orientation)).full.toImage()
            when ("red") {
                image.colorAt(0.1, 0.5).takeIf { image.width > image.height } -> "left"
                image.colorAt(0.9, 0.5).takeIf { image.width > image.height } -> "right"
                image.colorAt(0.5, 0.1).takeIf { image.width < image.height } -> "top"
                image.colorAt(0.5, 0.9).takeIf { image.width < image.height } -> "bottom"
                else -> "nowhere"
            }
        }

        val expected = mapOf(1 to "left", 2 to "right", 3 to "right", 4 to "left", 5 to "top", 6 to "top", 7 to "bottom", 8 to "bottom")
        assertEquals(expected, redSide)
    }

    @Test
    fun processPhoto_otherFormatOrDamagedFile_isUnreadable() {
        val files = mapOf(
            "gif" to testPhoto(format = "gif"),
            "text" to "not a photo".toByteArray(),
            "empty" to ByteArray(0),
            "cut-off png" to testPhoto(format = "png").let { it.copyOf(it.size / 2) },
        )

        val results = files.mapValues { (_, file) -> runBlocking { processPhoto(file) } }

        assertEquals(files.mapValues { PhotoResult.Unreadable as PhotoResult }, results)
    }

    @Test
    fun processPhoto_tinyFileWithHugeSize_isRefusedUnread() {
        // A PNG's size is in its header, at bytes 16 to 23, followed by the header's checksum.
        val file = testPhoto(format = "png")
        ByteBuffer.wrap(file).putInt(16, 100_000).putInt(20, 100_000)
        ByteBuffer.wrap(file).putInt(29, CRC32().apply { update(file, 12, 17) }.value.toInt())

        val result = runBlocking { processPhoto(file) }

        assertEquals(PhotoResult.TooManyPixels, result)
    }
}
