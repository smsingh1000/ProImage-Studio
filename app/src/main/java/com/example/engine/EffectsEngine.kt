package com.example.engine

import android.graphics.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class EffectParams(
    val brightness: Float = 0f,     // -100..100
    val contrast: Float = 1f,       // 0.2..2.2
    val saturation: Float = 1f,     // 0..2.5
    val blurRadius: Int = 0,        // 0..18
    val sharpenAmount: Float = 0f,  // 0..2.0
    val grayscale: Boolean = false,
    val bwThreshold: Int = -1,      // -1 = off, 0..255 = active
    val invert: Boolean = false,
    val pixelArtSize: Int = 1       // 1 = off, 2..36 = block size
)

data class CensorRect(
    val leftFrac: Float,
    val topFrac: Float,
    val rightFrac: Float,
    val bottomFrac: Float,
    val pixelate: Boolean = true
)

data class BrushMark(
    val xFrac: Float,
    val yFrac: Float,
    val radiusFrac: Float,
    val isRestore: Boolean
)

object EffectsEngine {

    suspend fun applyEffects(source: Bitmap, p: EffectParams): ProcessedOutput =
        withContext(Dispatchers.Default) {
            var bmp = applyColorMatrix(source, p.brightness, p.contrast, p.saturation, p.grayscale, p.invert)
            if (p.blurRadius > 0) {
                bmp = fastStackBlur(bmp, p.blurRadius)
            }
            if (p.sharpenAmount > 0.05f) {
                bmp = applySharpen(bmp, p.sharpenAmount)
            }
            if (p.bwThreshold >= 0) {
                bmp = applyThreshold(bmp, p.bwThreshold)
            }
            if (p.pixelArtSize > 1) {
                bmp = applyPixelate(bmp, p.pixelArtSize)
            }
            val bytes = CompressionEngine.encode(bmp, Bitmap.CompressFormat.JPEG, 92)
            ProcessedOutput(
                bytes = bytes,
                fileName = "edited_photo.jpg",
                mimeType = "image/jpeg",
                formatLabel = "JPG",
                width = bmp.width,
                height = bmp.height,
                previewBitmap = bmp
            )
        }

