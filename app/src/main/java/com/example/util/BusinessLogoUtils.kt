package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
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

    fun encodeUriToOptimizedBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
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
                jpegQuality = jpegQuality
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

    fun encodeBitmapToOptimizedBase64(
        bitmap: Bitmap,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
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
            if (bytes.size > MAX_ENCODED_BYTES) {
                bytes = compressToJpegBytes(scaledBitmap, 58)
            }
            if (bytes.size > MAX_ENCODED_BYTES) {
                bytes = compressToJpegBytes(scaledBitmap, 42)
            }
            if (bytes.isEmpty()) "" else Base64.encodeToString(bytes, Base64.NO_WRAP)
        } finally {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        val clean = base64.trim()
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
