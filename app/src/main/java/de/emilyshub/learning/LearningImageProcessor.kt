// Android's own ExifInterface reads orientation reliably from Android 7+, and minSdk is 30 (Android 11).
@file:Suppress("ExifInterface")

package de.emilyshub.learning

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import de.emilyshub.vault.Vault
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/** Outcome of normalizing a raw imported or photographed image into a **Lernbild** (ADR 0007; #214). */
sealed interface ProcessedLearningImage {
    data class Ready(
        val webpBytes: ByteArray,
        val width: Int,
        val height: Int,
        val sha256: String,
        val sourceSha256: String,
    ) : ProcessedLearningImage

    data object Unreadable : ProcessedLearningImage
    data object PixelBomb : ProcessedLearningImage
    data object TooLargeAfterEncode : ProcessedLearningImage
}

/**
 * Normalizes imported or photographed images into **Lernbilder** (ADR 0007; #214):
 * - Pixel-bomb guard: rejects images with any edge > [MAX_SOURCE_EDGE] (12 000 px) or area > [MAX_SOURCE_PIXELS] (60 MP)
 *   before full bitmap allocation.
 * - Applies EXIF orientation (stripping all original metadata).
 * - Scales down to at most [MAX_OUTPUT_EDGE] (1 200 px) on the long edge (never upscaling).
 * - Flattens onto an opaque white background so transparent anatomy PNGs remain legible in the dark purple theme.
 * - Encodes uniformly as `WEBP_LOSSY` (q80, falling back to q75 if > 512 KB), rejecting results > 512 KB.
 */
object LearningImageProcessor {
    /** Raw input file size ceiling (40 MB) before bounds decoding. */
    const val MAX_INPUT_BYTES = Vault.PHOTO_MAX_BYTES

    /** Pixel-bomb guard: maximum allowed width or height of the source image in pixels. */
    const val MAX_SOURCE_EDGE = 12_000

    /** Pixel-bomb guard: maximum allowed total pixel count (60 megapixels). */
    const val MAX_SOURCE_PIXELS = 60_000_000L

    /** Maximum long edge of the stored Lernbild in pixels. */
    const val MAX_OUTPUT_EDGE = 1_200

    /** Initial and fallback WEBP_LOSSY quality levels (q75–80 per ADR 0007). */
    const val WEBP_QUALITY_INITIAL = 80
    const val WEBP_QUALITY_MIN = 75

    /** Hard per-image size ceiling after encoding (512 KB per ADR 0007). */
    const val MAX_IMAGE_BYTES = Vault.MAX_LEARNING_IMAGE_BYTES

    /** Number of nightly backup copies used for the 7× backup footprint estimate (ADR 0007). */
    const val NIGHTLY_BACKUP_COPIES = 7

    /** Returns true iff [width] × [height] are positive and pass the pixel-bomb guard (≤ 12 000 px edge, ≤ 60 MP). */
    fun checkBounds(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        if (width > MAX_SOURCE_EDGE || height > MAX_SOURCE_EDGE) return false
        return width.toLong() * height.toLong() <= MAX_SOURCE_PIXELS
    }

    /** Lowercase 64-character hex SHA-256 digest of [bytes]. */
    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Flattens [source] onto an opaque white background so transparent PNGs stay readable in dark mode. */
    fun flattenOnWhite(source: Bitmap): Bitmap {
        val out = createBitmap(source.width, source.height)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return out
    }

    /** Decodes, guards, orients, scales, flattens onto white, and encodes [rawBytes] as `WEBP_LOSSY`. */
    fun process(rawBytes: ByteArray): ProcessedLearningImage {
        if (rawBytes.isEmpty() || rawBytes.size > MAX_INPUT_BYTES) return ProcessedLearningImage.Unreadable
        val sourceSha256 = sha256Hex(rawBytes)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return ProcessedLearningImage.Unreadable
        if (!checkBounds(bounds.outWidth, bounds.outHeight)) return ProcessedLearningImage.PixelBomb

        var sample = 1
        val longSource = max(bounds.outWidth, bounds.outHeight)
        while (longSource / (sample * 2) >= MAX_OUTPUT_EDGE) sample *= 2

        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return ProcessedLearningImage.Unreadable

        val oriented = applyOrientationAndScale(decoded, rawBytes)
        if (oriented !== decoded) decoded.recycle()

        val flattened = flattenOnWhite(oriented)
        oriented.recycle()

        val encoded = encodeWebp(flattened)
        val width = flattened.width
        val height = flattened.height
        flattened.recycle()

        if (encoded == null || encoded.size.toLong() > MAX_IMAGE_BYTES) {
            return ProcessedLearningImage.TooLargeAfterEncode
        }
        return ProcessedLearningImage.Ready(
            webpBytes = encoded,
            width = width,
            height = height,
            sha256 = sha256Hex(encoded),
            sourceSha256 = sourceSha256,
        )
    }

    private fun applyOrientationAndScale(decoded: Bitmap, rawBytes: ByteArray): Bitmap {
        val longEdge = max(decoded.width, decoded.height)
        val scale = if (longEdge > MAX_OUTPUT_EDGE) MAX_OUTPUT_EDGE.toFloat() / longEdge else 1f
        val matrix = orientationOf(rawBytes)
        val hasRotation = !matrix.isIdentity
        if (!hasRotation && scale == 1f) return decoded
        if (!hasRotation) {
            val w = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val h = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            return decoded.scale(w, h)
        }
        matrix.postScale(scale, scale)
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    private fun encodeWebp(bitmap: Bitmap): ByteArray? {
        for (quality in listOf(WEBP_QUALITY_INITIAL, WEBP_QUALITY_MIN)) {
            val out = ByteArrayOutputStream()
            val ok = bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out)
            if (!ok) continue
            val bytes = out.toByteArray()
            if (bytes.size.toLong() <= MAX_IMAGE_BYTES) return bytes
        }
        return null
    }

    private fun orientationOf(bytes: ByteArray): Matrix = Matrix().apply {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> setRotate(90f).also { postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> setRotate(-90f).also { postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }
}
