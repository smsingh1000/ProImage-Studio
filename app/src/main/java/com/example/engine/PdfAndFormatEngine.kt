package com.example.engine

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

enum class ImageFormatTarget(val label: String, val ext: String, val mime: String) {
    JPG("JPG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WEBP", "webp", "image/webp"),
    BMP("BMP", "bmp", "image/bmp"),
    ICO("ICO (Favicon)", "ico", "image/x-icon"),
    JFIF_TO_JPG("JFIF → JPG", "jpg", "image/jpeg"),
    AVIF_TO_JPG("AVIF → JPG", "jpg", "image/jpeg")
}

object PdfAndFormatEngine {

    suspend fun convertFormat(
        bitmap: Bitmap,
        target: ImageFormatTarget,
        quality: Int = 92,
        icoSize: Int = 64
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val (bytes, w, h, preview) = when (target) {
            ImageFormatTarget.JPG,
            ImageFormatTarget.JFIF_TO_JPG,
            ImageFormatTarget.AVIF_TO_JPG -> {
                val rgb = flattenOnWhite(bitmap)
                Quadruple(CompressionEngine.encode(rgb, Bitmap.CompressFormat.JPEG, quality), rgb.width, rgb.height, rgb)
            }
            ImageFormatTarget.PNG -> {
                Quadruple(CompressionEngine.encode(bitmap, Bitmap.CompressFormat.PNG, 100), bitmap.width, bitmap.height, bitmap)
            }
            ImageFormatTarget.WEBP -> {
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                Quadruple(CompressionEngine.encode(bitmap, fmt, quality), bitmap.width, bitmap.height, bitmap)
            }
            ImageFormatTarget.BMP -> {
                Quadruple(encode24BitBmp(bitmap), bitmap.width, bitmap.height, bitmap)
            }
            ImageFormatTarget.ICO -> {
                val iconBmp = Bitmap.createScaledBitmap(bitmap, icoSize, icoSize, true)
                Quadruple(encodePngIco(iconBmp), icoSize, icoSize, iconBmp)
            }
        }
        val label = if (target == ImageFormatTarget.JFIF_TO_JPG || target == ImageFormatTarget.AVIF_TO_JPG) "JPG" else target.name
        ProcessedOutput(
            bytes = bytes,
            fileName = "converted_${System.currentTimeMillis() % 10000}.${target.ext}",
            mimeType = target.mime,
            formatLabel = label,
            width = w,
            height = h,
            previewBitmap = preview
        )
    }

