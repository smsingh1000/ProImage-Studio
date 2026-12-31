package com.example.engine

import android.graphics.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random
import kotlin.math.*

enum class AspectResizeMode(val label: String) {
    FIT_PAD("Fit & Pad"),
    FILL_CROP("Fill & Crop"),
    STRETCH("Stretch")
}

data class HealSpot(
    val xFrac: Float,
    val yFrac: Float,
    val radiusFrac: Float = 0.045f
)

object RetouchEffectsEngine {

    /**
     * Directional Motion Blur using multi-tap linear kernel along the specified angle (0..180 deg).
     */
    suspend fun applyMotionBlur(
        source: Bitmap,
        angleDeg: Float = 0f,
        distancePx: Int = 14
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val dist = distancePx.coerceIn(2, 48)
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val steps = dist.coerceAtMost(24)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        canvas.drawColor(Color.BLACK)
        for (i in 0 until steps) {
            val offset = ((i.toFloat() / (steps - 1)) - 0.5f) * dist * 2f
            paint.alpha = (255f / (i + 1)).roundToInt().coerceIn(18, 255)
            canvas.drawBitmap(source, dx * offset, dy * offset, paint)
        }
        ProcessedOutput(
            bytes = CompressionEngine.encode(out, Bitmap.CompressFormat.JPEG, 92),
            fileName = "motion_blur.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = out.width,
            height = out.height,
            previewBitmap = out
        )
    }

    /**
     * Deep Fry meme effect: cranked saturation + harsh contrast + warm shift + grain + heavy JPEG artifacts.
     */
    suspend fun applyDeepFry(source: Bitmap, intensity: Float = 0.8f): ProcessedOutput =
        withContext(Dispatchers.Default) {
            val k = intensity.coerceIn(0.25f, 1.0f)
            val sat = 1f + k * 2.2f
            val contrast = 1f + k * 0.95f
            val tinted = EffectsEngine.applyColorMatrix(source, brightness = 6f * k, contrast = contrast, saturation = sat, grayscale = false, invert = false)

            val w = tinted.width
            val h = tinted.height
            val pixels = IntArray(w * h)
            tinted.getPixels(pixels, 0, w, 0, 0, w, h)
            val rng = Random(42L)
            val noise = (k * 38).roundToInt()
            val warmR = (k * 32).roundToInt()
            val warmG = (k * 10).roundToInt()
            for (i in pixels.indices) {
                val c = pixels[i]
                val n = rng.nextInt(noise * 2 + 1) - noise
                val r = (Color.red(c) + warmR + n).coerceIn(0, 255)
                val g = (Color.green(c) + warmG + n / 2).coerceIn(0, 255)
                val b = (Color.blue(c) - (k * 22).roundToInt() + n).coerceIn(0, 255)
                pixels[i] = Color.rgb(r, g, b)
            }
            tinted.setPixels(pixels, 0, w, 0, 0, w, h)

            // Double heavy JPEG re-compression for authentic deep-fry macroblock artifacts
            val q = (30 - (k * 22).roundToInt()).coerceIn(6, 30)
            val crunchyBytes = CompressionEngine.encode(tinted, Bitmap.CompressFormat.JPEG, q)
            val decoded = BitmapFactory.decodeByteArray(crunchyBytes, 0, crunchyBytes.size) ?: tinted
            val finalBytes = CompressionEngine.encode(decoded, Bitmap.CompressFormat.JPEG, (q + 4).coerceAtMost(35))
            val finalPreview = BitmapFactory.decodeByteArray(finalBytes, 0, finalBytes.size) ?: decoded
            ProcessedOutput(
                bytes = finalBytes,
                fileName = "deep_fried.jpg",
                mimeType = "image/jpeg",
                formatLabel = "JPG",
                width = finalPreview.width,
                height = finalPreview.height,
                previewBitmap = finalPreview
            )
        }

