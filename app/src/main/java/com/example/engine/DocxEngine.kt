package com.example.engine

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 100% offline pure-Kotlin OOXML (.docx) engine:
 * - Parses .docx (word/document.xml + embedded media) -> renders paginated JPG or PDF
 * - Builds valid downloadable .docx archives embedding images/text (opens in Word, Docs & LibreOffice)
 */
object DocxEngine {

    suspend fun docxToDocument(
        context: Context,
        docxUri: Uri,
        exportAsPdf: Boolean
    ): Pair<ProcessedOutput, List<Bitmap>> = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(docxUri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read DOCX file.")
        val (paragraphs, mediaImages) = parseDocx(rawBytes)
        val lines = if (paragraphs.isEmpty()) listOf("(No readable text found inside this document.)") else paragraphs

        val pageW = 1240
        val pageH = 1754
        val margin = 96
        val contentW = pageW - margin * 2
        val pages = mutableListOf<Bitmap>()

        var currentBmp = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        var currentCanvas = Canvas(currentBmp).apply { drawColor(Color.WHITE) }
        var cursorY = margin.toFloat()

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 30, 44)
            textSize = 30f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }

        fun startNewPage() {
            pages.add(currentBmp)
            currentBmp = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
            currentCanvas = Canvas(currentBmp).apply { drawColor(Color.WHITE) }
            cursorY = margin.toFloat()
        }

        lines.forEach { para ->
            if (para.isBlank()) {
                cursorY += 20f
                if (cursorY > pageH - margin) startNewPage()
            } else {
                val layout = StaticLayout.Builder.obtain(para, 0, para.length, textPaint, contentW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(6f, 1.15f)
                    .build()
                if (cursorY + layout.height > pageH - margin && cursorY > margin + 20f) {
                    startNewPage()
                }
                currentCanvas.save()
                currentCanvas.translate(margin.toFloat(), cursorY)
                layout.draw(currentCanvas)
                currentCanvas.restore()
                cursorY += layout.height + 18f
            }
        }

        mediaImages.forEach { img ->
            val fit = min(contentW.toFloat() / img.width, (pageH - margin * 2) * 0.55f / img.height)
            val dw = img.width * fit
            val dh = img.height * fit
            if (cursorY + dh > pageH - margin) startNewPage()
            currentCanvas.drawBitmap(
                img,
                null,
                RectF(margin.toFloat(), cursorY, margin + dw, cursorY + dh),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            cursorY += dh + 24f
        }

        pages.add(currentBmp)
        val baseName = ImageIo.stripExtension(ImageIo.queryFileName(context, docxUri) ?: "document")

        if (exportAsPdf) {
            val pdf = PdfDocument()
            pages.forEachIndexed { idx, bmp ->
                val info = PdfDocument.PageInfo.Builder(595, 842, idx + 1).create()
                val page = pdf.startPage(info)
                page.canvas.drawBitmap(bmp, null, Rect(0, 0, 595, 842), Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)
            }
            val baos = ByteArrayOutputStream()
            pdf.writeTo(baos)
            pdf.close()
            ProcessedOutput(
                bytes = baos.toByteArray(),
                fileName = "${baseName}.pdf",
                mimeType = "application/pdf",
                formatLabel = "PDF",
                width = 595,
                height = 842,
                previewBitmap = pages.firstOrNull(),
                extraCount = pages.size
            ) to pages
        } else if (pages.size == 1) {
            val jpg = CompressionEngine.encode(pages.first(), Bitmap.CompressFormat.JPEG, 92)
            ProcessedOutput(
                bytes = jpg,
                fileName = "${baseName}.jpg",
                mimeType = "image/jpeg",
                formatLabel = "JPG",
                width = pageW,
                height = pageH,
                previewBitmap = pages.first()
            ) to pages
        } else {
            val entries = pages.mapIndexed { idx, bmp ->
                "${baseName}_page_${idx + 1}.jpg" to CompressionEngine.encode(bmp, Bitmap.CompressFormat.JPEG, 90)
            }
            ProcessedOutput(
                bytes = ImageIo.createZip(entries),
                fileName = "${baseName}_pages.zip",
                mimeType = "application/zip",
                formatLabel = "ZIP",
                width = pageW,
                height = pageH,
                previewBitmap = pages.firstOrNull(),
                extraCount = pages.size
            ) to pages
        }
    }

    /**
     * Generates a valid OOXML (.docx) file containing the supplied images (one per page) and optional title.
     */
    suspend fun imagesToDocx(
        images: List<Bitmap>,
        title: String = "",
        fileName: String = "images_document.docx"
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        require(images.isNotEmpty()) { "Select at least 1 image." }
        val encodedImages = images.mapIndexed { idx, bmp ->
            val maxW = 1400
            val scaled = if (bmp.width > maxW) {
                val r = maxW.toFloat() / bmp.width
                Bitmap.createScaledBitmap(bmp, maxW, (bmp.height * r).roundToInt().coerceAtLeast(16), true)
            } else bmp
            val rgb = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
            Canvas(rgb).apply { drawColor(Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }
            Triple("image${idx + 1}.jpg", CompressionEngine.encode(rgb, Bitmap.CompressFormat.JPEG, 88), scaled.width to scaled.height)
        }

        val docxBytes = buildDocxZip(encodedImages, title)
        ProcessedOutput(
            bytes = docxBytes,
            fileName = if (fileName.endsWith(".docx", true)) fileName else "$fileName.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            formatLabel = "DOCX",
            width = images.first().width,
            height = images.first().height,
            previewBitmap = images.first(),
            extraCount = images.size
        )
    }

    suspend fun pdfToDocx(context: Context, pdfUri: Uri): ProcessedOutput = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "pdf_to_docx_src.pdf")
        context.contentResolver.openInputStream(pdfUri)?.use { inp ->
            FileOutputStream(temp).use { out -> inp.copyTo(out) }
        }
        val pages = mutableListOf<Bitmap>()
        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(24)
                    for (i in 0 until count) {
                        val page = renderer.openPage(i)
                        val w = (page.width * 2f).roundToInt().coerceIn(400, 1400)
                        val h = (page.height * 2f).roundToInt().coerceIn(500, 1980)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        pages.add(bmp)
                        page.close()
                    }
                }
            }
        } finally {
            temp.delete()
        }
        val base = ImageIo.stripExtension(ImageIo.queryFileName(context, pdfUri) ?: "converted")
        imagesToDocx(pages, fileName = "${base}.docx")
    }

    private fun parseDocx(bytes: ByteArray): Pair<List<String>, List<Bitmap>> {
        var documentXml: ByteArray? = null
        val media = mutableListOf<Bitmap>()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name.lowercase()
                when {
                    name == "word/document.xml" -> documentXml = zis.readBytes()
                    name.startsWith("word/media/") && (
                        name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp")
                        ) -> {
                        val imgBytes = zis.readBytes()
                        BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size)?.let { media.add(it) }
                    }
                }
                zis.closeEntry()
            }
        }

        val paragraphs = mutableListOf<String>()
        documentXml?.let { xmlBytes ->
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            val currentPara = StringBuilder()
            var eventType = parser.eventType
            var insideText = false
            while (eventType != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (tag == "t") insideText = true
                        if (tag == "br" || tag == "cr") currentPara.append('\n')
                        if (tag == "tab") currentPara.append("    ")
                    }
                    XmlPullParser.TEXT -> {
                        if (insideText) currentPara.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> {
                        if (tag == "t") insideText = false
                        if (tag == "p") {
                            paragraphs.add(currentPara.toString())
                            currentPara.clear()
                        }
                    }
                }
                eventType = parser.next()
            }
            if (currentPara.isNotEmpty()) paragraphs.add(currentPara.toString())
        }

        return paragraphs to media
    }

    private fun buildDocxZip(
        images: List<Triple<String, ByteArray, Pair<Int, Int>>>,
        title: String
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun addText(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            addText(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
            )

            addText(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
            )

            val relsXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                images.forEachIndexed { idx, (imgName, _, _) ->
                    append("""<Relationship Id="rIdImg${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/$imgName"/>""")
                }
                append("</Relationships>")
            }
            addText("word/_rels/document.xml.rels", relsXml)

            // EMU units: 1 inch = 914400 EMU; usable A4 width ~ 6.2 inches = 5669280 EMU
            val maxEmuW = 5_669_280L
            val bodyXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """)
                append("""xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" """)
                append("""xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" """)
                append("""xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" """)
                append("""xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">""")
                append("<w:body>")
                if (title.isNotBlank()) {
                    val escaped = xmlEscape(title.trim())
                    append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr><w:t>$escaped</w:t></w:r></w:p>")
                }
                images.forEachIndexed { idx, (imgName, _, dims) ->
                    val wPx = dims.first.coerceAtLeast(1)
                    val hPx = dims.second.coerceAtLeast(1)
                    val cx = maxEmuW
                    val cy = (cx * hPx / wPx).coerceAtLeast(100_000L).coerceAtMost(8_200_000L)
                    val rId = "rIdImg${idx + 1}"
                    val docPrId = idx + 1
                    append(
                        """<w:p><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0">""" +
                            """<wp:extent cx="$cx" cy="$cy"/><wp:docPr id="$docPrId" name="$imgName"/>""" +
                            """<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">""" +
                            """<pic:pic><pic:nvPicPr><pic:cNvPr id="$docPrId" name="$imgName"/><pic:cNvPicPr/></pic:nvPicPr>""" +
                            """<pic:blipFill><a:blip r:embed="$rId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>""" +
                            """<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>""" +
                            """<a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>""" +
                            """</a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
                    )
                }
                append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720"/></w:sectPr>""")
                append("</w:body></w:document>")
            }
            addText("word/document.xml", bodyXml)

            images.forEach { (imgName, imgBytes, _) ->
                zip.putNextEntry(ZipEntry("word/media/$imgName"))
                zip.write(imgBytes)
                zip.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun xmlEscape(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
