package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin animated GIF89a encoder (6x6x6 web-safe 216-color palette + LZW + Netscape loop)
 * and offline animated GIF frame extractor.
 */
object GifEngine {

    suspend fun createAnimatedGif(
        frames: List<Bitmap>,
        delayMs: Int = 350,
        loopForever: Boolean = true,
        maxDimension: Int = 480
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        require(frames.isNotEmpty()) { "Select at least 1 image for GIF creation." }

        val first = frames.first()
        val scale = min(1f, maxDimension.toFloat() / maxOf(first.width, first.height))
        val targetW = (first.width * scale).roundToInt().coerceIn(32, maxDimension)
        val targetH = (first.height * scale).roundToInt().coerceIn(32, maxDimension)
        val delayCentis = (delayMs.coerceIn(40, 5000) / 10)

        val out = ByteArrayOutputStream()
        // GIF89a Header
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        // Logical Screen Descriptor
        writeShortLE(out, targetW)
        writeShortLE(out, targetH)
        // GCT flag=1, color res=7, sort=0, size=7 (256 colors) -> 0xF7
        out.write(0xF7)
        out.write(0) // background color index
        out.write(0) // pixel aspect ratio

        // Global Color Table: 256 RGB triples (6x6x6 cube = 216 + 40 grayscale ramp)
        val palette = build256Palette()
        out.write(palette)

        // Netscape 2.0 Application Extension for looping
        if (loopForever) {
            out.write(0x21) // Extension introducer
            out.write(0xFF) // Application extension
            out.write(11)   // Block size
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(3)    // Sub-block size
            out.write(1)    // Sub-block id
            writeShortLE(out, 0) // 0 = loop forever
            out.write(0)    // Terminator
        }

        val pixels = IntArray(targetW * targetH)
        val indices = ByteArray(targetW * targetH)
        var firstPreview: Bitmap? = null

        frames.forEachIndexed { idx, src ->
            val scaled = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val c = Canvas(scaled)
            c.drawColor(Color.WHITE)
            val fit = min(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
            val dw = src.width * fit
            val dh = src.height * fit
            c.drawBitmap(
                src,
                null,
                android.graphics.RectF((targetW - dw) / 2f, (targetH - dh) / 2f, (targetW + dw) / 2f, (targetH + dh) / 2f),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
            if (idx == 0) firstPreview = scaled

            scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
            for (p in pixels.indices) {
                val col = pixels[p]
                indices[p] = nearestColorIndex(Color.red(col), Color.green(col), Color.blue(col)).toByte()
            }

            // Graphic Control Extension
            out.write(0x21)
            out.write(0xF9)
            out.write(4)
            out.write(0x04) // disposal=1 (leave)
            writeShortLE(out, delayCentis)
            out.write(0) // transparent index unused
            out.write(0) // terminator

            // Image Descriptor
            out.write(0x2C)
            writeShortLE(out, 0) // left
            writeShortLE(out, 0) // top
            writeShortLE(out, targetW)
            writeShortLE(out, targetH)
            out.write(0) // no LCT, not interlaced

            // LZW-encoded image data (minCodeSize = 8)
            out.write(8)
            writeLzwSubBlocks(out, indices, 8)
            out.write(0) // block terminator
        }

        // Trailer
        out.write(0x3B)
        val gifBytes = out.toByteArray()
        ProcessedOutput(
            bytes = gifBytes,
            fileName = "animated_${frames.size}frames.gif",
            mimeType = "image/gif",
            formatLabel = "GIF",
            width = targetW,
            height = targetH,
            previewBitmap = firstPreview,
            extraCount = frames.size
        )
    }

    /**
     * Extracts individual frames from an animated GIF file and bundles them into a downloadable ZIP.
     */
    @Suppress("DEPRECATION")
    suspend fun splitGifFramesZip(context: Context, uri: Uri): Pair<ProcessedOutput, List<Bitmap>> =
        withContext(Dispatchers.IO) {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read GIF file.")
            val entries = mutableListOf<Pair<String, ByteArray>>()
            val previews = mutableListOf<Bitmap>()

            val movie = Movie.decodeByteArray(raw, 0, raw.size)
            if (movie != null && movie.width() > 0 && movie.height() > 0) {
                val duration = movie.duration().coerceAtLeast(100)
                val step = when {
                    duration <= 1500 -> 120
                    duration <= 5000 -> 250
                    else -> (duration / 20).coerceAtLeast(250)
                }
                val frameCount = (duration / step).coerceIn(1, 30)
                for (i in 0 until frameCount) {
                    val bmp = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    canvas.drawColor(Color.WHITE)
                    movie.setTime((i * step).coerceAtMost(duration))
                    movie.draw(canvas, 0f, 0f)
                    val png = CompressionEngine.encode(bmp, Bitmap.CompressFormat.PNG, 100)
                    entries.add("frame_${i + 1}.png" to png)
                    if (previews.size < 16) previews.add(bmp)
                }
            } else {
                val fallback = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size)
                    ?: throw IllegalStateException("File is not a valid GIF image.")
                entries.add("frame_1.png" to CompressionEngine.encode(fallback, Bitmap.CompressFormat.PNG, 100))
                previews.add(fallback)
            }

            val zip = ImageIo.createZip(entries)
            val output = ProcessedOutput(
                bytes = zip,
                fileName = "gif_frames_${entries.size}.zip",
                mimeType = "application/zip",
                formatLabel = "ZIP",
                width = previews.firstOrNull()?.width,
                height = previews.firstOrNull()?.height,
                previewBitmap = previews.firstOrNull(),
                extraCount = entries.size
            )
            output to previews
        }

    private fun build256Palette(): ByteArray {
        val pal = ByteArray(256 * 3)
        var idx = 0
        val levels = intArrayOf(0, 51, 102, 153, 204, 255)
        for (r in levels) {
            for (g in levels) {
                for (b in levels) {
                    pal[idx++] = r.toByte()
                    pal[idx++] = g.toByte()
                    pal[idx++] = b.toByte()
                }
            }
        }
        // Remaining 40 slots: grayscale ramp
        for (i in 0 until 40) {
            val v = (i * 255 / 39).coerceIn(0, 255).toByte()
            pal[idx++] = v; pal[idx++] = v; pal[idx++] = v
        }
        return pal
    }

    private fun nearestColorIndex(r: Int, g: Int, b: Int): Int {
        // Fast O(1) mapping onto the 6x6x6 cube (indices 0..215)
        val ri = ((r + 25) / 51).coerceIn(0, 5)
        val gi = ((g + 25) / 51).coerceIn(0, 5)
        val bi = ((b + 25) / 51).coerceIn(0, 5)
        return ri * 36 + gi * 6 + bi
    }

    private fun writeLzwSubBlocks(out: ByteArrayOutputStream, pixels: ByteArray, minCodeSize: Int) {
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        val maxCodeLimit = 4096

        val subBuf = ByteArray(255)
        var subLen = 0
        var bitBuf = 0
        var bitCount = 0

        fun flushSub() {
            if (subLen > 0) {
                out.write(subLen)
                out.write(subBuf, 0, subLen)
                subLen = 0
            }
        }

        fun emitCode(code: Int, codeSize: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                subBuf[subLen++] = (bitBuf and 0xFF).toByte()
                if (subLen == 255) flushSub()
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        var codeSize = minCodeSize + 1
        var nextCode = eoiCode + 1
        val dict = HashMap<Int, Int>(4096)

        emitCode(clearCode, codeSize)
        if (pixels.isEmpty()) {
            emitCode(eoiCode, codeSize)
            if (bitCount > 0) {
                subBuf[subLen++] = (bitBuf and 0xFF).toByte()
            }
            flushSub()
            return
        }

        var prefix = pixels[0].toInt() and 0xFF
        for (i in 1 until pixels.size) {
            val k = pixels[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val match = dict[key]
            if (match != null) {
                prefix = match
            } else {
                emitCode(prefix, codeSize)
                if (nextCode < maxCodeLimit) {
                    dict[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) {
                        codeSize++
                    }
                } else {
                    emitCode(clearCode, codeSize)
                    dict.clear()
                    codeSize = minCodeSize + 1
                    nextCode = eoiCode + 1
                }
                prefix = k
            }
        }
        emitCode(prefix, codeSize)
        emitCode(eoiCode, codeSize)
        if (bitCount > 0) {
            subBuf[subLen++] = (bitBuf and 0xFF).toByte()
        }
        flushSub()
    }

    private fun writeShortLE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }
}