    /**
     * Dedicated Aspect Ratio converter supporting Fit/Pad (solid or blurred BG), Fill/Crop, and Stretch.
     */
    suspend fun changeAspectRatio(
        source: Bitmap,
        ratioW: Float,
        ratioH: Float,
        mode: AspectResizeMode,
        padColor: Int = Color.WHITE,
        useBlurPad: Boolean = false
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val targetRatio = (ratioW / ratioH.coerceAtLeast(0.1f)).coerceIn(0.25f, 4.0f)
        val srcW = source.width
        val srcH = source.height
        val outW: Int
        val outH: Int
        if (srcW.toFloat() / srcH > targetRatio) {
            outW = srcW.coerceAtMost(2048)
            outH = (outW / targetRatio).roundToInt().coerceAtLeast(64)
        } else {
            outH = srcH.coerceAtMost(2048)
            outW = (outH * targetRatio).roundToInt().coerceAtLeast(64)
        }

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        when (mode) {
            AspectResizeMode.STRETCH -> {
                c.drawBitmap(source, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
            }
            AspectResizeMode.FILL_CROP -> {
                val scale = max(outW.toFloat() / srcW, outH.toFloat() / srcH)
                val dw = srcW * scale
                val dh = srcH * scale
                c.drawBitmap(source, null, RectF((outW - dw) / 2f, (outH - dh) / 2f, (outW + dw) / 2f, (outH + dh) / 2f), paint)
            }
            AspectResizeMode.FIT_PAD -> {
                if (useBlurPad) {
                    val coverScale = max(outW.toFloat() / srcW, outH.toFloat() / srcH)
                    val bgBmp = Bitmap.createScaledBitmap(source, (srcW * coverScale * 0.25f).roundToInt().coerceAtLeast(32), (srcH * coverScale * 0.25f).roundToInt().coerceAtLeast(32), true)
                    val blurredBg = EffectsEngine.fastStackBlur(bgBmp, 10)
                    c.drawBitmap(blurredBg, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
                } else {
                    c.drawColor(padColor)
                }
                val fit = min(outW.toFloat() / srcW, outH.toFloat() / srcH)
                val dw = srcW * fit
                val dh = srcH * fit
                c.drawBitmap(source, null, RectF((outW - dw) / 2f, (outH - dh) / 2f, (outW + dw) / 2f, (outH + dh) / 2f), paint)
            }
        }

        ProcessedOutput(
            bytes = CompressionEngine.encode(out, Bitmap.CompressFormat.JPEG, 92),
            fileName = "aspect_${ratioW.toInt()}x${ratioH.toInt()}.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = outW,
            height = outH,
            previewBitmap = out
        )
    }

    /**
     * Offline Beautify / Skin Smoothing + Interactive Spot Healing / Blemish Remover.
     */
    suspend fun retouchAndHeal(
        source: Bitmap,
        smoothStrength: Float, // 0..1
        spots: List<HealSpot>
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val base = source.copy(Bitmap.Config.ARGB_8888, true)

        // 1. Apply ring-weighted spot healing over each tapped blemish
        if (spots.isNotEmpty()) {
            val px = IntArray(w * h)
            base.getPixels(px, 0, w, 0, 0, w, h)
            val minDim = min(w, h).toFloat()
            spots.forEach { spot ->
                healCircularRegion(px, w, h, (spot.xFrac * w).roundToInt(), (spot.yFrac * h).roundToInt(), (spot.radiusFrac * minDim).roundToInt().coerceIn(5, 80))
            }
            base.setPixels(px, 0, w, 0, 0, w, h)
        }

        // 2. Edge-preserving soft skin smoothing blend (blends blurred copy more strongly where local diff is small)
        val finalBmp = if (smoothStrength > 0.05f) {
            val blurred = EffectsEngine.fastStackBlur(base, (smoothStrength * 6f).roundToInt().coerceIn(2, 8))
            val origPx = IntArray(w * h)
            val blurPx = IntArray(w * h)
            base.getPixels(origPx, 0, w, 0, 0, w, h)
            blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
            for (i in origPx.indices) {
                val o = origPx[i]
                val b = blurPx[i]
                val diff = (abs(Color.red(o) - Color.red(b)) + abs(Color.green(o) - Color.green(b)) + abs(Color.blue(o) - Color.blue(b))) / 3f
                // Preserve sharp edges (eyes, hair, eyebrows); smoothly blend flat skin tones
                val edgeKeep = (1f - (diff / 42f)).coerceIn(0f, 1f)
                val mix = (smoothStrength * 0.72f * edgeKeep).coerceIn(0f, 0.78f)
                val r = (Color.red(o) * (1f - mix) + Color.red(b) * mix).roundToInt()
                val g = (Color.green(o) * (1f - mix) + Color.green(b) * mix).roundToInt()
                val bl = (Color.blue(o) * (1f - mix) + Color.blue(b) * mix).roundToInt()
                origPx[i] = Color.rgb(r, g, bl)
            }
            val smoothed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            smoothed.setPixels(origPx, 0, w, 0, 0, w, h)
            smoothed
        } else base

        ProcessedOutput(
            bytes = CompressionEngine.encode(finalBmp, Bitmap.CompressFormat.JPEG, 94),
            fileName = "retouched_portrait.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = w,
            height = h,
            previewBitmap = finalBmp
        )
    }

    /**
     * Offline Fallback Smart Patch / Inpaint Remover for unwanted text/logos/objects when offline.
     */
    suspend fun offlineSmartInpaint(
        source: Bitmap,
        maskMarks: List<HealSpot>
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val minDim = min(w, h).toFloat()
        maskMarks.forEach { m ->
            healCircularRegion(
                px, w, h,
                (m.xFrac * w).roundToInt(),
                (m.yFrac * h).roundToInt(),
                (m.radiusFrac * minDim).roundToInt().coerceIn(8, 120)
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        ProcessedOutput(
            bytes = CompressionEngine.encode(out, Bitmap.CompressFormat.JPEG, 92),
            fileName = "inpainted_offline.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = w,
            height = h,
            previewBitmap = out
        )
    }

    /**
     * Offline Fallback 2x / 4x Bicubic Upscale + Unsharp Mask clarity boost.
     */
    suspend fun offlineUpscaleAndUnblur(
        source: Bitmap,
        scaleFactor: Int = 2,
        sharpenAmount: Float = 0.75f
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val safeFactor = if (scaleFactor >= 4) 4 else 2
        val maxOut = 2880
        var targetW = source.width * safeFactor
        var targetH = source.height * safeFactor
        if (max(targetW, targetH) > maxOut) {
            val clamp = maxOut.toFloat() / max(targetW, targetH)
            targetW = (targetW * clamp).roundToInt()
            targetH = (targetH * clamp).roundToInt()
        }
        val upscaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        val sharpened = EffectsEngine.applySharpen(upscaled, sharpenAmount.coerceIn(0.2f, 1.4f))
        ProcessedOutput(
            bytes = CompressionEngine.encode(sharpened, Bitmap.CompressFormat.JPEG, 94),
            fileName = "upscaled_${safeFactor}x_offline.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = sharpened.width,
            height = sharpened.height,
            previewBitmap = sharpened
        )
    }

    private fun healCircularRegion(px: IntArray, w: Int, h: Int, cx: Int, cy: Int, r: Int) {
        val innerR = r.coerceAtLeast(3)
        val outerR = (r * 1.45f).roundToInt().coerceAtLeast(innerR + 3)
        var sr = 0L; var sg = 0L; var sb = 0L; var count = 0L

        // Sample average color from surrounding clean ring
        val y0 = (cy - outerR).coerceAtLeast(0)
        val y1 = (cy + outerR).coerceAtMost(h - 1)
        val x0 = (cx - outerR).coerceAtLeast(0)
        val x1 = (cx + outerR).coerceAtMost(w - 1)
        for (y in y0..y1) {
            val dy = y - cy
            for (x in x0..x1) {
                val dx = x - cx
                val d2 = dx * dx + dy * dy
                if (d2 in (innerR * innerR)..(outerR * outerR)) {
                    val c = px[y * w + x]
                    sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c)
                    count++
                }
            }
        }
        if (count == 0L) return
        val avgR = (sr / count).toFloat()
        val avgG = (sg / count).toFloat()
        val avgB = (sb / count).toFloat()

        // Smoothly feather healed fill toward the edge
        val fy0 = (cy - innerR).coerceAtLeast(0)
        val fy1 = (cy + innerR).coerceAtMost(h - 1)
        val fx0 = (cx - innerR).coerceAtLeast(0)
        val fx1 = (cx + innerR).coerceAtMost(w - 1)
        val rF = innerR.toFloat()
        for (y in fy0..fy1) {
            val dy = y - cy
            for (x in fx0..fx1) {
                val dx = x - cx
                val dist = sqrt((dx * dx + dy * dy).toFloat())
                if (dist <= rF) {
                    val c = px[y * w + x]
                    val weight = (1f - (dist / rF)).pow(0.65f).coerceIn(0f, 1f)
                    val nr = (Color.red(c) * (1f - weight) + avgR * weight).roundToInt().coerceIn(0, 255)
                    val ng = (Color.green(c) * (1f - weight) + avgG * weight).roundToInt().coerceIn(0, 255)
                    val nb = (Color.blue(c) * (1f - weight) + avgB * weight).roundToInt().coerceIn(0, 255)
                    px[y * w + x] = Color.rgb(nr, ng, nb)
                }
            }
        }
    }
}
