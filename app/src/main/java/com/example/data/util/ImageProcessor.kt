package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class ImageEnhancementParams(
    val contrast: Float = 1.15f,       // 0.6f .. 2.2f
    val brightness: Float = 8f,        // -60f .. +60f
    val rotationDegrees: Float = 0f,   // fine deskew (-15..+15) + 90 deg steps
    val blackAndWhite: Boolean = false,
    val crispThreshold: Boolean = false,
    val cropHorizontalFraction: Float = 0f, // 0f .. 0.25f per side
    val cropVerticalFraction: Float = 0f,   // 0f .. 0.25f per side
) {
    val isModified: Boolean
        get() = contrast != 1.0f || brightness != 0f || rotationDegrees != 0f ||
            blackAndWhite || crispThreshold || cropHorizontalFraction > 0f || cropVerticalFraction > 0f
}

/**
 * On-device image enhancement and folder-archiving utility.
 * Saves files under: /files/Workshops/{Workshop_Name}/images/YYYY-MM-DD_HH-MM_page01.jpg
 */
object ImageProcessor {
    private const val MAX_DECODE_SIDE = 1800
    private const val PREVIEW_MAX_SIDE = 1100

    suspend fun loadBitmapFromUri(context: Context, uri: Uri, maxSide: Int = MAX_DECODE_SIDE): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

                var sampleSize = 1
                val largest = max(boundsOpts.outWidth, boundsOpts.outHeight)
                while (largest / sampleSize > maxSide * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@withContext null

                scaleDownIfNeeded(decoded, maxSide)
            } catch (_: Exception) {
                null
            }
        }

    suspend fun loadBitmapFromPath(path: String, maxSide: Int = MAX_DECODE_SIDE): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val file = File(path)
                if (!file.exists()) return@withContext null
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, boundsOpts)
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

                var sampleSize = 1
                val largest = max(boundsOpts.outWidth, boundsOpts.outHeight)
                while (largest / sampleSize > maxSide * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeFile(path, decodeOpts) ?: return@withContext null
                scaleDownIfNeeded(decoded, maxSide)
            } catch (_: Exception) {
                null
            }
        }

    fun scaleDownIfNeeded(source: Bitmap, maxSide: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxSide) return source
        val ratio = maxSide.toFloat() / largest.toFloat()
        val targetW = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    /**
     * Applies rotation/deskew, margin crop, contrast/brightness, grayscale, and optional
     * crisp B&W thresholding suitable for photographing handwritten ledger pages.
     */
    fun applyEnhancements(
        source: Bitmap,
        params: ImageEnhancementParams,
        forPreview: Boolean = false
    ): Bitmap {
        val working = if (forPreview) scaleDownIfNeeded(source, PREVIEW_MAX_SIDE) else source

        // 1. Rotate / Deskew
        val rotated = if (params.rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(params.rotationDegrees) }
            Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
        } else {
            working
        }

        // 2. Crop page margins
        val cropX = (rotated.width * params.cropHorizontalFraction.coerceIn(0f, 0.25f)).roundToInt()
        val cropY = (rotated.height * params.cropVerticalFraction.coerceIn(0f, 0.25f)).roundToInt()
        val cropW = (rotated.width - cropX * 2).coerceAtLeast(64)
        val cropH = (rotated.height - cropY * 2).coerceAtLeast(64)
        val cropped = if (cropX > 0 || cropY > 0) {
            Bitmap.createBitmap(rotated, cropX, cropY, cropW, cropH)
        } else {
            rotated
        }

        // 3. Contrast, Brightness, and optional Grayscale via ColorMatrix
        val output = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val matrix = ColorMatrix()

        if (params.blackAndWhite || params.crispThreshold) {
            matrix.setSaturation(0f)
        }

        val c = params.contrast
        val b = params.brightness
        val t = (1f - c) * 128f + b
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(cropped, 0f, 0f, paint)

        // 4. Optional crisp B&W document threshold pass
        if (params.crispThreshold) {
            applyCrispThresholdInPlace(output)
        }

        return output
    }

    private fun applyCrispThresholdInPlace(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val luma = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            // Soft high-contrast document curve preserves ink anti-aliasing better than raw 1-bit
            val out = when {
                luma < 110 -> 18
                luma > 188 -> 255
                else -> ((luma - 110) * 237 / 78 + 18).coerceIn(0, 255)
            }
            pixels[i] = Color.rgb(out, out, out)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    fun getWorkshopsRoot(context: Context): File {
        val dir = File(context.filesDir, "Workshops")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getWorkshopImagesDir(context: Context, folderName: String): File {
        val dir = File(getWorkshopsRoot(context), "$folderName/images")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Generates sequential filename: YYYY-MM-DD_HH-MM_page01.jpg
     */
    fun generateArchivedFileName(imagesDir: File, timestampMs: Long = System.currentTimeMillis()): String {
        val datePrefix = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(timestampMs))
        val existingCount = imagesDir.listFiles { file ->
            file.isFile && file.name.endsWith(".jpg", ignoreCase = true)
        }?.size ?: 0
        var pageNum = existingCount + 1
        var candidate: String
        do {
            val padded = pageNum.toString().padStart(2, '0')
            candidate = "${datePrefix}_page${padded}.jpg"
            pageNum++
        } while (File(imagesDir, candidate).exists())
        return candidate
    }

    suspend fun saveJpeg(bitmap: Bitmap, targetFile: File, quality: Int = 90): Boolean =
        withContext(Dispatchers.IO) {
            try {
                targetFile.parentFile?.mkdirs()
                FileOutputStream(targetFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, fos)
                }
                true
            } catch (_: Exception) {
                false
            }
        }

    fun createCameraCaptureFile(context: Context): File {
        val dir = File(context.cacheDir, "captures")
        if (!dir.exists()) dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(dir, "capture_$stamp.jpg")
    }

    /**
     * Moves an archived image file (and optional original backup) into a target workshop folder.
     */
    suspend fun moveFileToWorkshopFolder(
        context: Context,
        sourcePath: String,
        targetFolderName: String,
        preferredFileName: String
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val src = File(sourcePath)
        val targetDir = getWorkshopImagesDir(context, targetFolderName)
        var targetFile = File(targetDir, preferredFileName)
        if (src.absolutePath == targetFile.absolutePath) {
            return@withContext src.absolutePath to src.name
        }
        if (targetFile.exists()) {
            val newName = generateArchivedFileName(targetDir)
            targetFile = File(targetDir, newName)
        }
        if (src.exists()) {
            val copied = try {
                src.copyTo(targetFile, overwrite = true)
                src.delete()
                true
            } catch (_: Exception) {
                false
            }
            if (copied) {
                return@withContext targetFile.absolutePath to targetFile.name
            }
        }
        sourcePath to preferredFileName
    }
}
