package io.github.rayzordragon.recipecatalog.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt

private const val JPEG_QUALITY = 85

/** The photo at [uri] as [PickedPhoto.toJpeg] describes it. */
internal suspend fun readPhotoAsJpeg(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
    try {
        val photo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decode(context, uri) else decodeBeforeAndroid9(context, uri)
        photo?.toJpeg()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        // The app's access to the picked photo has ended.
        null
    }
}

/** Reads HEIC too, and turns the photo upright by itself. */
@RequiresApi(Build.VERSION_CODES.P)
private fun decode(context: Context, uri: Uri): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        // A plain bitmap in memory: one on the graphics chip can't be drawn on a canvas here.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val (width, height) = scaledSize(info.size.width, info.size.height)
        decoder.setTargetSize(width, height)
    }

private fun decodeBeforeAndroid9(context: Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, size) }
    if (size.outWidth <= 0 || size.outHeight <= 0) return null
    // Read at a half, a quarter, … of the size, but no smaller than what's kept.
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (maxOf(size.outWidth, size.outHeight) / (inSampleSize * 2) >= UPLOADED_PHOTO_SIDE) inSampleSize *= 2
    }
    val photo = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val degrees = resolver.openInputStream(uri)?.use(::degreesToTurn) ?: 0
    val (width, height) = scaledSize(photo.width, photo.height)
    val change = Matrix().apply {
        postScale(width.toFloat() / photo.width, height.toFloat() / photo.height)
        postRotate(degrees.toFloat())
    }
    return Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, change, true)
}

private fun degreesToTurn(photo: java.io.InputStream): Int =
    when (ExifInterface(photo).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

/** [width] by [height] with the long side at most [UPLOADED_PHOTO_SIDE], never enlarged. */
private fun scaledSize(width: Int, height: Int): Pair<Int, Int> {
    val scale = (UPLOADED_PHOTO_SIDE.toDouble() / maxOf(width, height)).coerceAtMost(1.0)
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

/** JPEG has no transparency, so see-through parts turn white, as on the server. */
private fun Bitmap.toJpeg(): ByteArray {
    val flat = createBitmap(width, height)
    Canvas(flat).apply {
        drawRGB(255, 255, 255)
        drawBitmap(this@toJpeg, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
    }
    return ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
}
