package com.example.engine

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.roundToInt

/**
 * Genuine binary DPI metadata reader & rewriter for JPEG (JFIF APP0) and PNG (pHYs with CRC32).
 */
object DpiEngine {

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )

    fun readDpi(bytes: ByteArray): Int? {
        if (bytes.size >= 20 && isJpeg(bytes)) return readJpegDpi(bytes)
        if (bytes.size >= 24 && isPng(bytes)) return readPngDpi(bytes)
        return null
    }

    fun isJpeg(bytes: ByteArray): Boolean =
        bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xD8

    fun isPng(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        for (i in 0..7) if (bytes[i] != PNG_SIGNATURE[i]) return false
        return true
    }

    private fun readJpegDpi(bytes: ByteArray): Int? {
        var idx = 2
        while (idx + 4 < bytes.size) {
            if ((bytes[idx].toInt() and 0xFF) != 0xFF) break
            while (idx + 1 < bytes.size && (bytes[idx + 1].toInt() and 0xFF) == 0xFF) idx++
            if (idx + 4 >= bytes.size) break
            val marker = bytes[idx + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) break // SOS / EOI
            val segLen = readUInt16BE(bytes, idx + 2)
            if (segLen < 2 || idx + 2 + segLen > bytes.size) break
            if (marker == 0xE0 && segLen >= 16) {
                // Check "JFIF\0"
                val idOk = bytes[idx + 4] == 'J'.code.toByte() &&
                    bytes[idx + 5] == 'F'.code.toByte() &&
                    bytes[idx + 6] == 'I'.code.toByte() &&
                    bytes[idx + 7] == 'F'.code.toByte() &&
                    bytes[idx + 8] == 0.toByte()
                if (idOk) {
                    val units = bytes[idx + 11].toInt() and 0xFF
                    val xDensity = readUInt16BE(bytes, idx + 12)
                    return when (units) {
                        1 -> if (xDensity > 0) xDensity else null // dots per inch
                        2 -> if (xDensity > 0) (xDensity * 2.54).roundToInt() else null // dots per cm
                        else -> null
                    }
                }
            }
            idx += 2 + segLen
        }
        return null
    }

    private fun readPngDpi(bytes: ByteArray): Int? {
        var idx = 8
        while (idx + 12 <= bytes.size) {
            val length = readInt32BE(bytes, idx)
            if (length < 0 || idx + 12 + length > bytes.size) break
            val type = String(bytes, idx + 4, 4, Charsets.US_ASCII)
            if (type == "pHYs" && length == 9) {
                val ppuX = readInt32BE(bytes, idx + 8)
                val unit = bytes[idx + 16].toInt() and 0xFF
                if (unit == 1 && ppuX > 0) {
                    return (ppuX * 0.0254).roundToInt()
                }
            }
            if (type == "IDAT" || type == "IEND") break
            idx += 12 + length
        }
        return null
    }

    fun setJpegDpi(bytes: ByteArray, dpi: Int): ByteArray {
        if (!isJpeg(bytes)) return bytes
        val safeDpi = dpi.coerceIn(1, 65535)
        // Look for existing APP0 JFIF segment and patch in-place
        var idx = 2
        while (idx + 4 < bytes.size) {
            if ((bytes[idx].toInt() and 0xFF) != 0xFF) break
            while (idx + 1 < bytes.size && (bytes[idx + 1].toInt() and 0xFF) == 0xFF) idx++
            if (idx + 4 >= bytes.size) break
            val marker = bytes[idx + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) break
            val segLen = readUInt16BE(bytes, idx + 2)
            if (segLen < 2 || idx + 2 + segLen > bytes.size) break
            if (marker == 0xE0 && segLen >= 16) {
                val idOk = bytes[idx + 4] == 'J'.code.toByte() &&
                    bytes[idx + 5] == 'F'.code.toByte() &&
                    bytes[idx + 6] == 'I'.code.toByte() &&
                    bytes[idx + 7] == 'F'.code.toByte() &&
                    bytes[idx + 8] == 0.toByte()
                if (idOk) {
                    val copy = bytes.copyOf()
                    copy[idx + 11] = 1 // 1 = DPI (dots per inch)
                    writeUInt16BE(copy, idx + 12, safeDpi) // X density
                    writeUInt16BE(copy, idx + 14, safeDpi) // Y density
                    return copy
                }
            }
            idx += 2 + segLen
        }
        // No APP0 found: insert a fresh 18-byte JFIF APP0 right after SOI
        val app0 = ByteArray(18)
        app0[0] = 0xFF.toByte()
        app0[1] = 0xE0.toByte()
        writeUInt16BE(app0, 2, 16) // segment length
        app0[4] = 'J'.code.toByte()
        app0[5] = 'F'.code.toByte()
        app0[6] = 'I'.code.toByte()
        app0[7] = 'F'.code.toByte()
        app0[8] = 0
        app0[9] = 1 // major version
        app0[10] = 1 // minor version
        app0[11] = 1 // units = DPI
        writeUInt16BE(app0, 12, safeDpi)
        writeUInt16BE(app0, 14, safeDpi)
        app0[16] = 0 // thumbnail width
        app0[17] = 0 // thumbnail height

        val out = ByteArrayOutputStream(bytes.size + app0.size)
        out.write(bytes, 0, 2) // SOI
        out.write(app0)
        out.write(bytes, 2, bytes.size - 2)
        return out.toByteArray()
    }

    fun setPngDpi(bytes: ByteArray, dpi: Int): ByteArray {
        if (!isPng(bytes)) return bytes
        val safeDpi = dpi.coerceIn(1, 20000)
        val pixelsPerMeter = (safeDpi / 0.0254).roundToInt()

        // Build valid pHYs chunk: length(4) + "pHYs"(4) + ppuX(4) + ppuY(4) + unit(1) + crc(4)
        val chunkData = ByteArray(13)
        chunkData[0] = 'p'.code.toByte()
        chunkData[1] = 'H'.code.toByte()
        chunkData[2] = 'Y'.code.toByte()
        chunkData[3] = 's'.code.toByte()
        writeInt32BE(chunkData, 4, pixelsPerMeter)
        writeInt32BE(chunkData, 8, pixelsPerMeter)
        chunkData[12] = 1 // meter unit

        val crc = CRC32().apply { update(chunkData) }.value.toInt()
        val physChunk = ByteArrayOutputStream(21).apply {
            val lenBuf = ByteArray(4)
            writeInt32BE(lenBuf, 0, 9)
            write(lenBuf)
            write(chunkData)
            val crcBuf = ByteArray(4)
            writeInt32BE(crcBuf, 0, crc)
            write(crcBuf)
        }.toByteArray()

        // Rebuild PNG skipping any existing pHYs and inserting the new one right after IHDR
        val out = ByteArrayOutputStream(bytes.size + 21)
        out.write(bytes, 0, 8) // signature
        var idx = 8
        var inserted = false
        while (idx + 12 <= bytes.size) {
            val length = readInt32BE(bytes, idx)
            val totalChunkLen = 12 + length
            if (length < 0 || idx + totalChunkLen > bytes.size) break
            val type = String(bytes, idx + 4, 4, Charsets.US_ASCII)
            if (type == "pHYs") {
                idx += totalChunkLen
                continue
            }
            out.write(bytes, idx, totalChunkLen)
            if (type == "IHDR" && !inserted) {
                out.write(physChunk)
                inserted = true
            }
            idx += totalChunkLen
        }
        return out.toByteArray()
    }

    fun applyDpi(bytes: ByteArray, dpi: Int): ByteArray = when {
        isJpeg(bytes) -> setJpegDpi(bytes, dpi)
        isPng(bytes) -> setPngDpi(bytes, dpi)
        else -> bytes
    }

    fun convertToPx(value: Float, unit: ResizeUnit, dpi: Int): Int {
        val safeDpi = dpi.coerceAtLeast(1)
        val px = when (unit) {
            ResizeUnit.PX -> value
            ResizeUnit.IN -> value * safeDpi
            ResizeUnit.CM -> (value / 2.54f) * safeDpi
            ResizeUnit.MM -> (value / 25.4f) * safeDpi
        }
        return px.roundToInt().coerceAtLeast(1)
    }

    fun convertFromPx(px: Int, unit: ResizeUnit, dpi: Int): Float {
        val safeDpi = dpi.coerceAtLeast(1)
        return when (unit) {
            ResizeUnit.PX -> px.toFloat()
            ResizeUnit.IN -> px.toFloat() / safeDpi
            ResizeUnit.CM -> (px.toFloat() / safeDpi) * 2.54f
            ResizeUnit.MM -> (px.toFloat() / safeDpi) * 25.4f
        }
    }

    private fun readUInt16BE(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun writeUInt16BE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value shr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }

    private fun readInt32BE(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)

    private fun writeInt32BE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value shr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value shr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value shr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }
}

enum class ResizeUnit(val label: String) {
    PX("PX"),
    CM("CM"),
    MM("MM"),
    IN("IN")
}
