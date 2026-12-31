package com.example.engine

import android.graphics.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CropShape(val label: String) {
    RECT("Rectangle"),
    CIRCLE("Circle PNG"),
    ROUNDED("Rounded"),
    DIAMOND("Diamond"),
    HEXAGON("Hexagon"),
    HEART("Heart"),
    FREEHAND("Freehand Lasso")
}

enum class SocialPreset(val label: String, val w: Int, val h: Int, val useBlurByDefault: Boolean) {
    IG_NO_CROP("IG No-Crop 1:1", 1080, 1080, true),
    WHATSAPP_DP("WhatsApp DP", 1080, 1080, true),
    FB_PROFILE("Facebook Profile", 1080, 1080, false),
    YT_BANNER("YouTube Banner", 2560, 1440, true)
}

object TransformEngine {

    suspend fun transformAndCrop(
        source: Bitmap,
        leftFrac: Float,
        topFrac: Float,
        rightFrac: Float,
        bottomFrac: Float,
        rotate90Steps: Int,
        straightenDegrees: Float,
        flipH: Boolean,
        flipV: Boolean,
        mirrorMode: Boolean,
        shape: CropShape,
        cornerRadiusFrac: Float,
        freehandPolygon: List<PointF> = emptyList()
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        // 1. Apply rotation, straighten, flip
        val totalAngle = (rotate90Steps % 4) * 90f + straightenDegrees
        val matrix = Matrix()
        matrix.postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        if (totalAngle != 0f) matrix.postRotate(totalAngle)

        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

        val working = if (mirrorMode) {
            val m = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(m)
            val half = rotated.width / 2
            c.drawBitmap(rotated, Rect(0, 0, half, rotated.height), Rect(0, 0, half, rotated.height), null)
            val flipMatrix = Matrix().apply {
                preScale(-1f, 1f)
                postTranslate(rotated.width.toFloat(), 0f)
            }
            c.save()
            c.clipRect(half, 0, rotated.width, rotated.height)
            c.drawBitmap(rotated, flipMatrix, null)
            c.restore()
            m
        } else {
            rotated
        }

        // 2. Normalized crop rect
        val l = (leftFrac.coerceIn(0f, 0.9f) * working.width).roundToInt()
        val t = (topFrac.coerceIn(0f, 0.9f) * working.height).roundToInt()
        val r = (rightFrac.coerceIn(leftFrac + 0.05f, 1f) * working.width).roundToInt()
        val b = (bottomFrac.coerceIn(topFrac + 0.05f, 1f) * working.height).roundToInt()
        val cw = (r - l).coerceAtLeast(16)
        val ch = (b - t).coerceAtLeast(16)
        val cropped = Bitmap.createBitmap(working, l, t, cw, ch)

        // 3. Apply shape mask if transparent PNG shape requested
        val finalBmp = if (shape == CropShape.RECT) {
            cropped
        } else if (shape == CropShape.FREEHAND && freehandPolygon.size >= 3) {
            applyShapeMask(working, shape, cornerRadiusFrac, freehandPolygon)
        } else {
            applyShapeMask(cropped, shape, cornerRadiusFrac, freehandPolygon)
        }

        val isPng = shape != CropShape.RECT
        val bytes = if (isPng) {
            CompressionEngine.encode(finalBmp, Bitmap.CompressFormat.PNG, 100)
        } else {
            CompressionEngine.encode(finalBmp, Bitmap.CompressFormat.JPEG, 94)
        }
        ProcessedOutput(
            bytes = bytes,
            fileName = if (isPng) "cropped_${shape.name.lowercase()}.png" else "cropped.jpg",
            mimeType = if (isPng) "image/png" else "image/jpeg",
            formatLabel = if (isPng) "PNG" else "JPG",
            width = finalBmp.width,
            height = finalBmp.height,
            previewBitmap = finalBmp
        )
    }

    private fun applyShapeMask(
        src: Bitmap,
        shape: CropShape,
        radiusFrac: Float,
        freehandPolygon: List<PointF> = emptyList()
    ): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = Path()

