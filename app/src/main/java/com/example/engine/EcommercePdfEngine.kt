package com.example.engine

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface PdfAnnotation {
    val pageIndex: Int
    data class TextNote(
        override val pageIndex: Int,
        val xFrac: Float,
        val yFrac: Float,
        val text: String,
        val colorInt: Int,
        val sizeFrac: Float = 0.042f
    ) : PdfAnnotation

    data class FreehandStroke(
        override val pageIndex: Int,
        val points: List<PointF>,
        val colorInt: Int,
        val strokeWidthFrac: Float = 0.008f
    ) : PdfAnnotation

    data class ShapeBox(
        override val pageIndex: Int,
        val leftFrac: Float,
        val topFrac: Float,
        val rightFrac: Float,
        val bottomFrac: Float,
        val colorInt: Int,
        val kind: PdfShapeKind
    ) : PdfAnnotation
}

enum class PdfShapeKind(val label: String) {
    RECT("Rectangle"),
    CIRCLE("Circle"),
    WHITEOUT("Whiteout")
}

object EcommercePdfEngine {

    /**
     * Auto-crops Flipkart / e-commerce shipping label PDFs into 4x6 inch (288x432 pt) thermal pages
     * with adjustable crop bounds and optional SKU summary footer strip.
     */
    suspend fun cropFlipkartLabels(
        context: Context,
        pdfUri: Uri,
        cropLeft: Float = 0.30f,
        cropTop: Float = 0.03f,
        cropRight: Float = 0.70f,
        cropBottom: Float = 0.50f,
        addSkuFooter: Boolean = false,
        skuSummary: String = ""
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val temp = copyToTemp(context, pdfUri, "flipkart_src.pdf")
        val outDoc = PdfDocument()
        val thermalW = 288 // 4 inches * 72 pt
        val thermalH = 432 // 6 inches * 72 pt
        var firstPreview: Bitmap? = null
        var count = 0

        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    count = renderer.pageCount
                    val lFrac = min(cropLeft, cropRight - 0.08f).coerceIn(0f, 0.9f)
                    val tFrac = min(cropTop, cropBottom - 0.08f).coerceIn(0f, 0.9f)
                    val rFrac = max(cropRight, lFrac + 0.08f).coerceIn(0.1f, 1f)
                    val bFrac = max(cropBottom, tFrac + 0.08f).coerceIn(0.1f, 1f)

                    for (i in 0 until count) {
                        val page = renderer.openPage(i)
                        val renderW = (page.width * 2.4f).roundToInt().coerceIn(600, 1800)
                        val renderH = (page.height * 2.4f).roundToInt().coerceIn(800, 2400)
                        val full = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                        full.eraseColor(Color.WHITE)
                        page.render(full, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        page.close()

                        val sx = (lFrac * full.width).roundToInt().coerceIn(0, full.width - 10)
                        val sy = (tFrac * full.height).roundToInt().coerceIn(0, full.height - 10)
                        val sw = ((rFrac - lFrac) * full.width).roundToInt().coerceIn(10, full.width - sx)
                        val sh = ((bFrac - tFrac) * full.height).roundToInt().coerceIn(10, full.height - sy)
                        val cropped = Bitmap.createBitmap(full, sx, sy, sw, sh)
                        full.recycle()

                        val info = PdfDocument.PageInfo.Builder(thermalW, thermalH, i + 1).create()
                        val outPage = outDoc.startPage(info)
                        val c = outPage.canvas
                        c.drawColor(Color.WHITE)

                        val footerH = if (addSkuFooter) 36f else 0f
                        val availW = (thermalW - 8).toFloat()
                        val availH = (thermalH - 8 - footerH)
                        val fit = min(availW / cropped.width, availH / cropped.height)
                        val dw = cropped.width * fit
                        val dh = cropped.height * fit
                        val dx = (thermalW - dw) / 2f
                        val dy = 4f + (availH - dh) / 2f
                        c.drawBitmap(cropped, null, RectF(dx, dy, dx + dw, dy + dh), Paint(Paint.FILTER_BITMAP_FLAG))

                        if (addSkuFooter) {
                            val lineP = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }
                            c.drawLine(8f, thermalH - footerH, thermalW - 8f, thermalH - footerH, lineP)
                            val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.BLACK
                                textSize = 9.5f
                                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                            }
                            val label = if (skuSummary.isNotBlank()) "SKU: ${skuSummary.trim()}" else "Label Page ${i + 1} of $count"
                            c.drawText(label.take(46), 10f, thermalH - 14f, txtP)
                        }

                        if (firstPreview == null) {
                            val prev = Bitmap.createBitmap(thermalW * 2, thermalH * 2, Bitmap.Config.ARGB_8888)
                            val pc = Canvas(prev)
                            pc.drawColor(Color.WHITE)
                            pc.scale(2f, 2f)
                            pc.drawBitmap(cropped, null, RectF(dx, dy, dx + dw, dy + dh), Paint(Paint.FILTER_BITMAP_FLAG))
                            firstPreview = prev
                        }
                        outDoc.finishPage(outPage)
                    }
                }
            }
        } finally {
            temp.delete()
        }

        val baos = ByteArrayOutputStream()
        outDoc.writeTo(baos)
        outDoc.close()
        ProcessedOutput(
            bytes = baos.toByteArray(),
            fileName = "flipkart_4x6_labels_${count}.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            width = thermalW,
            height = thermalH,
            previewBitmap = firstPreview,
            extraCount = count
        )
    }

    /**
     * Safely increases a PDF file's byte size to targetBytes by appending harmless PDF comment lines
     * AFTER the final %%EOF marker so all original xref offsets remain 100% valid.
     */
    fun increasePdfBytes(originalPdf: ByteArray, targetBytes: Int): ByteArray {
        if (originalPdf.size >= targetBytes) return originalPdf
        val headerCheck = String(originalPdf.copyOfRange(0, min(5, originalPdf.size)), Charsets.US_ASCII)
        require(headerCheck.startsWith("%PDF")) { "Input file is not a valid PDF document." }

        val needed = targetBytes - originalPdf.size
        val out = ByteArrayOutputStream(targetBytes + 64)
        out.write(originalPdf)
        val linePrefix = "\n% ProImageStudioPadding ".toByteArray(Charsets.US_ASCII)
        var remaining = needed
        while (remaining > 0) {
            if (remaining <= linePrefix.size + 1) {
                out.write('\n'.code)
                out.write('%'.code)
                repeat((remaining - 2).coerceAtLeast(0)) { out.write('0'.code) }
                remaining = 0
            } else {
                val chunk = (remaining - linePrefix.size).coerceAtMost(96)
                out.write(linePrefix)
                repeat(chunk) { out.write('A'.code + (it % 26)) }
                remaining -= (linePrefix.size + chunk)
            }
        }
        return out.toByteArray()
    }

    suspend fun increasePdfSizeFromUri(
        context: Context,
        pdfUri: Uri,
        targetBytes: Int
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(pdfUri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read PDF file.")
        val padded = increasePdfBytes(raw, targetBytes)
        val base = ImageIo.stripExtension(ImageIo.queryFileName(context, pdfUri) ?: "document")
        ProcessedOutput(
            bytes = padded,
            fileName = "${base}_${targetBytes / 1024}kb.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            previewBitmap = renderFirstPagePreview(context, pdfUri)
        )
    }

    /**
     * Arranges 2, 4, or 6 pages onto each A4 sheet (N-up printing) offline.
     */
    suspend fun buildNupPdf(
        context: Context,
        pdfUri: Uri,
        pagesPerSheet: Int = 2,
        landscape: Boolean = true,
        addBorders: Boolean = true
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val temp = copyToTemp(context, pdfUri, "nup_src.pdf")
        val outDoc = PdfDocument()
        val sheetW = if (landscape) 842 else 595
        val sheetH = if (landscape) 595 else 842
        val (cols, rows) = when (pagesPerSheet) {
            2 -> if (landscape) 2 to 1 else 1 to 2
            4 -> 2 to 2
            else -> if (landscape) 3 to 2 else 2 to 3
        }
        val margin = 20f
        val gap = 14f
        val cellW = (sheetW - margin * 2 - gap * (cols - 1)) / cols
        val cellH = (sheetH - margin * 2 - gap * (rows - 1)) / rows
        var firstPreview: Bitmap? = null
        var sheetCount = 0

        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    val borderPaint = Paint().apply {
                        color = Color.rgb(185, 192, 204)
                        style = Paint.Style.STROKE
                        strokeWidth = 1f
                    }
                    var idx = 0
                    while (idx < total) {
                        sheetCount++
                        val info = PdfDocument.PageInfo.Builder(sheetW, sheetH, sheetCount).create()
                        val outPage = outDoc.startPage(info)
                        val c = outPage.canvas
                        c.drawColor(Color.WHITE)

                        val previewCanvas = if (sheetCount == 1) {
                            val pb = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
                            firstPreview = pb
                            Canvas(pb).apply { drawColor(Color.WHITE) }
                        } else null

                        for (slot in 0 until (cols * rows)) {
                            if (idx >= total) break
                            val page = renderer.openPage(idx++)
                            val rw = (page.width * 1.6f).roundToInt().coerceIn(280, 1200)
                            val rh = (page.height * 1.6f).roundToInt().coerceIn(280, 1600)
                            val bmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            page.close()

                            val col = slot % cols
                            val row = slot / cols
                            val cx = margin + col * (cellW + gap)
                            val cy = margin + row * (cellH + gap)
                            val fit = min(cellW / bmp.width, cellH / bmp.height)
                            val dw = bmp.width * fit
                            val dh = bmp.height * fit
                            val dst = RectF(cx + (cellW - dw) / 2f, cy + (cellH - dh) / 2f, cx + (cellW + dw) / 2f, cy + (cellH + dh) / 2f)
                            c.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                            previewCanvas?.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                            if (addBorders) {
                                val cellRect = RectF(cx, cy, cx + cellW, cy + cellH)
                                c.drawRect(cellRect, borderPaint)
                                previewCanvas?.drawRect(cellRect, borderPaint)
                            }
                            bmp.recycle()
                        }
                        outDoc.finishPage(outPage)
                    }
                }
            }
        } finally {
            temp.delete()
        }

        val baos = ByteArrayOutputStream()
        outDoc.writeTo(baos)
        outDoc.close()
        ProcessedOutput(
            bytes = baos.toByteArray(),
            fileName = "nup_${pagesPerSheet}per_sheet_${sheetCount}sheets.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            width = sheetW,
            height = sheetH,
            previewBitmap = firstPreview,
            extraCount = sheetCount
        )
    }

    /**
     * Burns Text, Freehand Signature/Drawing, Shapes, and Whiteout boxes onto every PDF page.
     */
    suspend fun burnVisualAnnotations(
        context: Context,
        pdfUri: Uri,
        annotations: List<PdfAnnotation>
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val temp = copyToTemp(context, pdfUri, "edit_src.pdf")
        val outDoc = PdfDocument()
        var firstPreview: Bitmap? = null
        var count = 0

        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    count = renderer.pageCount
                    for (i in 0 until count) {
                        val page = renderer.openPage(i)
                        val pw = page.width
                        val ph = page.height
                        val rw = (pw * 2.0f).roundToInt().coerceIn(400, 1800)
                        val rh = (ph * 2.0f).roundToInt().coerceIn(500, 2400)
                        val bmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        page.close()

                        val c = Canvas(bmp)
                        val pageAnns = annotations.filter { it.pageIndex == i }
                        pageAnns.forEach { ann ->
                            when (ann) {
                                is PdfAnnotation.TextNote -> {
                                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        color = ann.colorInt
                                        textSize = (ann.sizeFrac * rw).coerceIn(18f, 96f)
                                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                                    }
                                    c.drawText(ann.text, ann.xFrac * rw, ann.yFrac * rh, p)
                                }
                                is PdfAnnotation.FreehandStroke -> {
                                    if (ann.points.size >= 2) {
                                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                            color = ann.colorInt
                                            style = Paint.Style.STROKE
                                            strokeWidth = (ann.strokeWidthFrac * rw).coerceIn(3f, 18f)
                                            strokeCap = Paint.Cap.ROUND
                                            strokeJoin = Paint.Join.ROUND
                                        }
                                        val path = Path()
                                        path.moveTo(ann.points.first().x * rw, ann.points.first().y * rh)
                                        ann.points.drop(1).forEach { pt -> path.lineTo(pt.x * rw, pt.y * rh) }
                                        c.drawPath(path, p)
                                    }
                                }
                                is PdfAnnotation.ShapeBox -> {
                                    val rect = RectF(
                                        min(ann.leftFrac, ann.rightFrac) * rw,
                                        min(ann.topFrac, ann.bottomFrac) * rh,
                                        max(ann.leftFrac, ann.rightFrac) * rw,
                                        max(ann.topFrac, ann.bottomFrac) * rh
                                    )
                                    when (ann.kind) {
                                        PdfShapeKind.WHITEOUT -> c.drawRect(rect, Paint().apply { color = Color.WHITE; style = Paint.Style.FILL })
                                        PdfShapeKind.RECT -> c.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                            color = ann.colorInt; style = Paint.Style.STROKE; strokeWidth = 5f
                                        })
                                        PdfShapeKind.CIRCLE -> c.drawOval(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                            color = ann.colorInt; style = Paint.Style.STROKE; strokeWidth = 5f
                                        })
                                    }
                                }
                            }
                        }

                        val info = PdfDocument.PageInfo.Builder(pw, ph, i + 1).create()
                        val outPage = outDoc.startPage(info)
                        outPage.canvas.drawBitmap(bmp, null, Rect(0, 0, pw, ph), Paint(Paint.FILTER_BITMAP_FLAG))
                        outDoc.finishPage(outPage)
                        if (firstPreview == null) firstPreview = bmp
                    }
                }
            }
        } finally {
            temp.delete()
        }

        val baos = ByteArrayOutputStream()
        outDoc.writeTo(baos)
        outDoc.close()
        ProcessedOutput(
            bytes = baos.toByteArray(),
            fileName = "edited_pdf_${count}pages.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            previewBitmap = firstPreview,
            extraCount = count
        )
    }

    suspend fun renderPageBitmap(context: Context, pdfUri: Uri, pageIndex: Int, maxW: Int = 900): Bitmap? =
        withContext(Dispatchers.IO) {
            val temp = copyToTemp(context, pdfUri, "preview_pg.pdf")
            try {
                ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@withContext null
                        val page = renderer.openPage(pageIndex)
                        val scale = maxW.toFloat() / page.width.coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(maxW, (page.height * scale).roundToInt().coerceAtLeast(100), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        bmp
                    }
                }
            } catch (_: Exception) {
                null
            } finally {
                temp.delete()
            }
        }

    private suspend fun renderFirstPagePreview(context: Context, pdfUri: Uri): Bitmap? =
        renderPageBitmap(context, pdfUri, 0, maxW = 540)

    private fun copyToTemp(context: Context, uri: Uri, name: String): File {
        val file = File(context.cacheDir, name)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output -> input.copyTo(output) }
        }
        return file
    }
}
