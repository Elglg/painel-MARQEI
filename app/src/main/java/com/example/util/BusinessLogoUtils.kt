package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

object BusinessLogoUtils {

    private const val DEFAULT_MAX_DIMENSION = 256
    private const val DEFAULT_JPEG_QUALITY = 78
    private const val MAX_ENCODED_BYTES = 90_000

    const val COVER_MAX_DIMENSION = 760
    const val COVER_MAX_BYTES = 60_000
    const val GALLERY_MAX_DIMENSION = 560
    const val GALLERY_MAX_BYTES = 45_000
    const val THUMBNAIL_MAX_DIMENSION = 480
    const val THUMBNAIL_MAX_BYTES = 34_000
    const val SERVICE_PHOTO_MAX_WIDTH = 640
    const val SERVICE_PHOTO_MAX_HEIGHT = 480
    const val MAX_GALLERY_PHOTOS = 4

    fun encodeUriToOptimizedBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
        maxEncodedBytes: Int = MAX_ENCODED_BYTES
    ): Result<String> {
        return try {
            val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > 0 && h > 0 && (w > maxDimension || h > maxDimension)) {
                        val scale = minOf(maxDimension.toFloat() / w, maxDimension.toFloat() / h)
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                decodeSampledBitmapFromUri(context, uri, maxDimension)
            } ?: return Result.failure(IllegalArgumentException("Não foi possível ler a imagem selecionada."))

            val encoded = encodeBitmapToOptimizedBase64(
                bitmap = decoded,
                maxDimension = maxDimension,
                jpegQuality = jpegQuality,
                maxEncodedBytes = maxEncodedBytes
            )
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
            if (encoded.isBlank()) {
                Result.failure(IllegalStateException("A imagem selecionada está vazia ou corrompida."))
            } else {
                Result.success(encoded)
            }
        } catch (se: SecurityException) {
            Result.failure(IllegalStateException("Permissão negada ao acessar a imagem.", se))
        } catch (oom: OutOfMemoryError) {
            Result.failure(IllegalStateException("Imagem muito grande para processar.", oom))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeUriToBitmapForEditing(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1280
    ): Result<Bitmap> {
        return try {
            val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > 0 && h > 0 && (w > maxDimension || h > maxDimension)) {
                        val scale = minOf(maxDimension.toFloat() / w, maxDimension.toFloat() / h)
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                decodeSampledBitmapFromUri(context, uri, maxDimension)
            } ?: return Result.failure(IllegalArgumentException("Não foi possível ler a imagem selecionada."))
            Result.success(decoded)
        } catch (se: SecurityException) {
            Result.failure(IllegalStateException("Permissão negada ao acessar a imagem.", se))
        } catch (oom: OutOfMemoryError) {
            Result.failure(IllegalStateException("Imagem muito grande para processar.", oom))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun cropBitmapTo4By3(
        source: Bitmap,
        zoom: Float = 1f,
        panNormX: Float = 0f,
        panNormY: Float = 0f,
        targetWidth: Int = SERVICE_PHOTO_MAX_WIDTH,
        targetHeight: Int = SERVICE_PHOTO_MAX_HEIGHT
    ): Bitmap {
        val srcW = source.width.coerceAtLeast(1).toFloat()
        val srcH = source.height.coerceAtLeast(1).toFloat()
        val safeZoom = zoom.coerceIn(1f, 4f)
        val targetAspect = 4f / 3f
        val srcAspect = srcW / srcH

        val cropW = (if (srcAspect > targetAspect) (srcH * targetAspect) else srcW) / safeZoom
        val cropH = cropW / targetAspect

        val availX = (srcW - cropW).coerceAtLeast(0f)
        val availY = (srcH - cropH).coerceAtLeast(0f)
        val left = (availX / 2f) * (1f - panNormX.coerceIn(-1f, 1f))
        val top = (availY / 2f) * (1f - panNormY.coerceIn(-1f, 1f))

        val srcRect = Rect(
            left.roundToInt().coerceIn(0, (source.width - 1).coerceAtLeast(0)),
            top.roundToInt().coerceIn(0, (source.height - 1).coerceAtLeast(0)),
            (left + cropW).roundToInt().coerceIn(1, source.width),
            (top + cropH).roundToInt().coerceIn(1, source.height)
        )

        val outBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(source, srcRect, RectF(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat()), paint)
        return outBitmap
    }

    fun encodeBitmapToOptimizedBase64(
        bitmap: Bitmap,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
        maxEncodedBytes: Int = MAX_ENCODED_BYTES
    ): String {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return ""

        val scaledBitmap = if (w > maxDimension || h > maxDimension) {
            val scale = minOf(maxDimension.toFloat() / w, maxDimension.toFloat() / h)
            val targetW = (w * scale).roundToInt().coerceAtLeast(1)
            val targetH = (h * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }

        return try {
            var bytes = compressToJpegBytes(scaledBitmap, jpegQuality.coerceIn(30, 95))
            if (bytes.size > maxEncodedBytes) {
                bytes = compressToJpegBytes(scaledBitmap, 62)
            }
            if (bytes.size > maxEncodedBytes) {
                bytes = compressToJpegBytes(scaledBitmap, 48)
            }
            if (bytes.size > maxEncodedBytes) {
                bytes = compressToJpegBytes(scaledBitmap, 36)
            }
            if (bytes.isEmpty()) "" else Base64.encodeToString(bytes, Base64.NO_WRAP)
        } finally {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        val clean = base64.trim().substringAfter("base64,", base64.trim())
        if (clean.isEmpty()) return null
        return try {
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            if (bytes.isEmpty()) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        return decodeBase64ToBitmap(base64)?.asImageBitmap()
    }

    private val VALID_IMAGE_DATA_URL_REGEX =
        Regex("^data:image/(jpeg|jpg|png|webp);base64,[A-Za-z0-9+/=]+$")

    fun toJpegDataUrl(rawOrDataUrl: String, maxChars: Int = 150_000): String {
        val trimmed = rawOrDataUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return if (trimmed.length <= maxChars) trimmed else ""
        }
        val normalized = if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            val commaIdx = trimmed.indexOf(',')
            if (commaIdx <= 0) return ""
            val header = trimmed.substring(0, commaIdx).replace(Regex("\\s+"), "").lowercase()
            val body = trimmed.substring(commaIdx + 1).replace(Regex("\\s+"), "")
            "$header,$body"
        } else {
            val cleanRaw = trimmed.replace(Regex("\\s+"), "")
            if (cleanRaw.isEmpty()) return ""
            "data:image/jpeg;base64,$cleanRaw"
        }
        if (!VALID_IMAGE_DATA_URL_REGEX.matches(normalized)) return ""
        return if (normalized.length <= maxChars) normalized else ""
    }

    fun decodeGalleryJson(rawJson: String): List<String> {
        if (rawJson.isBlank()) return emptyList()
        return try {
            val arr = org.json.JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i, "").trim()
                    if (item.isNotEmpty()) add(item)
                    if (size >= MAX_GALLERY_PHOTOS) break
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeGalleryJson(photos: List<String>): String {
        val clean = photos.map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_GALLERY_PHOTOS)
        if (clean.isEmpty()) return ""
        val arr = org.json.JSONArray()
        clean.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun compressToJpegBytes(bitmap: Bitmap, quality: Int): ByteArray {
        val stream = ByteArrayOutputStream()
        val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return if (ok) stream.toByteArray() else ByteArray(0)
    }

    private fun decodeSampledBitmapFromUri(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var inSampleSize = 1
        while ((srcW / inSampleSize) > maxDimension * 2 || (srcH / inSampleSize) > maxDimension * 2) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }
}