        when (shape) {
            CropShape.CIRCLE -> {
                val side = min(w, h) / 2f
                path.addCircle(w / 2f, h / 2f, side, Path.Direction.CW)
            }
            CropShape.ROUNDED -> {
                val rad = min(w, h) * 0.5f * radiusFrac.coerceIn(0.02f, 1f)
                path.addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), rad, rad, Path.Direction.CW)
            }
            CropShape.DIAMOND -> {
                path.moveTo(w / 2f, 0f)
                path.lineTo(w.toFloat(), h / 2f)
                path.lineTo(w / 2f, h.toFloat())
                path.lineTo(0f, h / 2f)
                path.close()
            }
            CropShape.HEXAGON -> {
                val cx = w / 2f
                val cy = h / 2f
                val rad = min(w, h) / 2f
                for (i in 0 until 6) {
                    val angle = Math.toRadians((60 * i - 30).toDouble())
                    val px = cx + (rad * cos(angle)).toFloat()
                    val py = cy + (rad * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
            CropShape.HEART -> {
                val cx = w / 2f
                val wf = w.toFloat()
                val hf = h.toFloat()
                path.moveTo(cx, hf * 0.90f)
                path.cubicTo(wf * 0.05f, hf * 0.62f, wf * 0.02f, hf * 0.16f, cx, hf * 0.30f)
                path.cubicTo(wf * 0.98f, hf * 0.16f, wf * 0.95f, hf * 0.62f, cx, hf * 0.90f)
                path.close()
            }
            CropShape.FREEHAND -> {
                if (freehandPolygon.size >= 3) {
                    path.moveTo(freehandPolygon[0].x * w, freehandPolygon[0].y * h)
                    for (i in 1 until freehandPolygon.size) {
                        path.lineTo(freehandPolygon[i].x * w, freehandPolygon[i].y * h)
                    }
                    path.close()
                } else {
                    path.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW)
                }
            }
            CropShape.RECT -> path.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW)
        }

        canvas.drawPath(path, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    suspend fun splitIntoGridZip(
        source: Bitmap,
        rows: Int,
        cols: Int
    ): Pair<ProcessedOutput, List<Bitmap>> = withContext(Dispatchers.Default) {
        val safeR = rows.coerceIn(1, 6)
        val safeC = cols.coerceIn(1, 6)
        val tileW = (source.width / safeC).coerceAtLeast(16)
        val tileH = (source.height / safeR).coerceAtLeast(16)
        val entries = mutableListOf<Pair<String, ByteArray>>()
        val tiles = mutableListOf<Bitmap>()

        for (r in 0 until safeR) {
            for (c in 0 until safeC) {
                val tile = Bitmap.createBitmap(source, c * tileW, r * tileH, tileW, tileH)
                tiles.add(tile)
                val bytes = CompressionEngine.encode(tile, Bitmap.CompressFormat.JPEG, 92)
                entries.add("grid_r${r + 1}_c${c + 1}.jpg" to bytes)
            }
        }
        val zipBytes = ImageIo.createZip(entries)
        val output = ProcessedOutput(
            bytes = zipBytes,
            fileName = "ig_grid_${safeR}x${safeC}.zip",
            mimeType = "application/zip",
            formatLabel = "ZIP",
            width = tileW,
            height = tileH,
            previewBitmap = tiles.firstOrNull(),
            extraCount = tiles.size
        )
        output to tiles
    }

    suspend fun generateSocialPreset(
        source: Bitmap,
        preset: SocialPreset,
        useBlurBackground: Boolean,
        solidBgColor: Int
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(preset.w, preset.h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        if (useBlurBackground) {
            val bg = PassportEngine.centerCropBitmap(source, preset.w / 4, preset.h / 4)
            val blurredSmall = EffectsEngine.fastStackBlur(bg, 16)
            val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(blurredSmall, null, Rect(0, 0, preset.w, preset.h), bgPaint)
            canvas.drawColor(Color.argb(40, 0, 0, 0))
        } else {
            canvas.drawColor(solidBgColor)
        }

        // Fit foreground without cropping
        val scale = min(preset.w.toFloat() / source.width, preset.h.toFloat() / source.height)
        val drawW = source.width * scale
        val drawH = source.height * scale
        val left = (preset.w - drawW) / 2f
        val top = (preset.h - drawH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), paint)

        val bytes = CompressionEngine.encode(out, Bitmap.CompressFormat.JPEG, 92)
        ProcessedOutput(
            bytes = bytes,
            fileName = "${preset.name.lowercase()}.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = preset.w,
            height = preset.h,
            previewBitmap = out
        )
    }
}
