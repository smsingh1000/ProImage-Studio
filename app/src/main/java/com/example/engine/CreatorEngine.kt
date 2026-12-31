package com.example.engine

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PaletteSwatch(
    val colorInt: Int,
    val hex: String,
    val rgb: String,
    val percentage: Int
)

object CreatorEngine {

    /**
     * Joins multiple images horizontally/vertically, or merges Photo + Signature cleanly.
     */
    suspend fun joinImages(
        images: List<Bitmap>,
        horizontal: Boolean,
        padding: Int,
        bgColor: Int
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        require(images.isNotEmpty())
        val pad = padding.coerceIn(0, 80)
        val totalW: Int
        val totalH: Int
        if (horizontal) {
            val targetH = images.minOf { it.height }.coerceIn(200, 1200)
            val scaledWidths = images.map { (it.width.toFloat() * targetH / it.height).roundToInt().coerceAtLeast(40) }
            totalW = scaledWidths.sum() + pad * (images.size + 1)
            totalH = targetH + pad * 2
            val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawColor(bgColor)
            var x = pad
            images.forEachIndexed { i, bmp ->
                val sw = scaledWidths[i]
                c.drawBitmap(bmp, null, Rect(x, pad, x + sw, pad + targetH), Paint(Paint.FILTER_BITMAP_FLAG))
                x += sw + pad
            }
            wrapJpeg(out, "joined_horizontal.jpg")
        } else {
            val targetW = images.maxOf { it.width }.coerceIn(300, 1400)
            val scaledHeights = images.map { (it.height.toFloat() * targetW / it.width).roundToInt().coerceAtLeast(40) }
            totalW = targetW + pad * 2
            totalH = scaledHeights.sum() + pad * (images.size + 1)
            val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawColor(bgColor)
            var y = pad
            images.forEachIndexed { i, bmp ->
                val sh = scaledHeights[i]
                c.drawBitmap(bmp, null, Rect(pad, y, pad + targetW, y + sh), Paint(Paint.FILTER_BITMAP_FLAG))
                y += sh + pad
            }
            wrapJpeg(out, "joined_vertical.jpg")
        }
    }

    /**
     * Generates clean grid photo collages (2, 3, 4, or 6 cell layouts).
     */
    suspend fun makeCollage(
        images: List<Bitmap>,
        layoutCount: Int,
        gap: Int,
        bgColor: Int
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val size = 1200
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(bgColor)
        val cols: Int
        val rows: Int
        when (layoutCount) {
            2 -> { cols = 2; rows = 1 }
            3 -> { cols = 3; rows = 1 }
            6 -> { cols = 3; rows = 2 }
            else -> { cols = 2; rows = 2 }
        }
        val safeGap = gap.coerceIn(0, 48)
        val cellW = (size - safeGap * (cols + 1)) / cols
        val cellH = (size - safeGap * (rows + 1)) / rows
        val total = rows * cols
        for (i in 0 until total) {
            val bmp = images[i % images.size]
            val r = i / cols
            val col = i % cols
            val left = safeGap + col * (cellW + safeGap)
            val top = safeGap + r * (cellH + safeGap)
            val cellBmp = PassportEngine.centerCropBitmap(bmp, cellW, cellH)
            c.drawBitmap(cellBmp, left.toFloat(), top.toFloat(), null)
        }
        wrapJpeg(out, "collage_${total}_grid.jpg")
    }

