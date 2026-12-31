package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class SourceImage(
    val uri: Uri,
    val name: String,
    val originalBytes: ByteArray,
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val formatLabel: String,
    val dpi: Int?
)

data class ProcessedOutput(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String,
    val formatLabel: String,
    val width: Int? = null,
    val height: Int? = null,
    val dpi: Int? = null,
    val previewBitmap: Bitmap? = null,
    val extraCount: Int = 1
)

object ImageIo {

    fun formatBytes(sizeBytes: Long): String {
        return when {
            sizeBytes < 1024L -> "$sizeBytes B"
            sizeBytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", sizeBytes / (1024.0 * 1024.0))
        }
    }

    fun formatBytes(sizeBytes: Int): String = formatBytes(sizeBytes.toLong())

    suspend fun loadSourceImage(context: Context, uri: Uri, maxDimension: Int = 2400): SourceImage? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
                val name = queryFileName(context, uri) ?: "image_${System.currentTimeMillis()}"
                val mime = resolver.getType(uri).orEmpty()
                val format = detectFormat(rawBytes, mime, name)
                val dpi = DpiEngine.readDpi(rawBytes)

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)

                var sampleSize = 1
                while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                    ?: return@withContext null
                val oriented = applyExifOrientation(rawBytes, decoded)

                SourceImage(
                    uri = uri,
                    name = name,
                    originalBytes = rawBytes,
                    bitmap = oriented,
                    width = oriented.width,
                    height = oriented.height,
                    formatLabel = format,
                    dpi = dpi
                )
            } catch (_: Exception) {
                null
            }
        }

    fun detectFormat(bytes: ByteArray, mime: String, name: String): String {
        if (bytes.size >= 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xD8) return "JPG"
            if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return "PNG"
            if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46) return "WEBP"
            if (b0 == 0x42 && b1 == 0x4D) return "BMP"
        }
        return when {
            mime.contains("png", true) || name.endsWith(".png", true) -> "PNG"
            mime.contains("webp", true) || name.endsWith(".webp", true) -> "WEBP"
            mime.contains("bmp", true) || name.endsWith(".bmp", true) -> "BMP"
            else -> "JPG"
        }
    }

    private fun applyExifOrientation(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        return try {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                else -> return bitmap
            }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        } catch (_: Exception) {
            bitmap
        }
    }

    fun queryFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        }
    }

    fun stripExtension(name: String): String {
        val idx = name.lastIndexOf('.')
        return if (idx > 0) name.substring(0, idx) else name
    }

    fun createZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            val usedNames = mutableSetOf<String>()
            entries.forEach { (rawName, data) ->
                var uniqueName = rawName
                var counter = 1
                while (!usedNames.add(uniqueName)) {
                    val base = stripExtension(rawName)
                    val ext = rawName.substringAfterLast('.', "")
                    uniqueName = if (ext.isNotEmpty()) "${base}_$counter.$ext" else "${base}_$counter"
                    counter++
                }
                zip.putNextEntry(ZipEntry(uniqueName))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    suspend fun saveToDevice(context: Context, output: ProcessedOutput): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val isImage = output.mimeType.startsWith("image/")
                    val collection = if (isImage) {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI
                    }
                    val relPath = if (isImage) {
                        "${Environment.DIRECTORY_PICTURES}/ProImageStudio"
                    } else {
                        "${Environment.DIRECTORY_DOWNLOADS}/ProImageStudio"
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, output.fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, output.mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(collection, values)
                        ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry."))
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(output.bytes)
                    } ?: return@withContext Result.failure(IllegalStateException("Could not open output stream."))
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                    Result.success("Saved to $relPath/${output.fileName}")
                } else {
                    val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "ProImageStudio")
                    outDir.mkdirs()
                    val file = File(outDir, output.fileName)
                    FileOutputStream(file).use { it.write(output.bytes) }
                    Result.success("Saved ${file.name}")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun shareOutput(context: Context, output: ProcessedOutput): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val file = File(exportDir, output.fileName)
                FileOutputStream(file).use { it.write(output.bytes) }
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = output.mimeType
                        putExtra(Intent.EXTRA_STREAM, contentUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(intent, "Share ${output.fileName}")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
