package ru.sinitsada.govorun.travel.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.model.NormalizedBox
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class RecognizedBlockItem(
    val text: String,
    val bounds: NormalizedBox?,
    val detectedPriceYuan: Float?
)

data class RecognizedPhotoText(
    val previewBitmap: Bitmap,
    val blocks: List<RecognizedBlockItem>
)

object MenuPriceParser {
    private val pricePatterns = listOf(
        Regex("[¥￥]\\s*(\\d+(?:[.,]\\d{1,2})?)"),
        Regex("(?i)(?:RMB|CNY)\\s*(\\d+(?:[.,]\\d{1,2})?)"),
        Regex("(\\d+(?:[.,]\\d{1,2})?)\\s*(?:元|块|￥|¥|/份|/斤)")
    )

    fun extractYuanPrice(text: String): Float? {
        for (regex in pricePatterns) {
            val match = regex.find(text) ?: continue
            val value = match.groupValues[1].replace(',', '.').toFloatOrNull()
            if (value != null && value in 0.5f..50_000f) {
                return value
            }
        }
        return null
    }
}

/**
 * 100% offline Chinese + Latin OCR powered by bundled `com.google.mlkit:text-recognition-chinese:16.0.1`.
 * Returns normalized bounding boxes for interactive overlays + extracted CNY menu prices.
 */
class PhotoOcrEngine(private val context: Context) {
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognizeFromUri(uri: Uri): RecognizedPhotoText = withContext(Dispatchers.IO) {
        val bitmap = decodeScaledBitmap(uri, maxDimension = 1800)
            ?: throw IllegalStateException("Не удалось открыть фотографию")
        recognizeFromBitmap(bitmap)
    }

    suspend fun recognizeFromFile(file: File): RecognizedPhotoText = withContext(Dispatchers.IO) {
        val bitmap = decodeScaledFile(file, maxDimension = 1800)
            ?: throw IllegalStateException("Не удалось прочитать снимок с камеры")
        recognizeFromBitmap(bitmap)
    }

    suspend fun recognizeFromBitmap(bitmap: Bitmap): RecognizedPhotoText = withContext(Dispatchers.Default) {
        val input = InputImage.fromBitmap(bitmap, 0)
        val visionText = suspendCancellableCoroutine { cont ->
            recognizer.process(input)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resumeWithException(err)
                }
        }

        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)
        val seen = HashSet<String>()

        val sortedBlocks = visionText.textBlocks
            .sortedWith(compareBy<com.google.mlkit.vision.text.Text.TextBlock> {
                (it.boundingBox?.top ?: 0) / 48
            }.thenBy {
                it.boundingBox?.left ?: 0
            })
            .mapNotNull { block ->
                val text = block.text
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                    .trim()
                if (text.isEmpty() || !seen.add(text)) return@mapNotNull null

                val box = block.boundingBox?.let { r ->
                    NormalizedBox(
                        left = (r.left / w).coerceIn(0f, 1f),
                        top = (r.top / h).coerceIn(0f, 1f),
                        right = (r.right / w).coerceIn(0f, 1f),
                        bottom = (r.bottom / h).coerceIn(0f, 1f)
                    )
                }
                RecognizedBlockItem(
                    text = text,
                    bounds = box,
                    detectedPriceYuan = MenuPriceParser.extractYuanPrice(text)
                )
            }

        RecognizedPhotoText(
            previewBitmap = bitmap,
            blocks = sortedBlocks
        )
    }

    private fun decodeScaledUriBounds(uri: Uri): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        return if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
    }

    private fun decodeScaledBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = decodeScaledUriBounds(uri) ?: return null
        val sample = computeInSampleSize(bounds.first, bounds.second, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val rotation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                exifDegrees(ExifInterface(stream))
            } ?: 0
        }.getOrDefault(0)

        return rotateIfNeeded(raw, rotation)
    }

    private fun decodeScaledFile(file: File, maxDimension: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val sample = computeInSampleSize(opts.outWidth, opts.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        val rotation = runCatching { exifDegrees(ExifInterface(file.absolutePath)) }.getOrDefault(0)
        return rotateIfNeeded(raw, rotation)
    }

    private fun computeInSampleSize(w: Int, h: Int, maxDim: Int): Int {
        var sample = 1
        var curW = w
        var curH = h
        while (curW > maxDim * 2 || curH > maxDim * 2) {
            curW /= 2
            curH /= 2
            sample *= 2
        }
        return sample
    }

    private fun exifDegrees(exif: ExifInterface): Int = when (
        exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    private fun rotateIfNeeded(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    fun close() {
        runCatching { recognizer.close() }
    }
}
