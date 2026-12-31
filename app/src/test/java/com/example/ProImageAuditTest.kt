package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.engine.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Random
import java.util.zip.CRC32

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProImageAuditTest {

    private fun createHighEntropyPhoto(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rng = Random(42L)
        val pixels = IntArray(w * h)
        for (i in pixels.indices) {
            val r = rng.nextInt(256)
            val g = rng.nextInt(256)
            val b = rng.nextInt(256)
            pixels[i] = Color.rgb(r, g, b)
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    }

    @Test
    fun `compressor strictly hits 15KB 20KB 50KB on high entropy photo`() = runTest {
        val noisy = createHighEntropyPhoto(2000, 1500)
        for (targetKb in listOf(15, 20, 50)) {
            val targetBytes = targetKb * 1024
            val result = CompressionEngine.compressToTargetBytes(noisy, targetBytes, "JPG", dpi = 200)
            assertTrue(
                "Expected <= $targetBytes bytes for ${targetKb}KB target, got ${result.bytes.size}",
                result.bytes.size <= targetBytes
            )
            assertTrue("Output must be valid JPEG", DpiEngine.isJpeg(result.bytes))
            assertEquals("Embedded DPI must be 200", 200, DpiEngine.readDpi(result.bytes))
            val decoded = BitmapFactory.decodeByteArray(result.bytes, 0, result.bytes.size)
            assertNotNull("Compressed ${targetKb}KB JPEG must decode cleanly", decoded)
        }
    }

    @Test
    fun `size increaser boosts small jpeg cleanly with valid COM padding`() = runTest {
        val small = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(60, 100, 220))
        }
        val targetBytes = 100 * 1024
        val result = CompressionEngine.increaseJpegSize(small, targetBytes, dpi = 300)
        assertTrue(
            "Expected >= ${targetBytes - 8} bytes, got ${result.bytes.size}",
            result.bytes.size >= targetBytes - 8
        )
        assertTrue("Output must be valid JPEG", DpiEngine.isJpeg(result.bytes))
        assertEquals(300, DpiEngine.readDpi(result.bytes))
        val decoded = BitmapFactory.decodeByteArray(result.bytes, 0, result.bytes.size)
        assertNotNull("Padded JPEG must remain decodable", decoded)
    }

    @Test
    fun `dpi engine rewrites valid JPEG JFIF APP0 and PNG pHYs with valid CRC32`() {
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(16, 185, 129))
        }
        val baseJpeg = CompressionEngine.encode(bmp, Bitmap.CompressFormat.JPEG, 90)
        val basePng = CompressionEngine.encode(bmp, Bitmap.CompressFormat.PNG, 100)

        for (dpi in listOf(100, 200, 300, 600)) {
            val jpegOut = DpiEngine.setJpegDpi(baseJpeg, dpi)
            assertEquals("JPEG DPI mismatch for $dpi", dpi, DpiEngine.readDpi(jpegOut))
            assertNotNull("JPEG must decode after DPI patch", BitmapFactory.decodeByteArray(jpegOut, 0, jpegOut.size))

            val pngOut = DpiEngine.setPngDpi(basePng, dpi)
            assertEquals("PNG DPI mismatch for $dpi", dpi, DpiEngine.readDpi(pngOut))
            verifyPngPhysCrc(pngOut)
            assertNotNull("PNG must decode after pHYs patch", BitmapFactory.decodeByteArray(pngOut, 0, pngOut.size))
        }
    }

    private fun verifyPngPhysCrc(png: ByteArray) {
        var idx = 8
        var found = false
        while (idx + 12 <= png.size) {
            val len = ((png[idx].toInt() and 0xFF) shl 24) or
                ((png[idx + 1].toInt() and 0xFF) shl 16) or
                ((png[idx + 2].toInt() and 0xFF) shl 8) or
                (png[idx + 3].toInt() and 0xFF)
            val type = String(png, idx + 4, 4, Charsets.US_ASCII)
            if (type == "pHYs") {
                val crcActual = ((png[idx + 8 + len].toInt() and 0xFF) shl 24) or
                    ((png[idx + 9 + len].toInt() and 0xFF) shl 16) or
                    ((png[idx + 10 + len].toInt() and 0xFF) shl 8) or
                    (png[idx + 11 + len].toInt() and 0xFF)
                val crcCalc = CRC32().apply { update(png, idx + 4, 4 + len) }.value.toInt()
                assertEquals("pHYs CRC32 checksum must match PNG spec", crcCalc, crcActual)
                found = true
                break
            }
            idx += 12 + len
        }
        assertTrue("PNG must contain pHYs chunk", found)
    }

    @Test
    fun `format converter produces valid 24bit BMP, ICO, and parses PDF ranges`() = runTest {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        val bmpOut = PdfAndFormatEngine.convertFormat(bmp, ImageFormatTarget.BMP)
        assertEquals('B'.code.toByte(), bmpOut.bytes[0])
        assertEquals('M'.code.toByte(), bmpOut.bytes[1])
        assertEquals(54 + 64 * 64 * 3, bmpOut.bytes.size)

        val icoOut = PdfAndFormatEngine.convertFormat(bmp, ImageFormatTarget.ICO, icoSize = 32)
        assertEquals(0.toByte(), icoOut.bytes[0])
        assertEquals(0.toByte(), icoOut.bytes[1])
        assertEquals(1.toByte(), icoOut.bytes[2])
        assertEquals(0.toByte(), icoOut.bytes[3])
        assertEquals(32.toByte(), icoOut.bytes[6])

        assertEquals(listOf(0, 1, 2, 4), PdfAndFormatEngine.parsePageRanges("1-3, 5, 2", 6))
    }
}