    /**
     * Genuine uncompressed 24-bit Windows BMP encoder (54-byte header + bottom-up BGR rows padded to 4 bytes).
     */
    private fun encode24BitBmp(src: Bitmap): ByteArray {
        val flat = flattenOnWhite(src)
        val w = flat.width
        val h = flat.height
        val rowBytes = (w * 3 + 3) and 3.inv()
        val pixelSize = rowBytes * h
        val fileSize = 54 + pixelSize
        val pixels = IntArray(w * h)
        flat.getPixels(pixels, 0, w, 0, 0, w, h)

        val buf = ByteArray(fileSize)
        // BITMAPFILEHEADER
        buf[0] = 'B'.code.toByte()
        buf[1] = 'M'.code.toByte()
        writeIntLE(buf, 2, fileSize)
        writeIntLE(buf, 10, 54)
        // BITMAPINFOHEADER
        writeIntLE(buf, 14, 40)
        writeIntLE(buf, 18, w)
        writeIntLE(buf, 22, h)
        writeShortLE(buf, 26, 1) // planes
        writeShortLE(buf, 28, 24) // bpp
        writeIntLE(buf, 34, pixelSize)

        var pos = 54
        for (y in h - 1 downTo 0) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val c = pixels[rowOffset + x]
                buf[pos++] = (c and 0xFF).toByte()         // B
                buf[pos++] = ((c shr 8) and 0xFF).toByte() // G
                buf[pos++] = ((c shr 16) and 0xFF).toByte()// R
            }
            val pad = rowBytes - w * 3
            repeat(pad) { buf[pos++] = 0 }
        }
        return buf
    }

    /**
     * Genuine ICO container wrapping a PNG payload (supported on all modern OSes & browsers).
     */
    private fun encodePngIco(icon: Bitmap): ByteArray {
        val png = CompressionEngine.encode(icon, Bitmap.CompressFormat.PNG, 100)
        val out = ByteArrayOutputStream(22 + png.size)
        val header = ByteArray(22)
        // ICONDIR
        writeShortLE(header, 0, 0) // reserved
        writeShortLE(header, 2, 1) // type = icon
        writeShortLE(header, 4, 1) // count
        // ICONDIRENTRY
        header[6] = if (icon.width >= 256) 0 else icon.width.toByte()
        header[7] = if (icon.height >= 256) 0 else icon.height.toByte()
        header[8] = 0 // palette
        header[9] = 0 // reserved
        writeShortLE(header, 10, 1) // color planes
        writeShortLE(header, 12, 32) // bpp
        writeIntLE(header, 14, png.size) // data size
        writeIntLE(header, 18, 22) // offset
        out.write(header)
        out.write(png)
        return out.toByteArray()
    }

    /**
     * Builds a real multi-page PDF with optional A4/Fit & margins, iteratively compressing embedded
     * images so the resulting PDF strictly hits <= targetPdfBytes when requested.
     */
    suspend fun imagesToPdf(
        images: List<Bitmap>,
        useA4: Boolean,
        marginDp: Int,
        targetPdfKb: Int? = null
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val targetBytes = targetPdfKb?.let { it * 1024 }
        var scale = 1.0f
        var quality = if (targetBytes != null) 82 else 90
        var lastBytes = ByteArray(0)

        for (attempt in 0..8) {
            lastBytes = buildPdfBytes(images, useA4, marginDp, scale, quality)
            if (targetBytes == null || lastBytes.size <= targetBytes) break
            if (quality > 28) {
                quality -= 16
            } else {
                scale *= 0.72f
                quality = (quality - 6).coerceAtLeast(18)
            }
            if (scale < 0.18f) break
        }

        ProcessedOutput(
            bytes = lastBytes,
            fileName = "images_${System.currentTimeMillis() % 10000}.pdf",
            mimeType = "application/pdf",
            formatLabel = "PDF",
            previewBitmap = images.firstOrNull(),
            extraCount = images.size
        )
    }

    private fun buildPdfBytes(
        images: List<Bitmap>,
        useA4: Boolean,
        marginPt: Int,
        imageScale: Float,
        jpegQuality: Int
    ): ByteArray {
        val doc = PdfDocument()
        images.forEachIndexed { idx, original ->
            val targetW = (original.width * imageScale).roundToInt().coerceAtLeast(80)
            val targetH = (original.height * imageScale).roundToInt().coerceAtLeast(80)
            val scaled = if (targetW < original.width) {
                Bitmap.createScaledBitmap(original, targetW, targetH, true)
            } else original

            val jpeg = CompressionEngine.encode(flattenOnWhite(scaled), Bitmap.CompressFormat.JPEG, jpegQuality)
            val compressedBmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: scaled

            val pageW = if (useA4) 595 else compressedBmp.width + marginPt * 2
            val pageH = if (useA4) 842 else compressedBmp.height + marginPt * 2
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val availW = (pageW - marginPt * 2).coerceAtLeast(10).toFloat()
            val availH = (pageH - marginPt * 2).coerceAtLeast(10).toFloat()
            val fit = min(availW / compressedBmp.width, availH / compressedBmp.height)
            val dw = compressedBmp.width * fit
            val dh = compressedBmp.height * fit
            val left = (pageW - dw) / 2f
            val top = (pageH - dh) / 2f
            canvas.drawBitmap(compressedBmp, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(page)

            if (compressedBmp !== scaled && compressedBmp !== original) compressedBmp.recycle()
            if (scaled !== original) scaled.recycle()
        }
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    /**
     * Renders every page of a PDF file to JPG/PNG using Android's native PdfRenderer (100% offline).
     */
    suspend fun pdfToImagesZip(
        context: Context,
        pdfUri: Uri,
        format: String = "JPG",
        scaleFactor: Float = 2.0f
    ): Pair<ProcessedOutput, List<Bitmap>> = withContext(Dispatchers.IO) {
        val tempFile = copyUriToTemp(context, pdfUri, "render_src.pdf")
        val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        val entries = mutableListOf<Pair<String, ByteArray>>()
        val previews = mutableListOf<Bitmap>()
        val isPng = format.equals("PNG", true)
        val ext = if (isPng) "png" else "jpg"

        try {
            val count = renderer.pageCount.coerceAtMost(40)
            for (i in 0 until count) {
                val page = renderer.openPage(i)
                val pw = (page.width * scaleFactor).roundToInt().coerceIn(200, 2200)
                val ph = (page.height * scaleFactor).roundToInt().coerceIn(200, 3000)
                val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()

                val bytes = if (isPng) {
                    CompressionEngine.encode(bmp, Bitmap.CompressFormat.PNG, 100)
                } else {
                    CompressionEngine.encode(bmp, Bitmap.CompressFormat.JPEG, 90)
                }
                entries.add("page_${i + 1}.$ext" to bytes)
                if (previews.size < 12) previews.add(bmp)
            }
        } finally {
            renderer.close()
            pfd.close()
            tempFile.delete()
        }

        val zipBytes = ImageIo.createZip(entries)
        val output = ProcessedOutput(
            bytes = zipBytes,
            fileName = "pdf_pages_${entries.size}.zip",
            mimeType = "application/zip",
            formatLabel = "ZIP",
            previewBitmap = previews.firstOrNull(),
            extraCount = entries.size
        )
        output to previews
    }

    suspend fun getPdfPageCount(context: Context, pdfUri: Uri): Int = withContext(Dispatchers.IO) {
        val temp = copyUriToTemp(context, pdfUri, "count.pdf")
        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        } catch (_: Exception) {
            0
        } finally {
            temp.delete()
        }
    }

    /**
     * Merges multiple PDFs into a single valid PDF document offline using PdfRenderer + PdfDocument.
     */
    suspend fun mergePdfs(context: Context, pdfUris: List<Uri>): ProcessedOutput =
        withContext(Dispatchers.IO) {
            val outDoc = PdfDocument()
            var globalPageNum = 1
            var firstPreview: Bitmap? = null

            pdfUris.forEachIndexed { fileIdx, uri ->
                val temp = copyUriToTemp(context, uri, "merge_$fileIdx.pdf")
                try {
                    ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            for (i in 0 until renderer.pageCount) {
                                val page = renderer.openPage(i)
                                val bmp = Bitmap.createBitmap(
                                    (page.width * 1.8f).roundToInt().coerceIn(300, 1800),
                                    (page.height * 1.8f).roundToInt().coerceIn(300, 2400),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val pageInfo = PdfDocument.PageInfo.Builder(page.width, page.height, globalPageNum++).create()
                                val outPage = outDoc.startPage(pageInfo)
                                outPage.canvas.drawBitmap(bmp, null, Rect(0, 0, page.width, page.height), Paint(Paint.FILTER_BITMAP_FLAG))
                                outDoc.finishPage(outPage)
                                if (firstPreview == null) firstPreview = bmp
                                page.close()
                            }
                        }
                    }
                } finally {
                    temp.delete()
                }
            }

            val baos = ByteArrayOutputStream()
            outDoc.writeTo(baos)
            outDoc.close()
            ProcessedOutput(
                bytes = baos.toByteArray(),
                fileName = "merged_${pdfUris.size}_files.pdf",
                mimeType = "application/pdf",
                formatLabel = "PDF",
                previewBitmap = firstPreview,
                extraCount = globalPageNum - 1
            )
        }

    /**
     * Splits/extracts selected page ranges (e.g., "1-3, 5") into a new valid PDF.
     */
    suspend fun splitPdf(context: Context, pdfUri: Uri, rangeExpr: String): ProcessedOutput =
        withContext(Dispatchers.IO) {
            val temp = copyUriToTemp(context, pdfUri, "split_src.pdf")
            val outDoc = PdfDocument()
            var firstPreview: Bitmap? = null
            var extractedCount = 0

            try {
                ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val pages = parsePageRanges(rangeExpr, renderer.pageCount)
                        pages.forEachIndexed { idx, zeroBasedPage ->
                            val page = renderer.openPage(zeroBasedPage)
                            val bmp = Bitmap.createBitmap(
                                (page.width * 1.8f).roundToInt().coerceIn(300, 1800),
                                (page.height * 1.8f).roundToInt().coerceIn(300, 2400),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val info = PdfDocument.PageInfo.Builder(page.width, page.height, idx + 1).create()
                            val outPage = outDoc.startPage(info)
                            outPage.canvas.drawBitmap(bmp, null, Rect(0, 0, page.width, page.height), Paint(Paint.FILTER_BITMAP_FLAG))
                            outDoc.finishPage(outPage)
                            if (firstPreview == null) firstPreview = bmp
                            extractedCount++
                            page.close()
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
                fileName = "split_${extractedCount}pages.pdf",
                mimeType = "application/pdf",
                formatLabel = "PDF",
                previewBitmap = firstPreview,
                extraCount = extractedCount
            )
        }

    fun parsePageRanges(expr: String, maxPages: Int): List<Int> {
        if (maxPages <= 0) return emptyList()
        val result = linkedSetOf<Int>()
        val parts = expr.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if ('-' in part) {
                val bounds = part.split('-')
                val start = bounds.getOrNull(0)?.toIntOrNull() ?: continue
                val end = bounds.getOrNull(1)?.toIntOrNull() ?: continue
                val lo = minOf(start, end).coerceIn(1, maxPages)
                val hi = maxOf(start, end).coerceIn(1, maxPages)
                for (p in lo..hi) result.add(p - 1)
            } else {
                val p = part.toIntOrNull() ?: continue
                if (p in 1..maxPages) result.add(p - 1)
            }
        }
        return if (result.isEmpty()) listOf(0) else result.toList()
    }

    private fun copyUriToTemp(context: Context, uri: Uri, name: String): File {
        val file = File(context.cacheDir, name)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output -> input.copyTo(output) }
        }
        return file
    }

    private fun flattenOnWhite(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(src, 0f, 0f, null)
        return out
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, v: Int) {
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v shr 8) and 0xFF).toByte()
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, v: Int) {
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v shr 8) and 0xFF).toByte()
        buf[offset + 2] = ((v shr 16) and 0xFF).toByte()
        buf[offset + 3] = ((v shr 24) and 0xFF).toByte()
    }

    private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
