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
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PdfPageItem(
    val originalIndex: Int,
    val thumbnail: Bitmap,
    val rotationDegrees: Int = 0,
    val widthPt: Int,
    val heightPt: Int
)

object AdvancedPdfEngine {

    /**
     * Compresses an existing PDF by rendering pages via PdfRenderer and re-encoding into PdfDocument
     * targeting under targetKb (100KB, 200KB, 500KB, 1MB).
     */
    suspend fun compressExistingPdf(
        context: Context,
        pdfUri: Uri,
        targetKb: Int
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val temp = copyToTemp(context, pdfUri, "compress_src.pdf")
        val targetBytes = targetKb * 1024
        var scale = 1.6f
        var quality = 74
        var bestBytes = ByteArray(0)
        var firstPreview: Bitmap? = null
        var pageCount = 0

        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                    for (attempt in 0..7) {
                        val doc = PdfDocument()
                        for (i in 0 until renderer.pageCount) {
                            val page = renderer.openPage(i)
                            val rw = (page.width * scale).roundToInt().coerceIn(120, 1600)
                            val rh = (page.height * scale).roundToInt().coerceIn(160, 2200)
                            val rawBmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
                            rawBmp.eraseColor(Color.WHITE)
                            page.render(rawBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val jpg = CompressionEngine.encode(rawBmp, Bitmap.CompressFormat.JPEG, quality)
                            val dec = BitmapFactory.decodeByteArray(jpg, 0, jpg.size) ?: rawBmp
                            val info = PdfDocument.PageInfo.Builder(page.width, page.height, i + 1).create()
                            val outPage = doc.startPage(info)
                            outPage.canvas.drawBitmap(
                                dec,
                                null,
                                Rect(0, 0, page.width, page.height),
                                Paint(Paint.FILTER_BITMAP_FLAG)
                            )
                            doc.finishPage(outPage)
                            if (i == 0 && firstPreview == null) firstPreview = dec
                            if (dec !== rawBmp) rawBmp.recycle()
                            page.close()
                        }
                        val baos = ByteArrayOutputStream()
                        doc.writeTo(baos)
                        doc.close()
                        val bytes = baos.toByteArray()
                        if (bestBytes.isEmpty() || bytes.size < bestBytes.size) {
                            bestBytes = bytes
                        }
                        if (bytes.size <= targetBytes) break
                        if (quality > 26) {
                            quality -= 16
                        } else {
                            scale *= 0.72f
                            quality = (quality - 5).coerceAtLeast(16)
                        }
                        if (scale < 0.35f) break
                    }
                }
            }
        } finally {
            temp.delete()
        }

        ProcessedOutput(
            bytes = bestBytes,
            fileName = "compressed_under_${targetKb}kb.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            previewBitmap = firstPreview,
            extraCount = pageCount
        )
    }

    suspend fun loadPdfThumbnails(context: Context, pdfUri: Uri): List<PdfPageItem> =
        withContext(Dispatchers.IO) {
            val temp = copyToTemp(context, pdfUri, "organize_src.pdf")
            val list = mutableListOf<PdfPageItem>()
            try {
                ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount.coerceAtMost(32)
                        for (i in 0 until count) {
                            val page = renderer.openPage(i)
                            val thumb = Bitmap.createBitmap(180, (180f * page.height / page.width).roundToInt().coerceIn(100, 300), Bitmap.Config.ARGB_8888)
                            thumb.eraseColor(Color.WHITE)
                            page.render(thumb, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            list.add(PdfPageItem(i, thumb, 0, page.width, page.height))
                            page.close()
                        }
                    }
                }
            } finally {
                temp.delete()
            }
            list
        }

    /**
     * Builds a new valid PDF preserving user-defined page order, deletions, and 90°/180° rotations.
     */
    suspend fun saveOrganizedPdf(
        context: Context,
        pdfUri: Uri,
        orderedItems: List<PdfPageItem>
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        require(orderedItems.isNotEmpty()) { "Keep at least 1 page to export PDF." }
        val temp = copyToTemp(context, pdfUri, "org_export.pdf")
        val doc = PdfDocument()
        var firstPreview: Bitmap? = null

        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    orderedItems.forEachIndexed { newIdx, item ->
                        val page = renderer.openPage(item.originalIndex.coerceIn(0, renderer.pageCount - 1))
                        val rw = (page.width * 1.8f).roundToInt().coerceIn(300, 1800)
                        val rh = (page.height * 1.8f).roundToInt().coerceIn(300, 2400)
                        val raw = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
                        raw.eraseColor(Color.WHITE)
                        page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                        val rotated = if (item.rotationDegrees % 360 != 0) {
                            val m = Matrix().apply { postRotate(item.rotationDegrees.toFloat()) }
                            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                        } else raw

                        val swapWH = (item.rotationDegrees % 180) != 0
                        val outW = if (swapWH) page.height else page.width
                        val outH = if (swapWH) page.width else page.height
                        val info = PdfDocument.PageInfo.Builder(outW, outH, newIdx + 1).create()
                        val outPage = doc.startPage(info)
                        outPage.canvas.drawBitmap(rotated, null, Rect(0, 0, outW, outH), Paint(Paint.FILTER_BITMAP_FLAG))
                        doc.finishPage(outPage)
                        if (firstPreview == null) firstPreview = rotated
                        page.close()
                    }
                }
            }
        } finally {
            temp.delete()
        }

        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        ProcessedOutput(
            bytes = baos.toByteArray(),
            fileName = "organized_${orderedItems.size}pages.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            previewBitmap = firstPreview,
            extraCount = orderedItems.size
        )
    }

    /**
     * Stamps diagonal text watermark and/or Page Numbers ("Page 1 of N") onto every page of a PDF.
     */
    suspend fun addWatermarkAndPageNumbers(
        context: Context,
        pdfUri: Uri,
        watermarkText: String,
        watermarkOpacity: Float,
        addPageNumbers: Boolean,
        pagePrefix: String = "Page"
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val temp = copyToTemp(context, pdfUri, "wm_src.pdf")
        val doc = PdfDocument()
        var firstPreview: Bitmap? = null
        var totalPages = 0

        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    totalPages = renderer.pageCount
                    for (i in 0 until totalPages) {
                        val page = renderer.openPage(i)
                        val pw = page.width
                        val ph = page.height
                        val raw = Bitmap.createBitmap(
                            (pw * 1.8f).roundToInt().coerceIn(300, 1800),
                            (ph * 1.8f).roundToInt().coerceIn(300, 2400),
                            Bitmap.Config.ARGB_8888
                        )
                        raw.eraseColor(Color.WHITE)
                        page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                        val info = PdfDocument.PageInfo.Builder(pw, ph, i + 1).create()
                        val outPage = doc.startPage(info)
                        val c = outPage.canvas
                        c.drawBitmap(raw, null, Rect(0, 0, pw, ph), Paint(Paint.FILTER_BITMAP_FLAG))

                        if (watermarkText.isNotBlank()) {
                            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.rgb(60, 70, 95)
                                alpha = (watermarkOpacity.coerceIn(0.05f, 0.8f) * 255).roundToInt()
                                textSize = (pw * 0.085f).coerceIn(24f, 64f)
                                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                                textAlign = Paint.Align.CENTER
                            }
                            c.save()
                            c.translate(pw / 2f, ph / 2f)
                            c.rotate(-35f)
                            val step = sqrt((pw * pw + ph * ph).toFloat()) / 3f
                            for (offset in listOf(-step * 0.55f, 0f, step * 0.55f)) {
                                c.drawText(watermarkText, 0f, offset, wmPaint)
                            }
                            c.restore()
                        }

                        if (addPageNumbers) {
                            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.rgb(65, 75, 92)
                                textSize = (pw * 0.021f).coerceIn(9f, 16f)
                                textAlign = Paint.Align.CENTER
                            }
                            val label = "${pagePrefix.trim()} ${i + 1} of $totalPages".trim()
                            c.drawText(label, pw / 2f, ph - 18f, numPaint)
                        }

                        if (i == 0) {
                            val preview = raw.copy(Bitmap.Config.ARGB_8888, true)
                            val pc = Canvas(preview)
                            val scaleX = preview.width.toFloat() / pw
                            val scaleY = preview.height.toFloat() / ph
                            pc.scale(scaleX, scaleY)
                            if (watermarkText.isNotBlank()) {
                                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.rgb(60, 70, 95)
                                    alpha = (watermarkOpacity.coerceIn(0.05f, 0.8f) * 255).roundToInt()
                                    textSize = (pw * 0.085f).coerceIn(24f, 64f)
                                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                                    textAlign = Paint.Align.CENTER
                                }
                                pc.save()
                                pc.translate(pw / 2f, ph / 2f)
                                pc.rotate(-35f)
                                pc.drawText(watermarkText, 0f, 0f, wmPaint)
                                pc.restore()
                            }
                            if (addPageNumbers) {
                                val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.rgb(65, 75, 92)
                                    textSize = (pw * 0.021f).coerceIn(9f, 16f)
                                    textAlign = Paint.Align.CENTER
                                }
                                pc.drawText("${pagePrefix.trim()} 1 of $totalPages".trim(), pw / 2f, ph - 18f, numPaint)
                            }
                            firstPreview = preview
                        }

                        doc.finishPage(outPage)
                        page.close()
                    }
                }
            }
        } finally {
            temp.delete()
        }

        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        ProcessedOutput(
            bytes = baos.toByteArray(),
            fileName = "stamped_${totalPages}pages.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            previewBitmap = firstPreview,
            extraCount = totalPages
        )
    }

    private fun copyToTemp(context: Context, uri: Uri, name: String): File {
        val file = File(context.cacheDir, name)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output -> input.copyTo(output) }
        }
        return file
    }
}
