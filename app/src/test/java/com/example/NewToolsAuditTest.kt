package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.data.ToolCatalog
import com.example.data.ToolId
import com.example.engine.ArtisticStyle
import com.example.engine.CreativeLabEngine
import com.example.engine.DevFormatEngine
import com.example.engine.GifEngine
import com.example.engine.IndianIdEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewToolsAuditTest {

    @Test
    fun gifEncoder_emitsValidGif89aHeaderAndTrailer() = runBlocking {
        val f1 = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val f2 = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val out = GifEngine.createAnimatedGif(listOf(f1, f2), delayMs = 200, loopForever = true, maxDimension = 48)
        assertEquals("GIF", out.formatLabel)
        val header = String(out.bytes.copyOfRange(0, 6), Charsets.US_ASCII)
        assertEquals("GIF89a", header)
        assertEquals(0x3B.toByte(), out.bytes.last())
        assertTrue(out.bytes.size > 800)
    }

    @Test
    fun base64RoundTrip_encodesAndDecodesCleanly() = runBlocking {
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val (raw, uri) = DevFormatEngine.imageToBase64(bmp, format = "PNG")
        assertTrue(uri.startsWith("data:image/png;base64,"))
        assertTrue(raw.isNotBlank())
        val decoded = DevFormatEngine.base64ToImage(uri)
        assertEquals(32, decoded.width)
        assertEquals(32, decoded.height)
        assertEquals("PNG", decoded.formatLabel)
    }

    @Test
    fun qrCode_generateAndScanRoundTrip() = runBlocking {
        val expected = "https://example.com/proimage"
        val qrOut = CreativeLabEngine.generateQrCode(expected, sizePx = 512)
        assertEquals("PNG", qrOut.formatLabel)
        assertNotNull(qrOut.previewBitmap)
        val scanned = CreativeLabEngine.scanQrFromBitmap(qrOut.previewBitmap!!)
        assertEquals(expected, scanned)
    }

    @Test
    fun inspectColor_returnsAccurateHexRgbHsl() {
        val info = CreativeLabEngine.inspectColor(Color.rgb(255, 0, 0))
        assertEquals("#FF0000", info.hex)
        assertEquals("rgb(255, 0, 0)", info.rgb)
        assertEquals("hsl(0°, 100%, 50%)", info.hsl)
    }

    @Test
    fun signatureCleaner_removesPaperShadowAndKeepsDarkInk() = runBlocking {
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(215, 210, 195)) // yellowish paper shadow
        for (y in 38..42) {
            for (x in 15..105) {
                bmp.setPixel(x, y, Color.rgb(30, 35, 50))
            }
        }

        val cleaned = IndianIdEngine.cleanSignaturePaper(bmp, sensitivity = 18, transparentBg = false)
        assertNotNull(cleaned.previewBitmap)
        val resultBmp = cleaned.previewBitmap!!
        // Background corner should now be pure white
        val bgCorner = resultBmp.getPixel(5, 5)
        assertTrue(
            "Expected white background corner, got r=${Color.red(bgCorner)} g=${Color.green(bgCorner)} b=${Color.blue(bgCorner)}",
            Color.red(bgCorner) >= 250 && Color.green(bgCorner) >= 250 && Color.blue(bgCorner) >= 250
        )
        // Ink pixel along stroke should be dark
        val strokePx = resultBmp.getPixel(60, 40)
        assertTrue(
            "Expected dark ink pixel (<120), got r=${Color.red(strokePx)} g=${Color.green(strokePx)} b=${Color.blue(strokePx)}",
            Color.red(strokePx) < 120
        )
    }

    @Test
    fun asciiArt_producesTextAndPng() = runBlocking {
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.drawRect(10f, 10f, 54f, 38f, Paint().apply { color = Color.BLACK })
        val (out, ascii) = CreativeLabEngine.applyArtisticFilter(bmp, ArtisticStyle.ASCII_ART)
        assertEquals("PNG", out.formatLabel)
        assertNotNull(ascii)
        assertTrue(ascii!!.contains("@"))
    }

    @Test
    fun bilingualCatalogSearch_findsNewCategory9To13Tools() {
        assertTrue(ToolCatalog.search("aadhaar").any { it == ToolId.ID_CARD_MERGER })
        assertTrue(ToolCatalog.search("आधार").any { it == ToolId.ID_CARD_MERGER })
        assertTrue(ToolCatalog.search("neet").any { it == ToolId.EXAM_SPECIALS_EXPANDED })
        assertTrue(ToolCatalog.search("gif").any { it == ToolId.GIF_STUDIO })
        assertTrue(ToolCatalog.search("exif").any { it == ToolId.EXIF_VIEWER })
        assertTrue(ToolCatalog.search("क्यूआर").any { it == ToolId.QR_CODE_STUDIO })
        assertTrue(ToolCatalog.search("heic").any { it == ToolId.HEIC_CONVERTER })
        assertTrue(ToolCatalog.search("svg").any { it == ToolId.SVG_CONVERTER })
        assertTrue(ToolCatalog.search("base64").any { it == ToolId.BASE64_STUDIO })
    }
}
