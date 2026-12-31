package com.example.engine

import android.graphics.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

data class GovtPreset(
    val id: String,
    val label: String,
    val widthMm: Float,
    val heightMm: Float,
    val dpi: Int,
    val targetKbMax: Int?,
    val subtitle: String
)

object PassportEngine {

    val passportSizes = listOf(
        GovtPreset("pp_35x45", "Passport 3.5×4.5 cm", 35f, 45f, 300, null, "413×531 px • 300 DPI"),
        GovtPreset("pp_35x45_eu", "35×45 mm (Visa)", 35f, 45f, 300, 100, "35×45 mm • ≤100 KB"),
        GovtPreset("pp_2x2", "2×2 inch (US/India)", 50.8f, 50.8f, 300, 240, "600×600 px • 300 DPI"),
        GovtPreset("photo_3x4_in", "3×4 Inch Photo", 76.2f, 101.6f, 300, null, "900×1200 px • 300 DPI"),
        GovtPreset("photo_4x6_in", "4×6 Inch Print", 101.6f, 152.4f, 300, null, "1200×1800 px • 300 DPI"),
        GovtPreset("photo_600sq", "600×600 px Square", 50.8f, 50.8f, 300, 240, "600×600 px • 1:1 Ratio"),
        GovtPreset("square_crop", "Square Crop (1:1)", 84.7f, 84.7f, 300, null, "1000×1000 px • 1:1 Crop"),
        GovtPreset("crop_png_sq", "Crop PNG (Lossless)", 84.7f, 84.7f, 300, null, "1000×1000 px • PNG")
    )

    val examPresets = listOf(
        GovtPreset("ssc_photo", "SSC Photo", 35f, 45f, 200, 50, "3.5×4.5 cm • 20–50 KB"),
        GovtPreset("ssc_sig", "SSC Signature", 40f, 20f, 200, 20, "4×2 cm • 10–20 KB"),
        GovtPreset("upsc_photo", "UPSC Photo", 35f, 45f, 300, 300, "550×550+ • ≤300 KB"),
        GovtPreset("psc_photo", "State PSC Photo", 35f, 45f, 200, 50, "3.5×4.5 cm • ≤50 KB"),
        GovtPreset("pan_photo", "PAN Card Photo", 25f, 35f, 200, 50, "3.5×2.5 cm • 200 DPI"),
        GovtPreset("pan_sig_300", "PAN Sig (6×2 cm)", 60f, 20f, 300, 20, "6×2 cm • 300 DPI • ≤20 KB"),
        GovtPreset("pan_sig_50", "PAN Sig (50×20 mm)", 50f, 20f, 300, 20, "50×20 mm • 10–20 KB")
    )

    suspend fun renderGovtPreset(source: Bitmap, preset: GovtPreset): ProcessedOutput =
        withContext(Dispatchers.Default) {
            val targetW = DpiEngine.convertToPx(preset.widthMm, ResizeUnit.MM, preset.dpi).coerceAtLeast(100)
            val targetH = DpiEngine.convertToPx(preset.heightMm, ResizeUnit.MM, preset.dpi).coerceAtLeast(60)
            val fitted = centerCropBitmap(source, targetW, targetH)
            if (preset.id == "crop_png_sq") {
                val pngBytes = CompressionEngine.encode(fitted, Bitmap.CompressFormat.PNG, 100)
                val withDpi = DpiEngine.setPngDpi(pngBytes, preset.dpi)
                ProcessedOutput(
                    bytes = withDpi,
                    fileName = "${preset.id}_${preset.dpi}dpi.png",
                    mimeType = "image/png",
                    formatLabel = "PNG",
                    width = fitted.width,
                    height = fitted.height,
                    dpi = preset.dpi,
                    previewBitmap = fitted
                )
            } else if (preset.targetKbMax != null) {
                val out = CompressionEngine.compressToTargetBytes(
                    bitmap = fitted,
                    targetBytes = preset.targetKbMax * 1024,
                    format = "JPG",
                    dpi = preset.dpi
                )
                out.copy(fileName = "${preset.id}_${preset.dpi}dpi.jpg")
            } else {
                val raw = CompressionEngine.encode(fitted, Bitmap.CompressFormat.JPEG, 95)
                val withDpi = DpiEngine.setJpegDpi(raw, preset.dpi)
                ProcessedOutput(
                    bytes = withDpi,
                    fileName = "${preset.id}_${preset.dpi}dpi.jpg",
                    mimeType = "image/jpeg",
                    formatLabel = "JPG",
                    width = fitted.width,
                    height = fitted.height,
                    dpi = preset.dpi,
                    previewBitmap = fitted
                )
            }
        }

    /**
     * Generates a genuine printable A4 sheet (2480×3508 px @ 300 DPI) auto-arranging passport copies
     * with light gray dashed cut lines.
     */
    suspend fun generateA4Sheet(
        source: Bitmap,
        preset: GovtPreset,
        copies: Int,
        addCutLines: Boolean,
        dpi: Int = 300
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val scaleForMemory = if (dpi > 200) 200f / 300f else 1f
        val sheetDpi = if (dpi > 200) 200 else dpi
        val sheetW = DpiEngine.convertToPx(210f, ResizeUnit.MM, sheetDpi)
        val sheetH = DpiEngine.convertToPx(297f, ResizeUnit.MM, sheetDpi)

        val photoW = DpiEngine.convertToPx(preset.widthMm, ResizeUnit.MM, sheetDpi)
        val photoH = DpiEngine.convertToPx(preset.heightMm, ResizeUnit.MM, sheetDpi)
        val gap = (4f / 25.4f * sheetDpi).roundToInt().coerceAtLeast(10)
        val margin = (8f / 25.4f * sheetDpi).roundToInt().coerceAtLeast(24)

        val cropped = centerCropBitmap(source, photoW, photoH)
        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)

