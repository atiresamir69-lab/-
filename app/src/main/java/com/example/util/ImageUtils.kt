package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {

    private const val MAX_DIMENSION_PX = 1800

    fun createCameraCaptureFileAndUri(context: Context): Pair<File, Uri> {
        val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(capturesDir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return file to uri
    }

    suspend fun decodeNormalizedBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = MAX_DIMENSION_PX,
    ): Bitmap = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver

        // 1. Read bounds without allocating full bitmap
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOptions)
        } ?: throw IllegalStateException("تعذرت قراءة الصورة من الجهاز.")

        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) {
            throw IllegalStateException("الملف المحدد ليس صورة صالحة.")
        }

        // 2. Compute power-of-two sample size
        var sampleSize = 1
        while ((rawWidth / sampleSize) > maxDimension * 2 || (rawHeight / sampleSize) > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampledBitmap = resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: throw IllegalStateException("تعذر فتح الصورة المحددة.")

        // 3. Apply EXIF orientation if present
        val rotationDegrees = resolver.openInputStream(uri)?.use { input ->
            runCatching {
                val exif = ExifInterface(input)
                when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }.getOrDefault(0f)
        } ?: 0f

        val rotated = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(
                sampledBitmap,
                0,
                0,
                sampledBitmap.width,
                sampledBitmap.height,
                matrix,
                true,
            ).also {
                if (it != sampledBitmap) sampledBitmap.recycle()
            }
        } else {
            sampledBitmap
        }

        // 4. Scale down precisely to maxDimension & composite onto pure white paper background
        val longestSide = max(rotated.width, rotated.height)
        val scale = if (longestSide > maxDimension) {
            maxDimension.toFloat() / longestSide.toFloat()
        } else {
            1f
        }
        val finalW = (rotated.width * scale).roundToInt().coerceAtLeast(1)
        val finalH = (rotated.height * scale).roundToInt().coerceAtLeast(1)

        val output = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val scaled = if (finalW != rotated.width || finalH != rotated.height) {
            Bitmap.createScaledBitmap(rotated, finalW, finalH, true).also {
                if (it != rotated) rotated.recycle()
            }
        } else {
            rotated
        }
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (scaled != output) {
            scaled.recycle()
        }
        output
    }
}
