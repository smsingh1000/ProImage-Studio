package com.example.engine

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class DesignCanvasPreset(val label: String, val width: Int, val height: Int) {
    INSTAGRAM_SQ("IG Square (1080×1080)", 1080, 1080),
    IG_STORY("Story/Reel (1080×1920)", 1080, 1920),
    POSTER("Poster (1080×1440)", 1080, 1440),
    BANNER("Banner (1200×628)", 1200, 628)
}

enum class DesignShapeKind(val label: String) {
    NONE("None"),
    CARD_PANEL("Card Box"),
    CIRCLE_BADGE("Circle Badge"),
    TOP_STRIPE("Top Banner")
}

data class DesignTextLayer(
    val id: Int,
    val text: String,
    val colorInt: Int,
    val sizeSp: Float,
    val yFrac: Float,
    val bold: Boolean = true
)

data class InvoiceLineItem(
    val description: String,
    val quantity: Double,
    val rate: Double,
    val gstPercent: Double
)

data class InvoiceFormData(
    val businessName: String,
    val businessAddress: String,
    val businessGstin: String,
    val invoiceNumber: String,
    val invoiceDate: String,
    val clientName: String,
    val clientAddress: String,
    val items: List<InvoiceLineItem>,
    val currencySymbol: String = "₹",
    val notes: String = ""
)

data class EditableExifData(
    val titleDescription: String = "",
    val artistAuthor: String = "",
    val copyright: String = "",
    val dateTaken: String = "",
    val cameraMake: String = "",
    val cameraModel: String = ""
)

object StudioCreatorProEngine {

