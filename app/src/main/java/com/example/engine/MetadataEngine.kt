package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.Locale

data class ExifField(val label: String, val value: String)

data class ExifReport(
    val fields: List<ExifField>,
    val hasGps: Boolean,
    val tagCount: Int
)

object MetadataEngine {

    suspend fun readExifReport(source: SourceImage): ExifReport = withContext(Dispatchers.IO) {
        val fields = mutableListOf<ExifField>()
        fields.add(ExifField("File Name", source.name))
        fields.add(ExifField("Dimensions", "${source.width} × ${source.height} px"))
        fields.add(ExifField("File Size", ImageIo.formatBytes(source.originalBytes.size)))
        fields.add(ExifField("Format", source.formatLabel))
        source.dpi?.let { fields.add(ExifField("Header DPI", "$it DPI")) }

        var exifTagCount = 0
        var hasGps = false

        try {
            val exif = ExifInterface(ByteArrayInputStream(source.originalBytes))
            val tagPairs = listOf(
                "Camera Make" to ExifInterface.TAG_MAKE,
                "Camera Model" to ExifInterface.TAG_MODEL,
                "Date Taken" to ExifInterface.TAG_DATETIME_ORIGINAL,
                "Date Modified" to ExifInterface.TAG_DATETIME,
                "Software" to ExifInterface.TAG_SOFTWARE,
                "Orientation" to ExifInterface.TAG_ORIENTATION,
                "Aperture" to ExifInterface.TAG_F_NUMBER,
                "Exposure Time" to ExifInterface.TAG_EXPOSURE_TIME,
                "ISO" to @Suppress("DEPRECATION") ExifInterface.TAG_ISO_SPEED_RATINGS,
                "Focal Length" to ExifInterface.TAG_FOCAL_LENGTH,
                "Flash" to ExifInterface.TAG_FLASH,
                "White Balance" to ExifInterface.TAG_WHITE_BALANCE
            )
            for ((label, tag) in tagPairs) {
                val raw = exif.getAttribute(tag)
                if (!raw.isNullOrBlank()) {
                    val formatted = if (tag == ExifInterface.TAG_ORIENTATION) {
                        orientationName(raw.toIntOrNull() ?: 0)
                    } else raw
                    fields.add(ExifField(label, formatted))
                    exifTagCount++
                }
            }

            val latLong = FloatArray(2)
            @Suppress("DEPRECATION")
            if (exif.getLatLong(latLong)) {
                hasGps = true
                exifTagCount += 2
                fields.add(
                    ExifField(
                        "GPS Coordinates",
                        String.format(Locale.US, "%.6f, %.6f", latLong[0], latLong[1])
                    )
                )
            }
        } catch (_: Exception) {
            // Non-JPEG formats may have no EXIF block
        }

        ExifReport(fields = fields, hasGps = hasGps, tagCount = exifTagCount)
    }

    /**
     * Strips ALL EXIF, GPS, camera & MakerNote metadata by freshly redrawing pixels onto a clean
     * Canvas and re-encoding without metadata segments.
     */
    suspend fun stripAllMetadata(
        source: SourceImage,
        outputFormat: String = "JPG",
        quality: Int = 94
    ): Pair<ProcessedOutput, Int> = withContext(Dispatchers.Default) {
        val beforeReport = readExifReport(source)
        val cleanBmp = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(cleanBmp)
        val isPng = outputFormat.equals("PNG", true)
        if (!isPng) canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source.bitmap, 0f, 0f, null)

        val cleanBytes = if (isPng) {
            CompressionEngine.encode(cleanBmp, Bitmap.CompressFormat.PNG, 100)
        } else {
            CompressionEngine.encode(cleanBmp, Bitmap.CompressFormat.JPEG, quality)
        }
        val out = ProcessedOutput(
            bytes = cleanBytes,
            fileName = "${ImageIo.stripExtension(source.name)}_clean.${if (isPng) "png" else "jpg"}",
            mimeType = if (isPng) "image/png" else "image/jpeg",
            formatLabel = if (isPng) "PNG" else "JPG",
            width = cleanBmp.width,
            height = cleanBmp.height,
            previewBitmap = cleanBmp
        )
        out to beforeReport.tagCount
    }

    private fun orientationName(value: Int): String = when (value) {
        ExifInterface.ORIENTATION_NORMAL -> "Normal (0°)"
        ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90° CW"
        ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180°"
        ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270° CW"
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flipped Horizontal"
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped Vertical"
        else -> "Tag $value"
    }
}