    suspend fun applyWatermarkTextBorder(
        source: Bitmap,
        watermarkText: String,
        opacity: Float,
        angleDegrees: Float,
        tiled: Boolean,
        textSizeSp: Float,
        textColor: Int,
        borderPx: Int,
        borderColor: Int
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val b = borderPx.coerceIn(0, 120)
        val out = Bitmap.createBitmap(source.width + b * 2, source.height + b * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(borderColor)
        c.drawBitmap(source, b.toFloat(), b.toFloat(), null)

        if (watermarkText.isNotBlank()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                alpha = (opacity.coerceIn(0.05f, 1f) * 255).roundToInt()
                textSize = (textSizeSp * (source.width / 420f)).coerceIn(20f, 220f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            c.save()
            c.clipRect(b, b, b + source.width, b + source.height)
            if (tiled) {
                val stepX = (paint.measureText(watermarkText) + paint.textSize * 2.2f).coerceAtLeast(180f)
                val stepY = (paint.textSize * 4.0f).coerceAtLeast(140f)
                val diag = sqrt((out.width * out.width + out.height * out.height).toFloat())
                c.translate(out.width / 2f, out.height / 2f)
                c.rotate(angleDegrees)
                var y = -diag / 2f
                while (y <= diag / 2f) {
                    var x = -diag / 2f
                    while (x <= diag / 2f) {
                        c.drawText(watermarkText, x, y, paint)
                        x += stepX
                    }
                    y += stepY
                }
            } else {
                c.translate(out.width / 2f, out.height / 2f)
                c.rotate(angleDegrees)
                c.drawText(watermarkText, 0f, -(paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f, paint)
            }
            c.restore()
        }
        wrapJpeg(out, "watermarked.jpg")
    }

    suspend fun renderSignature(
        context: Context,
        strokes: List<List<PointF>>,
        typedText: String,
        usePacifico: Boolean,
        inkColor: Int,
        strokeWidth: Float,
        transparentPng: Boolean,
        targetJpgKb: Int? = null
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = 900
        val h = 360
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        if (!transparentPng) c.drawColor(Color.WHITE)

        if (typedText.isNotBlank()) {
            val fontRes = if (usePacifico) R.font.pacifico else R.font.caveat
            val tf = ResourcesCompat.getFont(context, fontRes) ?: Typeface.SERIF
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                typeface = tf
                textAlign = Paint.Align.CENTER
                textSize = if (usePacifico) 128f else 156f
            }
            val measured = paint.measureText(typedText)
            if (measured > w * 0.88f) {
                paint.textSize = paint.textSize * (w * 0.88f / measured)
            }
            val y = h / 2f - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
            c.drawText(typedText, w / 2f, y, paint)
        } else {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                style = Paint.Style.STROKE
                this.strokeWidth = strokeWidth.coerceIn(3f, 22f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            strokes.forEach { pts ->
                if (pts.size < 2) return@forEach
                val path = Path()
                path.moveTo(pts[0].x * w, pts[0].y * h)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    path.quadTo(
                        prev.x * w,
                        prev.y * h,
                        (prev.x + curr.x) * 0.5f * w,
                        (prev.y + curr.y) * 0.5f * h
                    )
                }
                c.drawPath(path, paint)
            }
        }

        if (transparentPng) {
            ProcessedOutput(
                bytes = CompressionEngine.encode(out, Bitmap.CompressFormat.PNG, 100),
                fileName = "signature_transparent.png",
                mimeType = "image/png",
                formatLabel = "PNG",
                width = w,
                height = h,
                previewBitmap = out
            )
        } else {
            val targetKb = (targetJpgKb ?: 18).coerceIn(8, 50)
            CompressionEngine.compressToTargetBytes(out, targetKb * 1024, "JPG", dpi = 300)
                .copy(fileName = "signature_${targetKb}kb.jpg")
        }
    }

    suspend fun renderHandwriting(
        context: Context,
        text: String,
        inkColor: Int,
        linedPaper: Boolean,
        exportAsPdf: Boolean,
        fontSizePx: Float = 44f
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val pageW = 1240
        val pageH = 1754 // A4 aspect
        val out = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.rgb(252, 250, 245))

        val marginLeft = 110f
        val marginTop = 130f
        val lineSpacing = fontSizePx * 1.48f

        if (linedPaper) {
            val rulePaint = Paint().apply {
                color = Color.rgb(198, 214, 236)
                strokeWidth = 2f
            }
            val redMargin = Paint().apply {
                color = Color.rgb(232, 165, 165)
                strokeWidth = 2.5f
            }
            c.drawLine(marginLeft - 24f, 0f, marginLeft - 24f, pageH.toFloat(), redMargin)
            var y = marginTop + fontSizePx * 1.1f
            while (y < pageH - 80f) {
                c.drawLine(0f, y, pageW.toFloat(), y, rulePaint)
                y += lineSpacing
            }
        }

        val tf = ResourcesCompat.getFont(context, R.font.caveat) ?: Typeface.SERIF
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = fontSizePx
            typeface = tf
        }
        val content = text.ifBlank { "Write your notes here..." }
        val maxTextW = (pageW - marginLeft - 64f).roundToInt()
        val layout = StaticLayout.Builder.obtain(content, 0, content.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.48f)
            .setIncludePad(false)
            .build()

        c.save()
        c.translate(marginLeft, marginTop)
        layout.draw(c)
        c.restore()

        if (exportAsPdf) {
            val pdf = PdfDocument()
            val info = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdf.startPage(info)
            page.canvas.drawBitmap(out, null, Rect(0, 0, 595, 842), Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(page)
            val baos = ByteArrayOutputStream()
            pdf.writeTo(baos)
            pdf.close()
            ProcessedOutput(
                bytes = baos.toByteArray(),
                fileName = "handwriting_a4.pdf",
                mimeType = "application/pdf",
                formatLabel = "PDF",
                width = pageW,
                height = pageH,
                previewBitmap = out
            )
        } else {
            wrapJpeg(out, "handwriting_a4.jpg")
        }
    }

    /**
     * Offline LaTeX-style mathematical formula renderer to crisp high-res PNG (zero WebView/CDN needed).
     */
    suspend fun renderMathFormula(
        latexInput: String,
        darkBackground: Boolean
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val formatted = prettifyLatex(latexInput.ifBlank { "E = mc^2" })
        val w = 1200
        val h = 480
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val bg = if (darkBackground) Color.rgb(15, 23, 42) else Color.WHITE
        val fg = if (darkBackground) Color.rgb(241, 245, 249) else Color.rgb(15, 23, 42)
        c.drawColor(bg)

        // Subtle math card frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkBackground) Color.rgb(51, 65, 85) else Color.rgb(226, 232, 240)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        c.drawRoundRect(RectF(24f, 24f, w - 24f, h - 24f), 28f, 28f, framePaint)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            textSize = 76f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
        val measured = paint.measureText(formatted)
        if (measured > w * 0.86f) {
            paint.textSize = (paint.textSize * w * 0.86f / measured).coerceAtLeast(32f)
        }

        val layout = StaticLayout.Builder.obtain(formatted, 0, formatted.length, paint, (w * 0.88f).roundToInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(12f, 1.15f)
            .build()

        c.save()
        c.translate(w * 0.06f, (h - layout.height) / 2f)
        layout.draw(c)
        c.restore()

        ProcessedOutput(
            bytes = CompressionEngine.encode(out, Bitmap.CompressFormat.PNG, 100),
            fileName = "formula.png",
            mimeType = "image/png",
            formatLabel = "PNG",
            width = w,
            height = h,
            previewBitmap = out
        )
    }

    fun prettifyLatex(raw: String): String {
        var s = raw.trim()
        // Handle \frac{a}{b} -> (a) / (b)
        val fracRegex = Regex("""\\frac\{([^}]*)\}\{([^}]*)\}""")
        s = fracRegex.replace(s) { "(${it.groupValues[1]}) / (${it.groupValues[2]})" }
        val sqrtRegex = Regex("""\\sqrt\{([^}]*)\}""")
        s = sqrtRegex.replace(s) { "√(${it.groupValues[1]})" }

        val replacements = listOf(
            "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
            "\\theta" to "θ", "\\lambda" to "λ", "\\mu" to "μ", "\\pi" to "π",
            "\\sigma" to "σ", "\\phi" to "φ", "\\omega" to "ω", "\\Delta" to "Δ",
            "\\Sigma" to "Σ", "\\Omega" to "Ω", "\\sum" to "∑", "\\int" to "∫",
            "\\infty" to "∞", "\\pm" to "±", "\\times" to "×", "\\div" to "÷",
            "\\neq" to "≠", "\\leq" to "≤", "\\geq" to "≥", "\\approx" to "≈",
            "\\rightarrow" to "→", "\\to" to "→", "\\cdot" to "·", "\\partial" to "∂",
            "\\left" to "", "\\right" to "", "{" to "", "}" to ""
        )
        for ((k, v) in replacements) {
            s = s.replace(k, v)
        }
        // Superscripts for common digits/signs
        val supMap = mapOf(
            '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
            '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
            'n' to 'ⁿ', '+' to '⁺', '-' to '⁻'
        )
        s = Regex("""\^([0-9n+\-])""").replace(s) { m ->
            supMap[m.groupValues[1][0]]?.toString() ?: m.value
        }
        val subMap = mapOf(
            '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
            '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉'
        )
        s = Regex("""_([0-9])""").replace(s) { m ->
            subMap[m.groupValues[1][0]]?.toString() ?: m.value
        }
        return s
    }

    /**
     * Extracts top 8 dominant colors via fast quantized histogram bucketing.
     */
    suspend fun extractPalette(bitmap: Bitmap, count: Int = 8): List<PaletteSwatch> =
        withContext(Dispatchers.Default) {
            val scaled = Bitmap.createScaledBitmap(bitmap, 120, 120, false)
            val pixels = IntArray(scaled.width * scaled.height)
            scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)

            // Quantize to 5-bit per channel buckets
            val buckets = HashMap<Int, LongArray>() // key -> [count, sumR, sumG, sumB]
            var validTotal = 0
            for (c in pixels) {
                if (Color.alpha(c) < 128) continue
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                val arr = buckets.getOrPut(key) { LongArray(4) }
                arr[0]++
                arr[1] += r
                arr[2] += g
                arr[3] += b
                validTotal++
            }
            if (scaled !== bitmap) scaled.recycle()
            if (validTotal == 0) return@withContext emptyList()

            buckets.values
                .sortedByDescending { it[0] }
                .take(count)
                .map { arr ->
                    val cnt = arr[0].toFloat()
                    val r = (arr[1] / cnt).roundToInt().coerceIn(0, 255)
                    val g = (arr[2] / cnt).roundToInt().coerceIn(0, 255)
                    val b = (arr[3] / cnt).roundToInt().coerceIn(0, 255)
                    val col = Color.rgb(r, g, b)
                    val pct = max(1, ceil(arr[0] * 100.0 / validTotal).toInt())
                    PaletteSwatch(
                        colorInt = col,
                        hex = String.format("#%02X%02X%02X", r, g, b),
                        rgb = "rgb($r, $g, $b)",
                        percentage = pct
                    )
                }
        }

    private fun wrapJpeg(bmp: Bitmap, fileName: String): ProcessedOutput {
        val bytes = CompressionEngine.encode(bmp, Bitmap.CompressFormat.JPEG, 92)
        return ProcessedOutput(
            bytes = bytes,
            fileName = fileName,
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = bmp.width,
            height = bmp.height,
            previewBitmap = bmp
        )
    }
}