    suspend fun renderDesign(
        preset: DesignCanvasPreset,
        bgColorStart: Int,
        bgColorEnd: Int,
        useGradient: Boolean,
        shapeKind: DesignShapeKind,
        shapeColor: Int,
        textLayers: List<DesignTextLayer>,
        sticker: Bitmap?,
        stickerSizeFrac: Float = 0.28f,
        outputFormat: String = "PNG"
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = preset.width
        val h = preset.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        if (useGradient) {
            val shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), bgColorStart, bgColorEnd, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.shader = shader })
        } else {
            c.drawColor(bgColorStart)
        }

        val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shapeColor }
        when (shapeKind) {
            DesignShapeKind.NONE -> Unit
            DesignShapeKind.CARD_PANEL -> {
                val pad = w * 0.08f
                c.drawRoundRect(RectF(pad, h * 0.14f, w - pad, h * 0.86f), 42f, 42f, shapePaint)
            }
            DesignShapeKind.CIRCLE_BADGE -> {
                c.drawCircle(w / 2f, h / 2f, min(w, h) * 0.36f, shapePaint)
            }
            DesignShapeKind.TOP_STRIPE -> {
                c.drawRect(0f, 0f, w.toFloat(), h * 0.18f, shapePaint)
            }
        }

        if (sticker != null) {
            val maxSide = min(w, h) * stickerSizeFrac.coerceIn(0.12f, 0.72f)
            val fit = min(maxSide / sticker.width, maxSide / sticker.height)
            val sw = sticker.width * fit
            val sh = sticker.height * fit
            c.drawBitmap(
                sticker,
                null,
                RectF((w - sw) / 2f, h * 0.19f, (w + sw) / 2f, h * 0.19f + sh),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
        }

        textLayers.filter { it.text.isNotBlank() }.forEach { layer ->
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layer.colorInt
                textSize = (layer.sizeSp * (w / 420f)).coerceIn(22f, 180f)
                typeface = Typeface.create(Typeface.SANS_SERIF, if (layer.bold) Typeface.BOLD else Typeface.NORMAL)
            }
            val layout = StaticLayout.Builder.obtain(layer.text, 0, layer.text.length, tp, (w * 0.84f).roundToInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            val topY = (layer.yFrac * h - layout.height / 2f).coerceIn(24f, (h - layout.height - 24f).coerceAtLeast(24f))
            c.save()
            c.translate(w * 0.08f, topY)
            layout.draw(c)
            c.restore()
        }

        val isPng = outputFormat.equals("PNG", true)
        val bytes = if (isPng) {
            CompressionEngine.encode(bmp, Bitmap.CompressFormat.PNG, 100)
        } else {
            CompressionEngine.encode(bmp, Bitmap.CompressFormat.JPEG, 94)
        }
        ProcessedOutput(
            bytes = bytes,
            fileName = "design_${preset.width}x${preset.height}.${if (isPng) "png" else "jpg"}",
            mimeType = if (isPng) "image/png" else "image/jpeg",
            formatLabel = if (isPng) "PNG" else "JPG",
            width = w,
            height = h,
            previewBitmap = bmp
        )
    }

    /**
     * Generates a clean, printable GST/Tax Invoice as PDF or high-resolution PNG.
     */
    suspend fun generateInvoice(
        data: InvoiceFormData,
        exportAsPdf: Boolean = true
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val w = 1240
        val h = 1754
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)

        val primary = Color.rgb(37, 99, 235)
        val inkDark = Color.rgb(15, 23, 42)
        val inkMuted = Color.rgb(100, 116, 139)
        val rowBg = Color.rgb(241, 245, 249)

        // Header Accent Bar
        c.drawRect(0f, 0f, w.toFloat(), 180f, Paint().apply { color = primary })
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText(data.businessName.ifBlank { "Your Business" }, 72f, 92f, titleP)
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(219, 234, 254); textSize = 24f }
        if (data.businessAddress.isNotBlank()) c.drawText(data.businessAddress.take(64), 72f, 130f, subWhite)
        if (data.businessGstin.isNotBlank()) c.drawText("GSTIN: ${data.businessGstin}", 72f, 160f, subWhite)

        titleP.textAlign = Paint.Align.RIGHT
        titleP.textSize = 38f
        c.drawText("TAX INVOICE", w - 72f, 94f, titleP)
        subWhite.textAlign = Paint.Align.RIGHT
        c.drawText("#${data.invoiceNumber.ifBlank { "INV-001" }}", w - 72f, 130f, subWhite)
        c.drawText("Date: ${data.invoiceDate}", w - 72f, 160f, subWhite)

        // Bill To section
        val labelP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary; textSize = 20f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkDark; textSize = 24f }
        val mutedP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMuted; textSize = 22f }
        c.drawText("BILL TO", 72f, 245f, labelP)
        c.drawText(data.clientName.ifBlank { "Client Name" }, 72f, 282f, bodyP)
        if (data.clientAddress.isNotBlank()) c.drawText(data.clientAddress.take(70), 72f, 316f, mutedP)

        // Table Header
        var y = 390f
        c.drawRoundRect(RectF(72f, y, w - 72f, y + 58f), 10f, 10f, Paint().apply { color = inkDark })
        val thP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 22f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText("ITEM DESCRIPTION", 96f, y + 37f, thP)
        thP.textAlign = Paint.Align.RIGHT
        c.drawText("QTY", 710f, y + 37f, thP)
        c.drawText("RATE", 865f, y + 37f, thP)
        c.drawText("GST%", 985f, y + 37f, thP)
        c.drawText("AMOUNT", w - 96f, y + 37f, thP)
        y += 68f

        var subtotal = 0.0
        var totalTax = 0.0
        val rowNumP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkDark; textSize = 23f; textAlign = Paint.Align.RIGHT }
        data.items.forEachIndexed { idx, item ->
            val lineBase = item.quantity * item.rate
            val lineTax = lineBase * (item.gstPercent / 100.0)
            subtotal += lineBase
            totalTax += lineTax

            if (idx % 2 == 1) {
                c.drawRect(72f, y, w - 72f, y + 58f, Paint().apply { color = rowBg })
            }
            c.drawText(item.description.ifBlank { "Item ${idx + 1}" }.take(34), 96f, y + 37f, bodyP)
            c.drawText(String.format(Locale.US, "%.0f", item.quantity), 710f, y + 37f, rowNumP)
            c.drawText(String.format(Locale.US, "%.2f", item.rate), 865f, y + 37f, rowNumP)
            c.drawText(String.format(Locale.US, "%.0f%%", item.gstPercent), 985f, y + 37f, rowNumP)
            c.drawText("${data.currencySymbol}${String.format(Locale.US, "%.2f", lineBase + lineTax)}", w - 96f, y + 37f, rowNumP)
            y += 58f
        }

        // Totals Card
        val grandTotal = subtotal + totalTax
        y += 36f
        val boxLeft = 690f
        c.drawLine(72f, y - 16f, w - 72f, y - 16f, Paint().apply { color = Color.LTGRAY; strokeWidth = 2f })
        c.drawText("Subtotal:", boxLeft, y + 24f, mutedP)
        c.drawText("${data.currencySymbol}${String.format(Locale.US, "%.2f", subtotal)}", w - 96f, y + 24f, rowNumP)
        c.drawText("Total GST / Tax:", boxLeft, y + 64f, mutedP)
        c.drawText("${data.currencySymbol}${String.format(Locale.US, "%.2f", totalTax)}", w - 96f, y + 64f, rowNumP)

        c.drawRoundRect(RectF(boxLeft - 24f, y + 88f, w - 72f, y + 158f), 12f, 12f, Paint().apply { color = primary })
        val grandP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 30f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText("GRAND TOTAL", boxLeft, y + 134f, grandP)
        grandP.textAlign = Paint.Align.RIGHT
        c.drawText("${data.currencySymbol}${String.format(Locale.US, "%.2f", grandTotal)}", w - 96f, y + 134f, grandP)

        if (data.notes.isNotBlank()) {
            c.drawText("NOTES", 72f, y + 220f, labelP)
            c.drawText(data.notes.take(86), 72f, y + 258f, mutedP)
        }
        c.drawText("Generated offline with ProImage Studio", 72f, h - 64f, mutedP)

        val safeNum = data.invoiceNumber.replace("[^A-Za-z0-9_-]".toRegex(), "_").ifBlank { "001" }
        if (exportAsPdf) {
            val pdf = PdfDocument()
            val info = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdf.startPage(info)
            page.canvas.drawBitmap(bmp, null, Rect(0, 0, 595, 842), Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(page)
            val baos = ByteArrayOutputStream()
            pdf.writeTo(baos)
            pdf.close()
            ProcessedOutput(
                bytes = baos.toByteArray(),
                fileName = "invoice_${safeNum}.pdf",
                mimeType = "application/pdf",
                formatLabel = "PDF",
                width = w,
                height = h,
                previewBitmap = bmp
            )
        } else {
            val png = CompressionEngine.encode(bmp, Bitmap.CompressFormat.PNG, 100)
            ProcessedOutput(
                bytes = png,
                fileName = "invoice_${safeNum}.png",
                mimeType = "image/png",
                formatLabel = "PNG",
                width = w,
                height = h,
                previewBitmap = bmp
            )
        }
    }

    fun readEditableExif(source: SourceImage): EditableExifData {
        return try {
            val exif = ExifInterface(ByteArrayInputStream(source.originalBytes))
            EditableExifData(
                titleDescription = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION).orEmpty(),
                artistAuthor = exif.getAttribute(ExifInterface.TAG_ARTIST).orEmpty(),
                copyright = exif.getAttribute(ExifInterface.TAG_COPYRIGHT).orEmpty(),
                dateTaken = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).orEmpty(),
                cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty(),
                cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty()
            )
        } catch (_: Exception) {
            EditableExifData()
        }
    }

    /**
     * Writes real edited EXIF tags into a JPEG file using Android's native ExifInterface.saveAttributes().
     */
    suspend fun writeEditedJpegExif(
        context: Context,
        source: SourceImage,
        edits: EditableExifData
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val jpegBytes = if (source.formatLabel == "JPG") {
            source.originalBytes
        } else {
            CompressionEngine.encode(source.bitmap, Bitmap.CompressFormat.JPEG, 94)
        }
        val temp = File(context.cacheDir, "exif_edit_tmp.jpg")
        FileOutputStream(temp).use { it.write(jpegBytes) }

        val exif = ExifInterface(temp.absolutePath)
        exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, edits.titleDescription.trim().ifEmpty { null })
        exif.setAttribute(ExifInterface.TAG_ARTIST, edits.artistAuthor.trim().ifEmpty { null })
        exif.setAttribute(ExifInterface.TAG_COPYRIGHT, edits.copyright.trim().ifEmpty { null })
        if (edits.dateTaken.isNotBlank()) {
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, edits.dateTaken.trim())
            exif.setAttribute(ExifInterface.TAG_DATETIME, edits.dateTaken.trim())
        }
        exif.setAttribute(ExifInterface.TAG_MAKE, edits.cameraMake.trim().ifEmpty { null })
        exif.setAttribute(ExifInterface.TAG_MODEL, edits.cameraModel.trim().ifEmpty { null })
        exif.saveAttributes()

        val updatedBytes = temp.readBytes()
        temp.delete()

        ProcessedOutput(
            bytes = updatedBytes,
            fileName = "${ImageIo.stripExtension(source.name)}_exif_edited.jpg",
            mimeType = "image/jpeg",
            formatLabel = "JPG",
            width = source.width,
            height = source.height,
            dpi = DpiEngine.readDpi(updatedBytes),
            previewBitmap = source.bitmap
        )
    }
}
