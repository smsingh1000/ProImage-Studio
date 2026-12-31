package com.example.engine

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.google.zxing.*
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SampledPixelColor(
    val colorInt: Int,
    val hex: String,
    val rgb: String,
    val hsl: String
)

enum class ArtisticStyle(val label: String) {
    PENCIL_SKETCH("Pencil Sketch"),
    SEPIA("Sepia"),
    VINTAGE("Vintage"),
    VIGNETTE("Vignette"),
    ASCII_ART("ASCII Art")
}

object CreativeLabEngine {

    fun inspectColor(colorInt: Int): SampledPixelColor {
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val l = (maxC + minC) / 2f
        val d = maxC - minC
        val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
        val h = when {
            d == 0f -> 0f
            maxC == rf -> 60f * (((gf - bf) / d) % 6f)
            maxC == gf -> 60f * (((bf - rf) / d) + 2f)
            else -> 60f * (((rf - gf) / d) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        return SampledPixelColor(
            colorInt = Color.rgb(r, g, b),
            hex = String.format(Locale.US, "#%02X%02X%02X", r, g, b),
            rgb = "rgb($r, $g, $b)",
            hsl = "hsl(${h.roundToInt()}°, ${(s * 100).roundToInt()}%, ${(l * 100).roundToInt()}%)"
        )
    }

    suspend fun replaceColor(
        source: Bitmap,
        targetSrcColor: Int,
        replacementColor: Int,
        tolerance: Int
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val sr = Color.red(targetSrcColor)
        val sg = Color.green(targetSrcColor)
        val sb = Color.blue(targetSrcColor)
        val rr = Color.red(replacementColor)
        val rg = Color.green(replacementColor)
        val rb = Color.blue(replacementColor)
        val tolSq = (tolerance.coerceIn(5, 160) * 1.9f).let { it * it }

        for (i in pixels.indices) {
            val c = pixels[i]
            val dr = Color.red(c) - sr
            val dg = Color.green(c) - sg
            val db = Color.blue(c) - sb
            if (dr * dr + dg * dg + db * db <= tolSq) {
                pixels[i] = Color.argb(Color.alpha(c), rr, rg, rb)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        wrapJpeg(out, "color_replaced.jpg")
    }

    suspend fun applyArtisticFilter(
        source: Bitmap,
        style: ArtisticStyle,
        intensity: Float = 0.7f
    ): Pair<ProcessedOutput, String?> = withContext(Dispatchers.Default) {
        when (style) {
            ArtisticStyle.PENCIL_SKETCH -> {
                val gray = EffectsEngine.applyColorMatrix(source, 0f, 1.15f, 0f, grayscale = true, invert = false)
                val inverted = EffectsEngine.applyColorMatrix(gray, 0f, 1f, 0f, grayscale = true, invert = true)
                val blurred = EffectsEngine.fastStackBlur(inverted, (intensity * 10f).roundToInt().coerceIn(3, 14))
                val w = source.width
                val h = source.height
                val gPx = IntArray(w * h)
                val bPx = IntArray(w * h)
                gray.getPixels(gPx, 0, w, 0, 0, w, h)
                blurred.getPixels(bPx, 0, w, 0, 0, w, h)
                // Color-Dodge blend produces classic crisp pencil sketch shading
                for (i in gPx.indices) {
                    val base = Color.red(gPx[i])
                    val blend = Color.red(bPx[i])
                    val dodged = if (blend >= 255) 255 else min(255, (base * 255) / (255 - blend).coerceAtLeast(1))
                    gPx[i] = Color.rgb(dodged, dodged, dodged)
                }
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                out.setPixels(gPx, 0, w, 0, 0, w, h)
                wrapJpeg(out, "pencil_sketch.jpg") to null
            }
            ArtisticStyle.SEPIA -> {
                val cm = ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                Canvas(out).drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
                wrapJpeg(out, "sepia_filter.jpg") to null
            }
            ArtisticStyle.VINTAGE -> {
                val cm = ColorMatrix(
                    floatArrayOf(
                        0.92f, 0.18f, 0.05f, 0f, 12f,
                        0.08f, 0.85f, 0.05f, 0f, 8f,
                        0.02f, 0.10f, 0.70f, 0f, 16f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
                applyRadialVignette(c, out.width, out.height, 0.45f)
                wrapJpeg(out, "vintage_filter.jpg") to null
            }
            ArtisticStyle.VIGNETTE -> {
                val out = source.copy(Bitmap.Config.ARGB_8888, true)
                applyRadialVignette(Canvas(out), out.width, out.height, intensity.coerceIn(0.2f, 0.95f))
                wrapJpeg(out, "vignette_filter.jpg") to null
            }
            ArtisticStyle.ASCII_ART -> {
                val chars = "@%#*+=-:. "
                val cols = 64
                val aspect = source.height.toFloat() / source.width
                val rows = (cols * aspect * 0.52f).roundToInt().coerceIn(20, 64)
                val small = Bitmap.createScaledBitmap(source, cols, rows, true)
                val sb = StringBuilder()
                for (y in 0 until rows) {
                    for (x in 0 until cols) {
                        val c = small.getPixel(x, y)
                        val luma = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
                        val idx = ((luma / 255f) * (chars.length - 1)).roundToInt().coerceIn(0, chars.lastIndex)
                        sb.append(chars[idx])
                    }
                    sb.append('\n')
                }
                val asciiText = sb.toString()

                // Render crisp PNG preview of the ASCII text
                val w = 1080
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(226, 232, 240)
                    typeface = Typeface.MONOSPACE
                    textSize = 24f
                }
                val layout = StaticLayout.Builder.obtain(asciiText, 0, asciiText.length, paint, w - 48)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setIncludePad(false)
                    .build()
                val h = (layout.height + 64).coerceAtLeast(300)
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                canvas.drawColor(Color.rgb(11, 15, 26))
                canvas.save()
                canvas.translate(24f, 32f)
                layout.draw(canvas)
                canvas.restore()

                val png = CompressionEngine.encode(out, Bitmap.CompressFormat.PNG, 100)
                val output = ProcessedOutput(
                    bytes = png,
                    fileName = "ascii_art.png",
                    mimeType = "image/png",
                    formatLabel = "PNG",
                    width = w,
                    height = h,
                    previewBitmap = out
                )
                output to asciiText
            }
        }
    }

    private fun applyRadialVignette(canvas: Canvas, w: Int, h: Int, strength: Float) {
        val radius = sqrt((w * w + h * h).toFloat()) * 0.58f
        val shader = RadialGradient(
            w / 2f, h / 2f, radius,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb((strength * 215).roundToInt(), 0, 0, 0)),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.shader = shader })
    }

    suspend fun renderMeme(
        source: Bitmap,
        topText: String,
        bottomText: String,
        fontScale: Float
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val w = out.width
        val h = out.height
        val size = (w * 0.095f * fontScale).coerceIn(22f, 160f)

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = size
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val strokePaint = TextPaint(fillPaint).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.14f).coerceIn(3f, 18f)
            strokeJoin = Paint.Join.ROUND
        }

        if (topText.isNotBlank()) {
            drawOutlinedCaption(c, topText.trim().uppercase(), w, (h * 0.045f), strokePaint, fillPaint, fromBottom = false, totalH = h)
        }
        if (bottomText.isNotBlank()) {
            drawOutlinedCaption(c, bottomText.trim().uppercase(), w, (h * 0.045f), strokePaint, fillPaint, fromBottom = true, totalH = h)
        }
        wrapJpeg(out, "meme.jpg")
    }

    private fun drawOutlinedCaption(
        canvas: Canvas,
        text: String,
        width: Int,
        margin: Float,
        strokePaint: TextPaint,
        fillPaint: TextPaint,
        fromBottom: Boolean,
        totalH: Int
    ) {
        val maxW = (width * 0.90f).roundToInt()
        val tempFill = TextPaint(fillPaint).apply { textAlign = Paint.Align.LEFT }
        val tempStroke = TextPaint(strokePaint).apply { textAlign = Paint.Align.LEFT }
        val fillLayout = StaticLayout.Builder.obtain(text, 0, text.length, tempFill, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val strokeLayout = StaticLayout.Builder.obtain(text, 0, text.length, tempStroke, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val y = if (fromBottom) (totalH - margin - fillLayout.height).coerceAtLeast(0f) else margin
        canvas.save()
        canvas.translate(width * 0.05f, y)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }

    suspend fun generateQrCode(
        payload: String,
        sizePx: Int = 720,
        fgColor: Int = Color.BLACK,
        bgColor: Int = Color.WHITE
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val clean = payload.trim()
        require(clean.isNotEmpty()) { "Enter text, URL, WiFi, or UPI details." }
        val hints = mapOf(EncodeHintType.MARGIN to 2)
        val matrix = QRCodeWriter().encode(clean, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                pixels[y * sizePx + x] = if (matrix.get(x, y)) fgColor else bgColor
            }
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        val png = CompressionEngine.encode(bmp, Bitmap.CompressFormat.PNG, 100)
        ProcessedOutput(
            bytes = png,
            fileName = "qrcode_${sizePx}px.png",
            mimeType = "image/png",
            formatLabel = "PNG",
            width = sizePx,
            height = sizePx,
            previewBitmap = bmp
        )
    }

    suspend fun scanQrFromBitmap(bitmap: Bitmap): String? = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val reader = MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.TRY_HARDER to true))
        }
        return@withContext try {
            reader.decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            try {
                reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source))).text
            } catch (_: Exception) {
                null
            }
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
