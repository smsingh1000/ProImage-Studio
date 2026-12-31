package com.example.engine

import android.graphics.*
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object IndianIdEngine {

    val expandedExamPresets = listOf(
        // NEET
        GovtPreset("neet_photo", "NEET Passport Photo", 35f, 45f, 200, 200, "3.5×4.5 cm • 10–200 KB"),
        GovtPreset("neet_postcard", "NEET Postcard 4×6\"", 101.6f, 152.4f, 200, 200, "4×6 inch • 10–200 KB"),
        GovtPreset("neet_sig", "NEET Signature", 40f, 20f, 200, 30, "4×2 cm • 4–30 KB"),
        // JEE
        GovtPreset("jee_photo", "JEE Main Photo", 35f, 45f, 200, 200, "3.5×4.5 cm • 10–200 KB"),
        GovtPreset("jee_sig", "JEE Main Signature", 40f, 20f, 200, 30, "4×2 cm • 4–30 KB"),
        // GATE
        GovtPreset("gate_photo", "GATE Photo (480×640)", 40.6f, 54.2f, 300, 200, "480×640 px • ≤200 KB"),
        GovtPreset("gate_sig", "GATE Signature (560×160)", 47.4f, 13.5f, 300, 150, "560×160 px • ≤150 KB"),
        // IBPS / SBI
        GovtPreset("ibps_photo", "IBPS / SBI Photo", 45f, 35f, 200, 50, "200×230 px • 20–50 KB"),
        GovtPreset("ibps_sig", "IBPS / SBI Signature", 35f, 15f, 102, 20, "140×60 px • 10–20 KB"),
        GovtPreset("ibps_thumb", "IBPS Left Thumb Impr.", 30f, 30f, 203, 50, "240×240 px • 20–50 KB"),
        GovtPreset("ibps_decl", "IBPS Handwritten Decl.", 100f, 50f, 203, 100, "800×400 px • 50–100 KB"),
        // RRB
        GovtPreset("rrb_photo", "RRB Railway Photo", 35f, 45f, 200, 70, "35×45 mm • 30–70 KB"),
        GovtPreset("rrb_sig", "RRB Signature", 50f, 20f, 200, 40, "50×20 mm • 10–40 KB"),
        // State Police
        GovtPreset("police_photo", "State Police Photo", 35f, 45f, 200, 50, "35×45 mm • ≤50 KB"),
        GovtPreset("police_sig", "State Police Signature", 40f, 20f, 200, 20, "40×20 mm • ≤20 KB")
    )

    /**
     * Removes gray/yellow paper shadows from a photo of a handwritten signature using a fast
     * integral-image adaptive local mean threshold + ink contrast boost.
     */
    suspend fun cleanSignaturePaper(
        source: Bitmap,
        sensitivity: Int = 18,      // 5..45 (higher removes more shadow)
        transparentBg: Boolean = false,
        darkInkColor: Int = Color.rgb(18, 24, 38),
        targetJpgKb: Int? = null    // e.g. 18 for 10-20KB JPG
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // Build grayscale buffer & integral image for O(1) local mean per pixel
        val gray = IntArray(w * h)
        val integral = LongArray((w + 1) * (h + 1))
        val stride = w + 1
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                val c = pixels[y * w + x]
                val lum = ((0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c))).roundToInt()
                gray[y * w + x] = lum
                rowSum += lum
                integral[(y + 1) * stride + (x + 1)] = integral[y * stride + (x + 1)] + rowSum
            }
        }

        val radius = (min(w, h) / 18).coerceIn(10, 44)
        val outPixels = IntArray(w * h)
        val inkR = Color.red(darkInkColor)
        val inkG = Color.green(darkInkColor)
        val inkB = Color.blue(darkInkColor)
        val threshOffset = sensitivity.coerceIn(5, 50)

        for (y in 0 until h) {
            val y0 = max(0, y - radius)
            val y1 = min(h - 1, y + radius)
            for (x in 0 until w) {
                val x0 = max(0, x - radius)
                val x1 = min(w - 1, x + radius)
                val count = ((x1 - x0 + 1) * (y1 - y0 + 1)).toLong()
                val sum = integral[(y1 + 1) * stride + (x1 + 1)] -
                    integral[y0 * stride + (x1 + 1)] -
                    integral[(y1 + 1) * stride + x0] +
                    integral[y0 * stride + x0]
                val localMean = (sum / count).toInt()
                val lum = gray[y * w + x]
                val diff = localMean - lum

                if (diff > threshOffset) {
                    // Crisp darkened ink with smooth anti-aliased strength
                    val inkStrength = ((diff - threshOffset) / 28f).coerceIn(0.35f, 1f)
                    if (transparentBg) {
                        outPixels[y * w + x] = Color.argb((inkStrength * 255).roundToInt(), inkR, inkG, inkB)
                    } else {
                        val inv = 1f - inkStrength
                        val r = (inkR * inkStrength + 255 * inv).roundToInt().coerceIn(0, 255)
                        val g = (inkG * inkStrength + 255 * inv).roundToInt().coerceIn(0, 255)
                        val b = (inkB * inkStrength + 255 * inv).roundToInt().coerceIn(0, 255)
                        outPixels[y * w + x] = Color.rgb(r, g, b)
                    }
                } else {
                    outPixels[y * w + x] = if (transparentBg) Color.TRANSPARENT else Color.WHITE
                }
            }
        }

        val cleaned = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        cleaned.setPixels(outPixels, 0, w, 0, 0, w, h)

        when {
            transparentBg -> ProcessedOutput(
                bytes = CompressionEngine.encode(cleaned, Bitmap.CompressFormat.PNG, 100),
                fileName = "clean_signature.png",
                mimeType = "image/png",
                formatLabel = "PNG",
                width = w,
                height = h,
                previewBitmap = cleaned
            )
            targetJpgKb != null -> CompressionEngine.compressToTargetBytes(
                bitmap = cleaned,
                targetBytes = targetJpgKb * 1024,
                format = "JPG",
                dpi = 300
            ).copy(fileName = "clean_signature_${targetJpgKb}kb.jpg")
            else -> {
                val raw = CompressionEngine.encode(cleaned, Bitmap.CompressFormat.JPEG, 95)
                val withDpi = DpiEngine.setJpegDpi(raw, 300)
                ProcessedOutput(
                    bytes = withDpi,
                    fileName = "clean_signature.jpg",
                    mimeType = "image/jpeg",
                    formatLabel = "JPG",
                    width = w,
                    height = h,
                    dpi = 300,
                    previewBitmap = cleaned
                )
            }
        }
    }

    /**
     * Merges Front & Back of Indian ID cards (Aadhaar / PAN / Voter ID / DL) side-by-side or stacked
     * onto a clean A4 or card-sized canvas, exporting as JPG or printable PDF.
     */
    suspend fun mergeIdFrontBack(
        front: Bitmap,
        back: Bitmap?,
        sideBySide: Boolean,
        useA4Canvas: Boolean,
        addBorder: Boolean,
        exportAsPdf: Boolean
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val canvasW = if (useA4Canvas) 1654 else 1400
        val canvasH = if (useA4Canvas) 2339 else if (sideBySide) 620 else 1120
        val out = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)

        val margin = (canvasW * 0.05f).roundToInt()
        val gap = (canvasW * 0.03f).roundToInt()
        val cardAspect = 85.6f / 54f // Standard ISO ID-1 (Aadhaar / PAN / DL)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(185, 192, 204)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        val rects = if (back == null) {
            val w = (canvasW - margin * 2).toFloat()
            val h = min(w / cardAspect, (canvasH - margin * 2).toFloat())
            val actualW = h * cardAspect
            val l = (canvasW - actualW) / 2f
            val t = (canvasH - h) / 2f
            listOf(RectF(l, t, l + actualW, t + h))
        } else if (sideBySide) {
            val availW = (canvasW - margin * 2 - gap) / 2f
            val h = min(availW / cardAspect, (canvasH - margin * 2).toFloat())
            val w = h * cardAspect
            val totalW = w * 2 + gap
            val startX = (canvasW - totalW) / 2f
            val topY = if (useA4Canvas) margin * 2f else (canvasH - h) / 2f
            listOf(
                RectF(startX, topY, startX + w, topY + h),
                RectF(startX + w + gap, topY, startX + w * 2 + gap, topY + h)
            )
        } else {
            val maxW = (canvasW - margin * 2).toFloat()
            val maxH = (canvasH - margin * 2 - gap) / 2f
            val h = min(maxW / cardAspect, maxH)
            val w = h * cardAspect
            val left = (canvasW - w) / 2f
            val startY = if (useA4Canvas) margin * 1.8f else (canvasH - (h * 2 + gap)) / 2f
            listOf(
                RectF(left, startY, left + w, startY + h),
                RectF(left, startY + h + gap, left + w, startY + h * 2 + gap)
            )
        }

        val items = if (back != null) listOf(front, back) else listOf(front)
        val fitPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        items.forEachIndexed { idx, bmp ->
            val dst = rects[idx]
            val fit = min(dst.width() / bmp.width, dst.height() / bmp.height)
            val dw = bmp.width * fit
            val dh = bmp.height * fit
            val inner = RectF(
                dst.centerX() - dw / 2f,
                dst.centerY() - dh / 2f,
                dst.centerX() + dw / 2f,
                dst.centerY() + dh / 2f
            )
            c.drawBitmap(bmp, null, inner, fitPaint)
            if (addBorder) {
                c.drawRoundRect(dst, 14f, 14f, borderPaint)
            }
        }

        if (exportAsPdf) {
            val pdf = PdfDocument()
            val pw = if (useA4Canvas) 595 else 595
            val ph = if (useA4Canvas) 842 else (595f * canvasH / canvasW).roundToInt()
            val info = PdfDocument.PageInfo.Builder(pw, ph, 1).create()
            val page = pdf.startPage(info)
            page.canvas.drawBitmap(out, null, Rect(0, 0, pw, ph), fitPaint)
            pdf.finishPage(page)
            val baos = ByteArrayOutputStream()
            pdf.writeTo(baos)
            pdf.close()
            ProcessedOutput(
                bytes = baos.toByteArray(),
                fileName = "id_card_front_back.pdf",
                mimeType = "application/pdf",
                formatLabel = "PDF",
                width = canvasW,
                height = canvasH,
                previewBitmap = out
            )
        } else {
            val raw = CompressionEngine.encode(out, Bitmap.CompressFormat.JPEG, 92)
            val withDpi = DpiEngine.setJpegDpi(raw, 200)
            ProcessedOutput(
                bytes = withDpi,
                fileName = "id_card_front_back.jpg",
                mimeType = "image/jpeg",
                formatLabel = "JPG",
                width = canvasW,
                height = canvasH,
                dpi = 200,
                previewBitmap = out
            )
        }
    }
}
