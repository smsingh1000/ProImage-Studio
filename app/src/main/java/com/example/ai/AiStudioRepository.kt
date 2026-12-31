package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.min

private const val TAG = "AiStudioRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiEnhancementPlan(
    val qualityScore: Int,
    val summary: String,
    val backgroundAdvice: String,
    val brightness: Float,   // -100..100
    val contrast: Float,     // 0.2..2.2
    val saturation: Float,   // 0..2.5
    val sharpen: Float       // 0..2.0
)

class AiStudioRepository {

    private val primaryOcrModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackOcrModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val enhancementSchema = Schema.obj(
        properties = mapOf(
            "qualityScore" to Schema.integer(description = "Overall photo clarity and exposure score 0 to 100"),
            "summary" to Schema.string(description = "Concise 2-sentence photo enhancement and unblur diagnosis"),
            "backgroundAdvice" to Schema.string(description = "Actionable tip for passport/clean background suitability"),
            "brightness" to Schema.double(description = "Suggested brightness offset between -40 and 40"),
            "contrast" to Schema.double(description = "Suggested contrast multiplier between 0.8 and 1.6"),
            "saturation" to Schema.double(description = "Suggested saturation multiplier between 0.7 and 1.5"),
            "sharpen" to Schema.double(description = "Suggested sharpen kernel strength between 0.0 and 1.2")
        )
    )

    private fun enhancerConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = enhancementSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryEnhancerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = enhancerConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackEnhancerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = enhancerConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Streams accurate Hindi (Devanagari) & English OCR text extracted from the given image.
     */
    suspend fun streamOcr(
        bitmap: Bitmap,
        languageHint: String,
        onChunk: (String) -> Unit
    ): String {
        val scaled = downscaleForVision(bitmap, 1600)
        val prompt = content {
            image(scaled)
            text(
                "Extract ALL readable text from this image accurately, preserving line breaks, " +
                    "tables, numbers, and script ($languageHint). Do not add commentary or markdown fences. " +
                    "If no text is visible, reply with: No readable text detected."
            )
        }
        return runWithFallback(primaryOcrModel, fallbackOcrModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }

    /**
     * Analyzes photo sharpness, lighting, color balance, and background quality via structured JSON.
     */
    suspend fun analyzePhotoForEnhancement(bitmap: Bitmap, goal: String): AiEnhancementPlan {
        val scaled = downscaleForVision(bitmap, 1280)
        val prompt = content {
            image(scaled)
            text(
                "Analyze this photo for enhancement goal: \"$goal\". " +
                    "Evaluate sharpness, exposure, color balance, and background cleanliness (especially for documents/portraits). " +
                    "Return numeric tuning adjustments within the specified ranges so the app can enhance the image directly."
            )
        }
        val jsonText = runWithFallback(primaryEnhancerModel, fallbackEnhancerModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty enhancement analysis.")
        }
        val obj = JSONObject(jsonText)
        return AiEnhancementPlan(
            qualityScore = obj.optInt("qualityScore", 72).coerceIn(0, 100),
            summary = obj.optString("summary", "Image analyzed successfully."),
            backgroundAdvice = obj.optString("backgroundAdvice", "Ensure even lighting on the subject."),
            brightness = obj.optDouble("brightness", 0.0).toFloat().coerceIn(-40f, 40f),
            contrast = obj.optDouble("contrast", 1.05).toFloat().coerceIn(0.8f, 1.6f),
            saturation = obj.optDouble("saturation", 1.05).toFloat().coerceIn(0.7f, 1.5f),
            sharpen = obj.optDouble("sharpen", 0.25).toFloat().coerceIn(0f, 1.2f)
        )
    }

    /**
     * Edits an image using Gemini Nano Banana 2.1 (e.g., object/text/logo removal or super-resolution upscale).
     * Never silently substitutes procedural mock output on error.
     */
    suspend fun editImageWithGemini(
        sourceBitmap: Bitmap,
        instruction: String,
        maskOverlayBitmap: Bitmap? = null
    ): Bitmap {
        val scaledSource = downscaleForVision(sourceBitmap, 1280)
        val prompt = content {
            image(scaledSource)
            if (maskOverlayBitmap != null) {
                image(downscaleForVision(maskOverlayBitmap, 1280))
            }
            text(instruction)
        }
        val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            imageGenModel.generateContent(prompt)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("Gemini did not return an edited image. Check Firebase Blaze plan/quota.")
    }

    /**
     * Generates a synthetic realistic portrait image via Gemini Nano Banana 2.1.
     */
    suspend fun generatePortraitWithGemini(promptText: String): Bitmap {
        val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            imageGenModel.generateContent(promptText)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("Gemini did not return a generated portrait image.")
    }

    private fun downscaleForVision(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = min(maxDim.toFloat() / src.width, maxDim.toFloat() / src.height)
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
