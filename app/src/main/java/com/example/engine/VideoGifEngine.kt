package com.example.engine

import android.content.Context
import android.graphics.*
import android.media.*
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

data class VideoMeta(
    val durationMs: Long,
    val width: Int,
    val height: Int
)

enum class VideoAspect(val label: String, val width: Int, val height: Int) {
    SQUARE("1:1 Square", 720, 720),
    LANDSCAPE("16:9 Wide", 960, 540),
    PORTRAIT("9:16 Reel", 540, 960),
    FEED("4:5 Feed", 640, 800)
}

object VideoGifEngine {

    /**
     * Combines multiple images into a real H.264/AVC MP4 slideshow using Android MediaCodec + MediaMuxer
     * with optional smooth cross-fade transitions (100% offline).
     */
    suspend fun photosToMp4(
        context: Context,
        images: List<Bitmap>,
        aspect: VideoAspect,
        slideDurationSec: Float = 2.0f,
        fadeTransition: Boolean = true,
        fps: Int = 15
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        require(images.isNotEmpty()) { "Select at least 1 image for video creation." }
        // Ensure even dimensions required by AVC encoders
        val width = (aspect.width / 2) * 2
        val height = (aspect.height / 2) * 2
        val outFile = File(context.cacheDir, "slideshow_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        val scaledSlides = images.map { fitOnCanvas(it, width, height) }
        val framesPerSlide = (slideDurationSec.coerceIn(0.8f, 6f) * fps).roundToInt().coerceAtLeast(6)
        val fadeFrames = if (fadeTransition && scaledSlides.size > 1) (fps * 0.4f).roundToInt().coerceAtLeast(2) else 0

        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, width * height * 4)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(mime)
        var muxer: MediaMuxer? = null
        var trackIndex = -1
        var muxerStarted = false

        try {
            val chosenColorFormat = pickYuvColorFormat(codec.codecInfo, mime)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, chosenColorFormat)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            val frameUs = 1_000_000L / fps
            var ptsIndex = 0L

            val composite = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(composite)
            val alphaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val argbBuf = IntArray(width * height)
            val yuvBuf = ByteArray(width * height * 3 / 2)

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, ptsIndex * frameUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    }
                }
                while (true) {
                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encoded = codec.getOutputBuffer(outIdx)
                            if (encoded != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    encoded.position(bufferInfo.offset)
                                    encoded.limit(bufferInfo.offset + bufferInfo.size)
                                    muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            for (sIdx in scaledSlides.indices) {
                val curr = scaledSlides[sIdx]
                val next = scaledSlides.getOrNull(sIdx + 1)
                for (f in 0 until framesPerSlide) {
                    canvas.drawBitmap(curr, 0f, 0f, null)
                    if (next != null && fadeFrames > 0 && f >= framesPerSlide - fadeFrames) {
                        val t = (f - (framesPerSlide - fadeFrames) + 1).toFloat() / fadeFrames
                        alphaPaint.alpha = (t.coerceIn(0f, 1f) * 255).roundToInt()
                        canvas.drawBitmap(next, 0f, 0f, alphaPaint)
                    }

                    composite.getPixels(argbBuf, 0, width, 0, 0, width, height)
                    val semiPlanar = chosenColorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
                    encodeArgbToYuv420(argbBuf, yuvBuf, width, height, semiPlanar)

                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        inBuf?.clear()
                        inBuf?.put(yuvBuf)
                        codec.queueInputBuffer(inIdx, 0, yuvBuf.size, ptsIndex * frameUs, 0)
                        ptsIndex++
                    }
                    drainEncoder(false)
                }
            }
            drainEncoder(true)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }

        val mp4Bytes = outFile.readBytes()
        outFile.delete()
        ProcessedOutput(
            bytes = mp4Bytes,
            fileName = "slideshow_${images.size}slides.mp4",
            mimeType = "video/mp4",
            formatLabel = "MP4",
            width = width,
            height = height,
            previewBitmap = scaledSlides.firstOrNull(),
            extraCount = images.size
        )
    }

    suspend fun getVideoMeta(context: Context, uri: Uri): VideoMeta = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            VideoMeta(dur, w, h)
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractFrameAt(context: Context, uri: Uri, timeMs: Long, maxDim: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val raw = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeMs * 1000L)
                    ?: return@withContext null
                scaleDownIfNeeded(raw, maxDim)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun extractVideoFramesZip(
        context: Context,
        uri: Uri,
        intervalMs: Long,
        maxFrames: Int = 24
    ): Pair<ProcessedOutput, List<Bitmap>> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val entries = mutableListOf<Pair<String, ByteArray>>()
        val previews = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1000L
            val step = intervalMs.coerceAtLeast(250L)
            var t = 0L
            var count = 0
            while (t <= dur && count < maxFrames) {
                val frame = retriever.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val jpg = CompressionEngine.encode(frame, Bitmap.CompressFormat.JPEG, 92)
                    entries.add("frame_${count + 1}_${t / 1000}s.jpg" to jpg)
                    if (previews.size < 16) previews.add(scaleDownIfNeeded(frame, 360))
                    count++
                }
                t += step
            }
        } finally {
            runCatching { retriever.release() }
        }
        require(entries.isNotEmpty()) { "Could not extract frames from this video." }
        val zip = ImageIo.createZip(entries)
        ProcessedOutput(
            bytes = zip,
            fileName = "video_frames_${entries.size}.zip",
            mimeType = "application/zip",
            formatLabel = "ZIP",
            width = previews.firstOrNull()?.width,
            height = previews.firstOrNull()?.height,
            previewBitmap = previews.firstOrNull(),
            extraCount = entries.size
        ) to previews
    }

    suspend fun videoToGif(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long,
        fps: Int = 4,
        maxDimension: Int = 360
    ): ProcessedOutput = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 2000L
            val lo = startMs.coerceIn(0L, (dur - 200L).coerceAtLeast(0L))
            val hi = endMs.coerceIn(lo + 200L, dur)
            val stepMs = (1000L / fps.coerceIn(1, 10)).coerceAtLeast(100L)
            var t = lo
            while (t <= hi && frames.size < 28) {
                val f = retriever.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (f != null) {
                    frames.add(scaleDownIfNeeded(f, maxDimension))
                }
                t += stepMs
            }
        } finally {
            runCatching { retriever.release() }
        }
        require(frames.isNotEmpty()) { "No frames extracted from selected video range." }
        val delayMs = (1000 / fps.coerceIn(1, 10)).coerceIn(80, 1000)
        GifEngine.createAnimatedGif(frames, delayMs = delayMs, loopForever = true, maxDimension = maxDimension)
            .copy(fileName = "video_clip.gif")
    }

    /**
     * Decodes frames from an animated GIF file so we can compress or overlay text and re-encode.
     */
    @Suppress("DEPRECATION")
    suspend fun decodeGifFrames(context: Context, uri: Uri, maxFrames: Int = 24): Pair<List<Bitmap>, Int> =
        withContext(Dispatchers.IO) {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read GIF file.")
            val movie = Movie.decodeByteArray(raw, 0, raw.size)
            if (movie != null && movie.width() > 0 && movie.height() > 0) {
                val duration = movie.duration().coerceAtLeast(200)
                val step = (duration / maxFrames.coerceIn(2, 24)).coerceAtLeast(100)
                val frames = mutableListOf<Bitmap>()
                var t = 0
                while (t < duration && frames.size < maxFrames) {
                    val bmp = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(Color.WHITE)
                    movie.setTime(t)
                    movie.draw(c, 0f, 0f)
                    frames.add(bmp)
                    t += step
                }
                if (frames.isEmpty()) {
                    val bmp = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
                    Canvas(bmp).let { it.drawColor(Color.WHITE); movie.setTime(0); movie.draw(it, 0f, 0f) }
                    frames.add(bmp)
                }
                frames to step
            } else {
                val single = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                    ?: throw IllegalStateException("File is not a readable GIF image.")
                listOf(single) to 250
            }
        }

    suspend fun compressGif(
        context: Context,
        uri: Uri,
        skipEvery: Int = 1, // 1 = keep all, 2 = keep every 2nd frame
        maxDimension: Int = 280,
        delayMultiplier: Float = 1.0f
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val (frames, stepMs) = decodeGifFrames(context, uri, maxFrames = 26)
        val thinned = frames.filterIndexed { idx, _ -> idx % skipEvery.coerceAtLeast(1) == 0 }
        val newDelay = (stepMs * skipEvery.coerceAtLeast(1) * delayMultiplier).roundToInt().coerceIn(80, 1500)
        GifEngine.createAnimatedGif(thinned, delayMs = newDelay, loopForever = true, maxDimension = maxDimension)
            .copy(fileName = "compressed.gif")
    }

    suspend fun addTextToGif(
        context: Context,
        uri: Uri,
        topText: String,
        bottomText: String,
        textColor: Int = Color.WHITE,
        maxDimension: Int = 400
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val (frames, stepMs) = decodeGifFrames(context, uri, maxFrames = 22)
        val stamped = frames.map { src ->
            val scaled = scaleDownIfNeeded(src, maxDimension).copy(Bitmap.Config.ARGB_8888, true)
            val c = Canvas(scaled)
            val w = scaled.width
            val h = scaled.height
            val textSize = (w * 0.095f).coerceIn(16f, 64f)
            val fill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                this.textSize = textSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val stroke = TextPaint(fill).apply {
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = (textSize * 0.14f).coerceIn(2f, 8f)
                strokeJoin = Paint.Join.ROUND
            }
            if (topText.isNotBlank()) drawGifCaption(c, topText.trim(), w, h, stroke, fill, fromBottom = false)
            if (bottomText.isNotBlank()) drawGifCaption(c, bottomText.trim(), w, h, stroke, fill, fromBottom = true)
            scaled
        }
        GifEngine.createAnimatedGif(stamped, delayMs = stepMs.coerceIn(80, 1000), loopForever = true, maxDimension = maxDimension)
            .copy(fileName = "captioned.gif")
    }

    private fun drawGifCaption(
        canvas: Canvas,
        text: String,
        w: Int,
        h: Int,
        stroke: TextPaint,
        fill: TextPaint,
        fromBottom: Boolean
    ) {
        val maxW = (w * 0.9f).roundToInt().coerceAtLeast(32)
        val slStroke = StaticLayout.Builder.obtain(text, 0, text.length, stroke, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val slFill = StaticLayout.Builder.obtain(text, 0, text.length, fill, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val y = if (fromBottom) (h - slFill.height - h * 0.05f).coerceAtLeast(0f) else h * 0.05f
        canvas.save()
        canvas.translate(w * 0.05f, y)
        slStroke.draw(canvas)
        slFill.draw(canvas)
        canvas.restore()
    }

    private fun fitOnCanvas(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.BLACK)
        val fit = min(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = src.width * fit
        val dh = src.height * fit
        c.drawBitmap(
            src, null,
            RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        return out
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = maxDim.toFloat() / maxSide
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).roundToInt().coerceAtLeast(2),
            (src.height * ratio).roundToInt().coerceAtLeast(2),
            true
        )
    }

    private fun pickYuvColorFormat(codecInfo: MediaCodecInfo, mime: String): Int {
        val caps = codecInfo.getCapabilitiesForType(mime)
        for (fmt in caps.colorFormats) {
            if (fmt == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
                fmt == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
            ) return fmt
        }
        return MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
    }

    private fun encodeArgbToYuv420(argb: IntArray, yuv: ByteArray, w: Int, h: Int, semiPlanar: Boolean) {
        val frameSize = w * h
        var yIdx = 0
        var uvIdx = frameSize
        val vOffset = frameSize + frameSize / 4
        var uIdx = frameSize
        var vIdx = vOffset
        var i = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = argb[i++]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val yy = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                val uu = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val vv = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                yuv[yIdx++] = yy.coerceIn(0, 255).toByte()
                if (y % 2 == 0 && x % 2 == 0) {
                    if (semiPlanar) {
                        yuv[uvIdx++] = uu.coerceIn(0, 255).toByte()
                        yuv[uvIdx++] = vv.coerceIn(0, 255).toByte()
                    } else {
                        yuv[uIdx++] = uu.coerceIn(0, 255).toByte()
                        yuv[vIdx++] = vv.coerceIn(0, 255).toByte()
                    }
                }
            }
        }
    }
}