    fun applyColorMatrix(
        src: Bitmap,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        grayscale: Boolean,
        invert: Boolean
    ): Bitmap {
        val cm = ColorMatrix()

        // Saturation / grayscale
        val satMatrix = ColorMatrix()
        satMatrix.setSaturation(if (grayscale) 0f else saturation)
        cm.postConcat(satMatrix)

        // Contrast + brightness
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightness * 2.55f
        val bc = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(bc)

        if (invert) {
            val inv = ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            cm.postConcat(inv)
        }

        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    fun applySharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        val srcPixels = IntArray(w * h)
        val dstPixels = IntArray(w * h)
        src.getPixels(srcPixels, 0, w, 0, 0, w, h)

        val k = amount.coerceIn(0f, 2.5f)
        val center = 1f + 4f * k
        val edge = -k

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val c = srcPixels[y * w + x]
                val t = srcPixels[(y - 1) * w + x]
                val b = srcPixels[(y + 1) * w + x]
                val l = srcPixels[y * w + (x - 1)]
                val r = srcPixels[y * w + (x + 1)]

                val red = (Color.red(c) * center + (Color.red(t) + Color.red(b) + Color.red(l) + Color.red(r)) * edge)
                    .roundToInt().coerceIn(0, 255)
                val grn = (Color.green(c) * center + (Color.green(t) + Color.green(b) + Color.green(l) + Color.green(r)) * edge)
                    .roundToInt().coerceIn(0, 255)
                val blu = (Color.blue(c) * center + (Color.blue(t) + Color.blue(b) + Color.blue(l) + Color.blue(r)) * edge)
                    .roundToInt().coerceIn(0, 255)
                dstPixels[y * w + x] = Color.argb(Color.alpha(c), red, grn, blu)
            }
        }
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        out.setPixels(dstPixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyThreshold(src: Bitmap, threshold: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val luma = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)).toInt()
            pixels[i] = if (luma >= threshold) Color.WHITE else Color.BLACK
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    fun applyPixelate(src: Bitmap, blockSize: Int): Bitmap {
        val b = blockSize.coerceIn(2, 48)
        val sw = (src.width / b).coerceAtLeast(8)
        val sh = (src.height / b).coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(src, sw, sh, false)
        return Bitmap.createScaledBitmap(small, src.width, src.height, false)
    }

    /**
     * Fast separable box blur approximating Gaussian blur on any Android API level.
     */
    fun fastStackBlur(src: Bitmap, radius: Int): Bitmap {
        val r = radius.coerceIn(1, 24)
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val div = r * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            var sumA = 0; var sumR = 0; var sumG = 0; var sumB = 0
            val row = y * w
            for (i in -r..r) {
                val c = pix[row + i.coerceIn(0, w - 1)]
                sumA += Color.alpha(c); sumR += Color.red(c); sumG += Color.green(c); sumB += Color.blue(c)
            }
            for (x in 0 until w) {
                tmp[row + x] = Color.argb(sumA / div, sumR / div, sumG / div, sumB / div)
                val rem = pix[row + (x - r).coerceIn(0, w - 1)]
                val add = pix[row + (x + r + 1).coerceIn(0, w - 1)]
                sumA += Color.alpha(add) - Color.alpha(rem)
                sumR += Color.red(add) - Color.red(rem)
                sumG += Color.green(add) - Color.green(rem)
                sumB += Color.blue(add) - Color.blue(rem)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var sumA = 0; var sumR = 0; var sumG = 0; var sumB = 0
            for (i in -r..r) {
                val c = tmp[i.coerceIn(0, h - 1) * w + x]
                sumA += Color.alpha(c); sumR += Color.red(c); sumG += Color.green(c); sumB += Color.blue(c)
            }
            for (y in 0 until h) {
                pix[y * w + x] = Color.argb(sumA / div, sumR / div, sumG / div, sumB / div)
                val rem = tmp[(y - r).coerceIn(0, h - 1) * w + x]
                val add = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sumA += Color.alpha(add) - Color.alpha(rem)
                sumR += Color.red(add) - Color.red(rem)
                sumG += Color.green(add) - Color.green(rem)
                sumB += Color.blue(add) - Color.blue(rem)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pix, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Applies blur or pixelation over user-drawn censor boxes for privacy protection.
     */
    suspend fun applyCensorRegions(
        source: Bitmap,
        regions: List<CensorRect>,
        strength: Int
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width
        val h = out.height

        regions.forEach { reg ->
            val l = (min(reg.leftFrac, reg.rightFrac) * w).roundToInt().coerceIn(0, w - 2)
            val t = (min(reg.topFrac, reg.bottomFrac) * h).roundToInt().coerceIn(0, h - 2)
            val r = (max(reg.leftFrac, reg.rightFrac) * w).roundToInt().coerceIn(l + 2, w)
            val b = (max(reg.topFrac, reg.bottomFrac) * h).roundToInt().coerceIn(t + 2, h)
            val crop = Bitmap.createBitmap(out, l, t, r - l, b - t)
            val processed = if (reg.pixelate) {
                applyPixelate(crop, strength.coerceIn(8, 36))
            } else {
                fastStackBlur(crop, strength.coerceIn(6, 20))
            }
            canvas.drawBitmap(processed, l.toFloat(), t.toFloat(), null)
        }
        val bytes = CompressionEngine.encode(out, Bitmap.CompressFormat.JPEG, 92)
        ProcessedOutput(
            bytes = bytes,
            fileName = "censored_photo.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = w,
            height = h,
            previewBitmap = out
        )
    }

    /**
     * Quick Offline Background Changer:
     * Samples corner pixels, removes matching background chroma within tolerance, applies manual
     * erase/restore brush marks, and composites onto White, Red, Blue, or Transparent PNG.
     */
    suspend fun removeAndReplaceBackground(
        source: Bitmap,
        tolerance: Int,
        replacementColor: Int?, // null = transparent PNG
        brushMarks: List<BrushMark>
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // Average top corners + edge sample for robust solid-backdrop key color
        val sampleCoords = listOf(
            2 to 2, w - 3 to 2, 2 to h / 4, w - 3 to h / 4
        )
        var sr = 0; var sg = 0; var sb = 0
        for ((sx, sy) in sampleCoords) {
            val c = pixels[sy.coerceIn(0, h - 1) * w + sx.coerceIn(0, w - 1)]
            sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c)
        }
        val bgR = sr / sampleCoords.size
        val bgG = sg / sampleCoords.size
        val bgB = sb / sampleCoords.size

        val tolSq = (tolerance.coerceIn(5, 160) * 1.9f).let { it * it }
        val featherSq = ((tolerance.coerceIn(5, 160) + 18) * 1.9f).let { it * it }

        for (i in pixels.indices) {
            val c = pixels[i]
            val dr = Color.red(c) - bgR
            val dg = Color.green(c) - bgG
            val db = Color.blue(c) - bgB
            val distSq = (dr * dr + dg * dg + db * db).toFloat()
            if (distSq <= tolSq) {
                pixels[i] = Color.TRANSPARENT
            } else if (distSq < featherSq) {
                val frac = (sqrt(distSq) - sqrt(tolSq)) / (sqrt(featherSq) - sqrt(tolSq))
                val newAlpha = (Color.alpha(c) * frac.coerceIn(0f, 1f)).roundToInt()
                pixels[i] = Color.argb(newAlpha, Color.red(c), Color.green(c), Color.blue(c))
            }
        }

        // Apply manual erase/restore brush marks
        if (brushMarks.isNotEmpty()) {
            val origPixels = IntArray(w * h)
            source.getPixels(origPixels, 0, w, 0, 0, w, h)
            val baseDim = min(w, h).toFloat()
            for (mark in brushMarks) {
                val cx = (mark.xFrac * w).roundToInt()
                val cy = (mark.yFrac * h).roundToInt()
                val rad = (mark.radiusFrac * baseDim).roundToInt().coerceAtLeast(4)
                val radSq = rad * rad
                val y0 = (cy - rad).coerceAtLeast(0)
                val y1 = (cy + rad).coerceAtMost(h - 1)
                val x0 = (cx - rad).coerceAtLeast(0)
                val x1 = (cx + rad).coerceAtMost(w - 1)
                for (y in y0..y1) {
                    val dy = y - cy
                    for (x in x0..x1) {
                        val dx = x - cx
                        if (dx * dx + dy * dy <= radSq) {
                            val idx = y * w + x
                            pixels[idx] = if (mark.isRestore) origPixels[idx] else Color.TRANSPARENT
                        }
                    }
                }
            }
        }

        val cutout = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        cutout.setPixels(pixels, 0, w, 0, 0, w, h)

        val finalBmp = if (replacementColor == null) {
            cutout
        } else {
            val merged = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(merged)
            c.drawColor(replacementColor)
            c.drawBitmap(cutout, 0f, 0f, null)
            cutout.recycle()
            merged
        }

        if (replacementColor == null) {
            ProcessedOutput(
                bytes = CompressionEngine.encode(finalBmp, Bitmap.CompressFormat.PNG, 100),
                fileName = "bg_removed_transparent.png",
                mimeType = "image/png",
                formatLabel = "PNG",
                width = w,
                height = h,
                previewBitmap = finalBmp
            )
        } else {
            ProcessedOutput(
                bytes = CompressionEngine.encode(finalBmp, Bitmap.CompressFormat.JPEG, 94),
                fileName = "bg_changed.jpg",
                mimeType = "image/jpeg",
                formatLabel = "JPG",
                width = w,
                height = h,
                previewBitmap = finalBmp
            )
        }
    }
}