        val cols = ((sheetW - margin * 2 + gap) / (photoW + gap)).coerceAtLeast(1)
        val maxRows = ((sheetH - margin * 2 + gap) / (photoH + gap)).coerceAtLeast(1)
        val total = copies.coerceIn(1, cols * maxRows)

        val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(175, 182, 194)
            style = Paint.Style.STROKE
            strokeWidth = (1.5f * scaleForMemory).coerceAtLeast(1.5f)
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(215, 220, 228)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }

        for (i in 0 until total) {
            val r = i / cols
            val c = i % cols
            val left = margin + c * (photoW + gap)
            val top = margin + r * (photoH + gap)
            canvas.drawBitmap(cropped, left.toFloat(), top.toFloat(), null)
            canvas.drawRect(
                left.toFloat(),
                top.toFloat(),
                (left + photoW).toFloat(),
                (top + photoH).toFloat(),
                if (addCutLines) cutPaint else borderPaint
            )
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 130, 145)
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "ProImage Studio • A4 Print Sheet (${preset.label} × $total)",
            sheetW / 2f,
            sheetH - margin * 0.45f,
            footerPaint
        )

        val raw = CompressionEngine.encode(sheet, Bitmap.CompressFormat.JPEG, 92)
        val withDpi = DpiEngine.setJpegDpi(raw, sheetDpi)
        ProcessedOutput(
            bytes = withDpi,
            fileName = "passport_a4_${total}copies.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = sheetW,
            height = sheetH,
            dpi = sheetDpi,
            previewBitmap = sheet
        )
    }

    /**
     * Adds a clean white bottom strip displaying Name & Date/DOB on photo.
     */
    suspend fun addNameAndDateStrip(
        source: Bitmap,
        name: String,
        dateText: String,
        fontScalePercent: Float,
        isBold: Boolean,
        dpi: Int = 200
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val stripH = ((h * (0.14f + (fontScalePercent - 1f) * 0.04f)).roundToInt())
            .coerceIn(54, (h * 0.35f).roundToInt())

        val result = Bitmap.createBitmap(w, h + stripH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)

        val linePaint = Paint().apply {
            color = Color.rgb(220, 224, 232)
            strokeWidth = 2f
        }
        canvas.drawLine(0f, h.toFloat(), w.toFloat(), h.toFloat(), linePaint)

        val hasName = name.isNotBlank()
        val hasDate = dateText.isNotBlank()
        val baseSize = (stripH * 0.36f * fontScalePercent).coerceIn(14f, min(w * 0.14f, stripH * 0.48f))

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, if (isBold) Typeface.BOLD else Typeface.NORMAL)
            textSize = baseSize
        }

        // Auto-fit long names inside width
        val maxTextWidth = w * 0.92f
        val longest = listOf(name.trim(), dateText.trim()).maxByOrNull { textPaint.measureText(it) }.orEmpty()
        if (longest.isNotEmpty() && textPaint.measureText(longest) > maxTextWidth) {
            textPaint.textSize = (textPaint.textSize * maxTextWidth / textPaint.measureText(longest)).coerceAtLeast(10f)
        }

        val fm = textPaint.fontMetrics
        val centerOffset = -(fm.ascent + fm.descent) / 2f
        when {
            hasName && hasDate -> {
                canvas.drawText(name.trim().uppercase(), w / 2f, h + stripH * 0.34f + centerOffset, textPaint)
                canvas.drawText(dateText.trim(), w / 2f, h + stripH * 0.72f + centerOffset, textPaint)
            }
            hasName -> {
                canvas.drawText(name.trim().uppercase(), w / 2f, h + stripH * 0.50f + centerOffset, textPaint)
            }
            hasDate -> {
                canvas.drawText(dateText.trim(), w / 2f, h + stripH * 0.50f + centerOffset, textPaint)
            }
        }

        val raw = CompressionEngine.encode(result, Bitmap.CompressFormat.JPEG, 94)
        val withDpi = DpiEngine.setJpegDpi(raw, dpi)
        ProcessedOutput(
            bytes = withDpi,
            fileName = "photo_name_date.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = result.width,
            height = result.height,
            dpi = dpi,
            previewBitmap = result
        )
    }

    fun centerCropBitmap(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val srcRatio = source.width.toFloat() / source.height
        val dstRatio = targetW.toFloat() / targetH
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (source.height * dstRatio).roundToInt()
            val x = (source.width - cropW) / 2
            Rect(x, 0, x + cropW, source.height)
        } else {
            val cropH = (source.width / dstRatio).roundToInt()
            val y = (source.height - cropH) / 2
            Rect(0, y, source.width, y + cropH)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, Rect(0, 0, targetW, targetH), paint)
        return out
    }
}
