package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DevFormatEngine {

    /**
     * Offline HEIC/HEIF -> JPG/PNG conversion using Android's native ImageDecoder (API 28+).
     */
    suspend fun convertHeic(
        context: Context,
        uri: Uri,
        targetFormat: String,
        quality: Int = 92
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val decoded: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not open HEIC file.")
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("HEIC decoding requires Android 9 (API 28) or higher.")
        }

        val isPng = targetFormat.equals("PNG", ignoreCase = true)
        val finalBmp = if (isPng) decoded else flattenWhite(decoded)
        val bytes = if (isPng) {
            CompressionEngine.encode(finalBmp, Bitmap.CompressFormat.PNG, 100)
        } else {
            CompressionEngine.encode(finalBmp, Bitmap.CompressFormat.JPEG, quality)
        }
        val origName = ImageIo.stripExtension(ImageIo.queryFileName(context, uri) ?: "heic_photo")
        ProcessedOutput(
            bytes = bytes,
            fileName = "${origName}.${if (isPng) "png" else "jpg"}",
            mimeType = if (isPng) "image/png" else "image/jpeg",
            formatLabel = if (isPng) "PNG" else "JPG",
            width = finalBmp.width,
            height = finalBmp.height,
            previewBitmap = finalBmp
        )
    }

    /**
     * Renders an SVG string offline onto a crisp high-res PNG or JPG using AndroidSVG.
     */
    suspend fun renderSvg(
        svgMarkup: String,
        outputWidth: Int,
        outputFormat: String,
        transparentBg: Boolean
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val cleaned = svgMarkup.trim()
        require(cleaned.contains("<svg", ignoreCase = true)) { "Invalid SVG markup (missing <svg> tag)." }
        val svg = SVG.getFromString(cleaned)
        val docW = svg.documentWidth
        val docH = svg.documentHeight
        val vb = svg.documentViewBox
        val aspect = when {
            docW > 0 && docH > 0 -> docW / docH
            vb != null && vb.width() > 0 && vb.height() > 0 -> vb.width() / vb.height()
            else -> 1f
        }
        val targetW = outputWidth.coerceIn(64, 3072)
        val targetH = (targetW / aspect).toInt().coerceIn(64, 3072)
        svg.documentWidth = targetW.toFloat()
        svg.documentHeight = targetH.toFloat()

        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val isPng = outputFormat.equals("PNG", ignoreCase = true)
        if (!isPng || !transparentBg) {
            canvas.drawColor(Color.WHITE)
        }
        svg.renderToCanvas(canvas)

        val bytes = if (isPng) {
            CompressionEngine.encode(bmp, Bitmap.CompressFormat.PNG, 100)
        } else {
            CompressionEngine.encode(bmp, Bitmap.CompressFormat.JPEG, 94)
        }
        ProcessedOutput(
            bytes = bytes,
            fileName = "vector_${targetW}x${targetH}.${if (isPng) "png" else "jpg"}",
            mimeType = if (isPng) "image/png" else "image/jpeg",
            formatLabel = if (isPng) "PNG" else "JPG",
            width = targetW,
            height = targetH,
            previewBitmap = bmp
        )
    }

    suspend fun imageToBase64(bitmap: Bitmap, format: String = "JPG", quality: Int = 85): Pair<String, String> =
        withContext(Dispatchers.Default) {
            val isPng = format.equals("PNG", true)
            val bytes = if (isPng) {
                CompressionEngine.encode(bitmap, Bitmap.CompressFormat.PNG, 100)
            } else {
                CompressionEngine.encode(flattenWhite(bitmap), Bitmap.CompressFormat.JPEG, quality)
            }
            val raw = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val mime = if (isPng) "image/png" else "image/jpeg"
            raw to "data:$mime;base64,$raw"
        }

    suspend fun base64ToImage(input: String): ProcessedOutput = withContext(Dispatchers.Default) {
        val trimmed = input.trim()
        require(trimmed.isNotEmpty()) { "Paste a valid Base64 string first." }
        val payload = if (trimmed.contains("base64,", ignoreCase = true)) {
            trimmed.substringAfter("base64,")
        } else {
            trimmed
        }.replace("\\s".toRegex(), "")
        val decodedBytes = Base64.decode(payload, Base64.DEFAULT)
        val bmp = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
            ?: throw IllegalArgumentException("Could not decode Base64 string as an image.")
        val fmt = ImageIo.detectFormat(decodedBytes, "", "")
        val (mime, ext) = when (fmt) {
            "PNG" -> "image/png" to "png"
            "WEBP" -> "image/webp" to "webp"
            else -> "image/jpeg" to "jpg"
        }
        ProcessedOutput(
            bytes = decodedBytes,
            fileName = "decoded_base64.$ext",
            mimeType = mime,
            formatLabel = fmt,
            width = bmp.width,
            height = bmp.height,
            previewBitmap = bmp
        )
    }

    private fun flattenWhite(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(src, 0f, 0f, null)
        return out
    }
}
