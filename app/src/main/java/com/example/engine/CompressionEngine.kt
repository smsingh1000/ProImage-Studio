package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

object CompressionEngine {

    /**
     * Real Binary Search compression loop strictly hitting <= targetBytes (or closest possible).
     * Smoothly scales down resolution only if quality=10 still exceeds targetBytes.
     */
    suspend fun compressToTargetBytes(
        bitmap: Bitmap,
        targetBytes: Int,
        format: String = "JPG",
        dpi: Int? = null
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val safeTarget = targetBytes.coerceAtLeast(2048)
        val isWebp = format.equals("WEBP", ignoreCase = true)
        val compressFmt = if (isWebp) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        } else {
            Bitmap.CompressFormat.JPEG
        }
        val mime = if (isWebp) "image/webp" else "image/jpeg"
        val ext = if (isWebp) "webp" else "jpg"

        var currentScale = 1.0f
        var bestBytes: ByteArray? = null
        var bestWidth = bitmap.width
        var bestHeight = bitmap.height

        for (scaleAttempt in 0..16) {
            val w = (bitmap.width * currentScale).toInt().coerceAtLeast(48)
            val h = (bitmap.height * currentScale).toInt().coerceAtLeast(48)
            val working = if (w == bitmap.width && h == bitmap.height) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, w, h, true)
            }

            // Binary search quality in [10..100] first to preserve perceptual fidelity
            var low = 10
            var high = 100
            var candidateBest: ByteArray? = null

            while (low <= high) {
                val mid = (low + high) / 2
                val raw = encode(working, compressFmt, mid)
                val finalData = if (!isWebp && dpi != null) DpiEngine.setJpegDpi(raw, dpi) else raw
                if (finalData.size <= safeTarget) {
                    candidateBest = finalData
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }

            if (candidateBest != null) {
                bestBytes = candidateBest
                bestWidth = working.width
                bestHeight = working.height
                if (working !== bitmap) working.recycle()
                break
            }

            // Remember smallest at q=10; if already near minimum dimension, also probe q=5..9
            val minQuality = if (w <= 128 || h <= 128 || scaleAttempt >= 12) 5 else 10
            val fallbackRaw = encode(working, compressFmt, minQuality)
            val fallbackFinal = if (!isWebp && dpi != null) DpiEngine.setJpegDpi(fallbackRaw, dpi) else fallbackRaw
            if (bestBytes == null || fallbackFinal.size < bestBytes.size) {
                bestBytes = fallbackFinal
                bestWidth = working.width
                bestHeight = working.height
            }
            if (fallbackFinal.size <= safeTarget) {
                if (working !== bitmap) working.recycle()
                break
            }
            if (working !== bitmap) working.recycle()
            if (w <= 48 && h <= 48) break
            currentScale *= 0.78f
        }

        val finalBytes = bestBytes ?: encode(bitmap, compressFmt, 10)
        val preview = BitmapFactory.decodeByteArray(finalBytes, 0, finalBytes.size)

        ProcessedOutput(
            bytes = finalBytes,
            fileName = "compressed_${finalBytes.size / 1024}kb.$ext",
            mimeType = mime,
            formatLabel = format.uppercase(),
            width = bestWidth,
            height = bestHeight,
            dpi = dpi,
            previewBitmap = preview
        )
    }

    /**
     * Safely increases a JPEG's file size to targetBytes using max quality + valid JPEG COM (0xFFFE)
     * comment segments placed before SOS so every viewer & portal decodes it cleanly.
     */
    suspend fun increaseJpegSize(
        bitmap: Bitmap,
        targetBytes: Int,
        dpi: Int? = null
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val baseRaw = encode(bitmap, Bitmap.CompressFormat.JPEG, 100)
        val baseWithDpi = if (dpi != null) DpiEngine.setJpegDpi(baseRaw, dpi) else baseRaw
        val finalBytes = if (baseWithDpi.size >= targetBytes) {
            baseWithDpi
        } else {
            padJpegWithCommentSegments(baseWithDpi, targetBytes - baseWithDpi.size)
        }
        ProcessedOutput(
            bytes = finalBytes,
            fileName = "resized_${finalBytes.size / 1024}kb.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = bitmap.width,
            height = bitmap.height,
            dpi = dpi ?: DpiEngine.readDpi(finalBytes),
            previewBitmap = BitmapFactory.decodeByteArray(finalBytes, 0, finalBytes.size)
        )
    }

    private fun padJpegWithCommentSegments(jpeg: ByteArray, extraBytesNeeded: Int): ByteArray {
        if (!DpiEngine.isJpeg(jpeg) || extraBytesNeeded <= 4) return jpeg
        // Insert valid COM (0xFFFE) segments right after SOI (byte 2) or APP0 header
        var insertOffset = 2
        if (jpeg.size > 4 && (jpeg[2].toInt() and 0xFF) == 0xFF && (jpeg[3].toInt() and 0xFF) == 0xE0) {
            val app0Len = ((jpeg[4].toInt() and 0xFF) shl 8) or (jpeg[5].toInt() and 0xFF)
            insertOffset = (4 + app0Len).coerceAtMost(jpeg.size)
        }

        val out = ByteArrayOutputStream(jpeg.size + extraBytesNeeded)
        out.write(jpeg, 0, insertOffset)

        var remaining = extraBytesNeeded
        while (remaining > 4) {
            // Maximum COM payload is 65533 bytes (+2 length bytes + 2 marker bytes = 65537)
            val segTotal = remaining.coerceAtMost(65537)
            val lenField = segTotal - 2 // includes 2 length bytes + payload
            val payloadSize = lenField - 2
            out.write(0xFF)
            out.write(0xFE) // COM marker
            out.write((lenField shr 8) and 0xFF)
            out.write(lenField and 0xFF)
            val pad = ByteArray(payloadSize) { ' '.code.toByte() }
            out.write(pad)
            remaining -= segTotal
        }

        out.write(jpeg, insertOffset, jpeg.size - insertOffset)
        return out.toByteArray()
    }

    fun encode(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(format, quality.coerceIn(1, 100), baos)
        return baos.toByteArray()
    }
}
