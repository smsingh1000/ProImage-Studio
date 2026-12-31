package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.ToolCatalog
import com.example.data.ToolId
import com.example.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProParityAuditTest {

    @Test
    fun increasePdfBytes_safelyPadsBeyondOriginalToExactTarget() {
        val samplePdf = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n".toByteArray(Charsets.US_ASCII)
        val targetBytes = 12_500
        val padded = EcommercePdfEngine.increasePdfBytes(samplePdf, targetBytes)

        assertTrue("Expected padded size >= target", padded.size >= targetBytes)
        val text = String(padded, Charsets.US_ASCII)
        assertTrue("PDF header must remain intact", text.startsWith("%PDF-1.4"))
        assertTrue("Original %%EOF must remain intact", text.contains("%%EOF"))
        // Padding comment must appear after %%EOF so xref byte offsets stay valid
        val eofIdx = text.indexOf("%%EOF")
        assertTrue("Padding must follow %%EOF", eofIdx > 0 && padded.size - eofIdx > 1000)
    }

    @Test
    fun imagesToDocx_createsValidOoxmlZipStructure() = runBlocking {
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(40, 120, 210))

        val out = DocxEngine.imagesToDocx(
            images = listOf(bmp),
            title = "Audit Test Document",
            fileName = "audit.docx"
        )

        assertEquals("DOCX", out.formatLabel)
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", out.mimeType)
        assertTrue("DOCX must be non-empty", out.bytes.isNotEmpty())

        val entries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(out.bytes)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries.add(e.name)
                zis.closeEntry()
            }
        }
        assertTrue("Missing [Content_Types].xml", entries.contains("[Content_Types].xml"))
        assertTrue("Missing word/document.xml", entries.contains("word/document.xml"))
        assertTrue("Missing word/media/image1.jpg", entries.contains("word/media/image1.jpg"))
    }

    @Test
    fun changeAspectRatio_respectsTargetRatiosAcrossAllModes() = runBlocking {
        val src = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.GREEN)

        AspectResizeMode.entries.forEach { mode ->
            val sq = RetouchEffectsEngine.changeAspectRatio(src, 1f, 1f, mode)
            assertEquals("1:1 mode $mode should match width==height", sq.width, sq.height)

            val wide = RetouchEffectsEngine.changeAspectRatio(src, 16f, 9f, mode)
            val actualRatio = wide.width!!.toFloat() / wide.height!!.toFloat()
            assertTrue(
                "16:9 mode $mode ratio was $actualRatio",
                abs(actualRatio - (16f / 9f)) < 0.05f
            )
        }
    }

    @Test
    fun offlineUpscaleAndUnblur_doublesDimensions() = runBlocking {
        val src = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.rgb(180, 180, 180))

        val out = RetouchEffectsEngine.offlineUpscaleAndUnblur(src, scaleFactor = 2, sharpenAmount = 0.6f)
        assertEquals(200, out.width)
        assertEquals(160, out.height)
        assertTrue(out.bytes.isNotEmpty())
    }

    @Test
    fun offlineSmartInpaint_healsDarkSpotUsingSurroundingPixels() = runBlocking {
        val w = 100
        val h = 100
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.rgb(230, 230, 230))
        // Paint dark spot at center (50, 50)
        for (y in 47..53) {
            for (x in 47..53) {
                src.setPixel(x, y, Color.rgb(15, 15, 15))
            }
        }

        val out = RetouchEffectsEngine.offlineSmartInpaint(
            source = src,
            maskMarks = listOf(HealSpot(xFrac = 0.5f, yFrac = 0.5f, radiusFrac = 0.08f))
        )
        val healed = out.previewBitmap!!.getPixel(50, 50)
        assertTrue("Center pixel should be significantly lighter after inpaint (r=${Color.red(healed)})", Color.red(healed) > 150)
    }

    @Test
    fun passportPresetsAndFormatTargets_includeRequestedParityEntries() {
        val labels = PassportEngine.passportSizes.map { it.label }
        val ids = PassportEngine.passportSizes.map { it.id }

        assertTrue("Missing 3×4 Inch preset", labels.any { it.contains("3×4 Inch") })
        assertTrue("Missing 4×6 Inch preset", labels.any { it.contains("4×6 Inch") })
        assertTrue("Missing 600×600 preset", labels.any { it.contains("600×600") })
        assertTrue("Missing Square Crop preset", labels.any { it.contains("Square Crop") })
        assertTrue("Missing Crop PNG preset", ids.contains("crop_png_sq"))

        assertTrue(ImageFormatTarget.entries.contains(ImageFormatTarget.JFIF_TO_JPG))
        assertTrue(ImageFormatTarget.entries.contains(ImageFormatTarget.AVIF_TO_JPG))
    }

    @Test
    fun cropPngPreset_exportsLosslessPng() = runBlocking {
        val src = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.BLUE)
        val preset = PassportEngine.passportSizes.first { it.id == "crop_png_sq" }

        val out = PassportEngine.renderGovtPreset(src, preset)
        assertEquals("PNG", out.formatLabel)
        assertEquals("image/png", out.mimeType)
        assertEquals(out.width, out.height)
    }

    @Test
    fun bilingualCatalogSearch_findsEveryModule14To19Tool() {
        assertEquals(60, ToolId.entries.size)

        assertTrue(ToolCatalog.search("flipkart").contains(ToolId.FLIPKART_LABEL_CROPPER))
        assertTrue(ToolCatalog.search("फ्लिपकार्ट").contains(ToolId.FLIPKART_LABEL_CROPPER))
        assertTrue(ToolCatalog.search("docx").contains(ToolId.DOCX_CONVERTER))
        assertTrue(ToolCatalog.search("invoice").contains(ToolId.INVOICE_GENERATOR))
        assertTrue(ToolCatalog.search("चालान").contains(ToolId.INVOICE_GENERATOR))
        assertTrue(ToolCatalog.search("mp4").contains(ToolId.PHOTOS_TO_VIDEO))
        assertTrue(ToolCatalog.search("deep fry").contains(ToolId.MOTION_DEEP_FRY))
        assertTrue(ToolCatalog.search("blemish").contains(ToolId.RETOUCH_HEAL))
        assertTrue(ToolCatalog.search("exif editor").contains(ToolId.EXIF_EDITOR))
        assertTrue(ToolCatalog.search("ai face").contains(ToolId.AI_FACE_GENERATOR))
        assertTrue(ToolCatalog.search("jfif").contains(ToolId.FORMAT_CONVERTER))
        assertTrue(ToolCatalog.search("avif").contains(ToolId.FORMAT_CONVERTER))
        assertTrue(ToolCatalog.search("150kb").contains(ToolId.EXACT_COMPRESSOR))
    }
}
