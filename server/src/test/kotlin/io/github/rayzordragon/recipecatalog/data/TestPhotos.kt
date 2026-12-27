package io.github.rayzordragon.recipecatalog.data

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import javax.imageio.ImageIO

/** A picture file whose left half is red and right half blue. */
fun testPhoto(width: Int = 40, height: Int = 20, format: String = "jpeg"): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    graphics.color = Color.RED
    graphics.fillRect(0, 0, width / 2, height)
    graphics.color = Color.BLUE
    graphics.fillRect(width / 2, 0, width - width / 2, height)
    graphics.dispose()
    return image.toFile(format)
}

fun BufferedImage.toFile(format: String): ByteArray =
    ByteArrayOutputStream().also { check(ImageIO.write(this, format, it)) }.toByteArray()

fun ByteArray.toImage(): BufferedImage = ImageIO.read(ByteArrayInputStream(this))

/**
 * This JPEG with the details a phone adds: which way up it is ([orientation],
 * EXIF's 1 to 8) and a GPS latitude reference.
 */
fun ByteArray.withPhoneDetails(orientation: Int): ByteArray {
    val tiff = ByteBuffer.allocate(56)
        .put("MM".toByteArray()).putShort(42).putInt(8)
        // The main directory: orientation (0x0112) and where the GPS directory (0x8825) is.
        .putShort(2)
        .putShort(0x0112).putShort(3).putInt(1).putShort(orientation.toShort()).putShort(0)
        .putShort(0x8825.toShort()).putShort(4).putInt(1).putInt(38)
        .putInt(0)
        // The GPS directory: latitude reference "N".
        .putShort(1)
        .putShort(1).putShort(2).putInt(2).put("N\u0000\u0000\u0000".toByteArray())
        .putInt(0)
        .array()
    val content = "Exif\u0000\u0000".toByteArray() + tiff
    val segment = ByteBuffer.allocate(4 + content.size)
        .putShort(0xFFE1.toShort()).putShort((content.size + 2).toShort()).put(content).array()
    // Right after the two bytes every JPEG starts with.
    return copyOfRange(0, 2) + segment + copyOfRange(2, size)
}
