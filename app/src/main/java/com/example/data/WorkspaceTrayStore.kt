package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.engine.ImageIo
import com.example.engine.ProcessedOutput
import com.example.engine.SourceImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class TrayItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val formatLabel: String,
    val sizeBytes: Long,
    val width: Int?,
    val height: Int?,
    val createdAt: Long,
    val fileNameOnDisk: String,
    val thumbFileOnDisk: String?
) {
    val isImage: Boolean get() = mimeType.startsWith("image/") && formatLabel != "GIF"
    val isGif: Boolean get() = formatLabel.equals("GIF", ignoreCase = true) || mimeType == "image/gif"
    val isPdf: Boolean get() = mimeType == "application/pdf" || formatLabel.equals("PDF", ignoreCase = true)
    val isVideo: Boolean get() = mimeType.startsWith("video/")
    val isDocx: Boolean get() = mimeType.contains("wordprocessingml") || formatLabel.equals("DOCX", ignoreCase = true)
}

/**
 * Persistent local offline workspace tray ("My Drive / Quick Tray").
 * Stores real file bytes and metadata JSON in app-private storage (zero cloud dependency).
 */
class WorkspaceTrayStore(private val context: Context) {

    private val trayDir: File = File(context.filesDir, "workspace_tray").apply { mkdirs() }
    private val indexFile: File = File(trayDir, "tray_index.json")

    suspend fun loadItems(): List<TrayItem> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            val raw = indexFile.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val diskName = o.getString("fileNameOnDisk")
                    val f = File(trayDir, diskName)
                    if (!f.exists()) continue
                    add(
                        TrayItem(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            mimeType = o.getString("mimeType"),
                            formatLabel = o.getString("formatLabel"),
                            sizeBytes = o.optLong("sizeBytes", f.length()),
                            width = if (o.has("width") && !o.isNull("width")) o.getInt("width") else null,
                            height = if (o.has("height") && !o.isNull("height")) o.getInt("height") else null,
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            fileNameOnDisk = diskName,
                            thumbFileOnDisk = o.optString("thumbFileOnDisk").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    suspend fun saveSourceImage(src: SourceImage): TrayItem = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString().take(12)
        val ext = when (src.formatLabel.uppercase()) {
            "PNG" -> "png"
            "WEBP" -> "webp"
            "BMP" -> "bmp"
            else -> "jpg"
        }
        val diskName = "tray_${id}.$ext"
        FileOutputStream(File(trayDir, diskName)).use { it.write(src.originalBytes) }
        val thumbName = saveThumb(id, src.bitmap)
        val item = TrayItem(
            id = id,
            name = src.name,
            mimeType = "image/${if (ext == "jpg") "jpeg" else ext}",
            formatLabel = src.formatLabel,
            sizeBytes = src.originalBytes.size.toLong(),
            width = src.width,
            height = src.height,
            createdAt = System.currentTimeMillis(),
            fileNameOnDisk = diskName,
            thumbFileOnDisk = thumbName
        )
        upsert(item)
        item
    }

    suspend fun saveProcessedOutput(out: ProcessedOutput): TrayItem = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString().take(12)
        val safeExt = out.fileName.substringAfterLast('.', out.formatLabel.lowercase()).take(8)
        val diskName = "tray_${id}.$safeExt"
        FileOutputStream(File(trayDir, diskName)).use { it.write(out.bytes) }
        val thumbName = out.previewBitmap?.let { saveThumb(id, it) }
        val item = TrayItem(
            id = id,
            name = out.fileName,
            mimeType = out.mimeType,
            formatLabel = out.formatLabel,
            sizeBytes = out.bytes.size.toLong(),
            width = out.width,
            height = out.height,
            createdAt = System.currentTimeMillis(),
            fileNameOnDisk = diskName,
            thumbFileOnDisk = thumbName
        )
        upsert(item)
        item
    }

    suspend fun deleteItem(id: String): List<TrayItem> = withContext(Dispatchers.IO) {
        val current = loadItems()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            File(trayDir, target.fileNameOnDisk).delete()
            target.thumbFileOnDisk?.let { File(trayDir, it).delete() }
        }
        val remaining = current.filterNot { it.id == id }
        persist(remaining)
        remaining
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        trayDir.listFiles()?.forEach { it.delete() }
        persist(emptyList())
    }

    fun getFile(item: TrayItem): File = File(trayDir, item.fileNameOnDisk)

    fun loadThumbnail(item: TrayItem): Bitmap? {
        val thumbName = item.thumbFileOnDisk ?: return null
        val f = File(trayDir, thumbName)
        if (!f.exists()) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    suspend fun toProcessedOutput(item: TrayItem): ProcessedOutput? = withContext(Dispatchers.IO) {
        val f = getFile(item)
        if (!f.exists()) return@withContext null
        val bytes = f.readBytes()
        val preview = loadThumbnail(item)
        ProcessedOutput(
            bytes = bytes,
            fileName = item.name,
            mimeType = item.mimeType,
            formatLabel = item.formatLabel,
            width = item.width,
            height = item.height,
            previewBitmap = preview
        )
    }

    fun getSharableUri(item: TrayItem): Uri {
        val file = getFile(item)
        // Copy into exports cache dir which is configured in file_paths.xml for FileProvider
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val target = File(exportsDir, item.name)
        file.copyTo(target, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
    }

    suspend fun loadAsSourceImage(item: TrayItem): SourceImage? = withContext(Dispatchers.IO) {
        val f = getFile(item)
        if (!f.exists()) return@withContext null
        val uri = getSharableUri(item)
        ImageIo.loadSourceImage(context, uri)
    }

    private fun saveThumb(id: String, src: Bitmap): String? = runCatching {
        val maxSide = 192
        val scale = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height))
        val tw = (src.width * scale).toInt().coerceAtLeast(16)
        val th = (src.height * scale).toInt().coerceAtLeast(16)
        val thumb = Bitmap.createScaledBitmap(src, tw, th, true)
        val name = "thumb_${id}.jpg"
        FileOutputStream(File(trayDir, name)).use { out ->
            thumb.compress(Bitmap.CompressFormat.JPEG, 78, out)
        }
        name
    }.getOrNull()

    private suspend fun upsert(item: TrayItem) {
        val updated = (listOf(item) + loadItems()).take(40)
        persist(updated)
    }

    private fun persist(items: List<TrayItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("mimeType", item.mimeType)
                put("formatLabel", item.formatLabel)
                put("sizeBytes", item.sizeBytes)
                put("width", item.width)
                put("height", item.height)
                put("createdAt", item.createdAt)
                put("fileNameOnDisk", item.fileNameOnDisk)
                put("thumbFileOnDisk", item.thumbFileOnDisk ?: "")
            })
        }
        indexFile.writeText(arr.toString(), Charsets.UTF_8)
    }
}
