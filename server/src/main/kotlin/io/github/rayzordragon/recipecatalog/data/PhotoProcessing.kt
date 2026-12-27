package io.github.rayzordragon.recipecatalog.data

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.exif.ExifIFD0Directory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** An uploaded photo ready to keep: two JPEG files that hold only the picture, no location or camera details. */
class ProcessedPhoto(val full: ByteArray, val thumbnail: ByteArray)

/** What [processPhoto] made of an upload. */
sealed interface PhotoResult {
    class Processed(val photo: ProcessedPhoto) : PhotoResult

    /** It has more than [MAX_PIXELS]. */
    data object TooManyPixels : PhotoResult

    /** Not a JPEG or PNG, or damaged. */
    data object Unreadable : PhotoResult
}

/** The longest side of the photo that's kept, in pixels. */
const val PHOTO_SIDE = 2048

/** The longest side of the thumbnail, in pixels: enough for the list's tile on the sharpest phones. */
const val THUMBNAIL_SIDE = 400

/** Above this a small file can still need more memory than the server has. Phones' largest photos have 48 million. */
const val MAX_PIXELS = 50_000_000L

/** Larger photos are read at half, a third, … of their size, to stay within the server's memory. */
private const val MAX_PIXELS_IN_MEMORY = 25_000_000.0

private const val JPEG_QUALITY = 0.85f

/** One photo at a time: each can take over 100 MB of memory for a moment. */
private val oneAtATime = Semaphore(1)

/**
 * Turns an uploaded file into the photo and thumbnail to keep (RC-29): at most
 * [PHOTO_SIDE] and [THUMBNAIL_SIDE] pixels on the long side, never enlarged,
 * and upright. Drawing the picture anew leaves everything else in the file
 * behind, such as where it was taken. What the file is comes from its content,
 * not from what the sender called it.
 */
suspend fun processPhoto(file: ByteArray): PhotoResult = oneAtATime.withPermit {
    withContext(Dispatchers.Default) { process(file) }
}

private fun process(file: ByteArray): PhotoResult {
    val picture = try {
        MemoryCacheImageInputStream(ByteArrayInputStream(file)).use { stream ->
            val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull { it.formatName.lowercase() in setOf("jpeg", "png") }
                ?: return PhotoResult.Unreadable
            try {
                reader.setInput(stream, true, true)
                if (reader.getWidth(0).toLong() * reader.getHeight(0) > MAX_PIXELS) return PhotoResult.TooManyPixels
                reader.readForMemory()
            } finally {
                reader.dispose()
            }
        }
    } catch (_: Exception) {
        // Damaged files fail in many ways besides IOException, such as IllegalArgumentException.
        return PhotoResult.Unreadable
    }
    val full = picture.scaledTo(PHOTO_SIDE).turnedUpright(orientationOf(file))
    return PhotoResult.Processed(ProcessedPhoto(full.toJpeg(), full.scaledTo(THUMBNAIL_SIDE).toJpeg()))
}

private fun ImageReader.readForMemory(): BufferedImage {
    val step = ceil(sqrt(getWidth(0).toDouble() * getHeight(0) / MAX_PIXELS_IN_MEMORY)).toInt().coerceAtLeast(1)
    return read(0, defaultReadParam.apply { setSourceSubsampling(step, step, 0, 0) })
}

/** This picture with its long side at most [side], halved step by step so fine detail doesn't turn into noise. */
private fun BufferedImage.scaledTo(side: Int): BufferedImage {
    val scale = (side.toDouble() / maxOf(width, height)).coerceAtMost(1.0)
    val targetWidth = (width * scale).roundToInt().coerceAtLeast(1)
    val targetHeight = (height * scale).roundToInt().coerceAtLeast(1)
    var current = this
    while (current.width >= targetWidth * 2 && current.height >= targetHeight * 2) {
        current = current.drawnAt(current.width / 2, current.height / 2)
    }
    return current.drawnAt(targetWidth, targetHeight)
}

/** A copy in plain sRGB, without transparency: see-through parts turn white. */
private fun BufferedImage.drawnAt(newWidth: Int, newHeight: Int): BufferedImage = draw(newWidth, newHeight) {
    setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    drawImage(this@drawnAt, 0, 0, newWidth, newHeight, Color.WHITE, null)
}

private inline fun draw(width: Int, height: Int, block: Graphics2D.() -> Unit): BufferedImage {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    try {
        graphics.block()
    } finally {
        graphics.dispose()
    }
    return image
}

/**
 * Phones store a photo as the sensor saw it, with a note on how to turn it.
 * That note is dropped with the other details, so the picture itself is turned.
 * [orientation] is EXIF's: 1 is upright, 2 to 8 are the mirrored and turned ones.
 */
private fun BufferedImage.turnedUpright(orientation: Int): BufferedImage {
    val w = width.toDouble()
    val h = height.toDouble()
    val turn = when (orientation) {
        2 -> AffineTransform(-1.0, 0.0, 0.0, 1.0, w, 0.0)
        3 -> AffineTransform(-1.0, 0.0, 0.0, -1.0, w, h)
        4 -> AffineTransform(1.0, 0.0, 0.0, -1.0, 0.0, h)
        5 -> AffineTransform(0.0, 1.0, 1.0, 0.0, 0.0, 0.0)
        6 -> AffineTransform(0.0, 1.0, -1.0, 0.0, h, 0.0)
        7 -> AffineTransform(0.0, -1.0, -1.0, 0.0, h, w)
        8 -> AffineTransform(0.0, -1.0, 1.0, 0.0, 0.0, w)
        else -> return this
    }
    val sideways = orientation >= 5
    return draw(if (sideways) height else width, if (sideways) width else height) { drawImage(this@turnedUpright, turn, null) }
}

/** 1, upright, when the file doesn't say or its details can't be read. */
private fun orientationOf(file: ByteArray): Int =
    runCatching {
        ImageMetadataReader.readMetadata(ByteArrayInputStream(file))
            .getDirectoriesOfType(ExifIFD0Directory::class.java)
            .firstNotNullOfOrNull { it.getInteger(ExifIFD0Directory.TAG_ORIENTATION) }
    }.getOrNull() ?: 1

private fun BufferedImage.toJpeg(): ByteArray {
    val bytes = ByteArrayOutputStream()
    val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
    try {
        MemoryCacheImageOutputStream(bytes).use { stream ->
            writer.output = stream
            val param = writer.defaultWriteParam.apply {
                compressionMode = ImageWriteParam.MODE_EXPLICIT
                compressionQuality = JPEG_QUALITY
            }
            writer.write(null, IIOImage(this, null, null), param)
        }
    } finally {
        writer.dispose()
    }
    return bytes.toByteArray()
}
