package com.example.engine

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.EnhancementSuite
import com.example.data.model.UpscaleFactor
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiSceneAnalysisResult(
    val sceneType: String,
    val qualityScore: Int,
    val diagnosis: String,
    val recommendedSuite: EnhancementSuite,
    val modelUsed: String
)

data class EndpointCheckResult(
    val ok: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String
)

object AiEnhancementEngine {
    private const val TAG = "AiEnhancementEngine"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

    private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private val sceneAnalysisSchema = Schema.obj(
        properties = mapOf(
            "sceneType" to Schema.string(description = "Detected scene category such as Portrait, Night Street, Landscape, Action Sports, Anime, Macro, Indoor"),
            "qualityScore" to Schema.integer(description = "Estimated visual quality score from 1 to 100"),
            "diagnosis" to Schema.string(description = "Brief technical diagnosis of blur, noise, dynamic range, or color cast"),
            "detailReconstruction" to Schema.double(description = "Recommended detail reconstruction 0.0 to 1.0"),
            "noiseRemoval" to Schema.double(description = "Recommended noise removal 0.0 to 1.0"),
            "lowLightLift" to Schema.double(description = "Recommended low-light enhancement 0.0 to 1.0"),
            "faceRestoration" to Schema.double(description = "Recommended face restoration 0.0 to 1.0"),
            "masterSharpen" to Schema.double(description = "Recommended master sharpen 0.0 to 1.0"),
            "exposureOffset" to Schema.double(description = "Recommended exposure offset -0.6 to 0.6"),
            "contrastOffset" to Schema.double(description = "Recommended contrast offset -0.3 to 0.4"),
            "saturationOffset" to Schema.double(description = "Recommended saturation offset -0.3 to 0.4"),
            "temperatureOffset" to Schema.double(description = "Recommended color temperature -0.4 to 0.4"),
            "recommend2xUpscale" to Schema.boolean(description = "Whether 2x AI upscaling is recommended")
        )
    )

    private fun buildAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = sceneAnalysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildAnalysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildAnalysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val imageRestoreModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        preferredModelName: String,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        val useLiteOnly = preferredModelName == "gemini-3.5-flash-lite"
        if (useLiteOnly) {
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                block(fallbackAnalysisModel, "gemini-3.5-flash-lite")
            }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primaryAnalysisModel, "gemini-4-hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallbackAnalysisModel, "gemini-3.5-flash-lite")
        }
    }

    suspend fun analyzeAndOptimizeFrame(
        sampleBitmap: Bitmap,
        currentSuite: EnhancementSuite,
        preferredModelName: String = "gemini-4-hydrogen"
    ): Result<AiSceneAnalysisResult> {
        return try {
            // Downscale for fast < 20MB inline multimodal analysis
            val scaled = if (sampleBitmap.width > 768 || sampleBitmap.height > 768) {
                val ratio = minOf(768f / sampleBitmap.width, 768f / sampleBitmap.height)
                Bitmap.createScaledBitmap(
                    sampleBitmap,
                    (sampleBitmap.width * ratio).toInt().coerceAtLeast(64),
                    (sampleBitmap.height * ratio).toInt().coerceAtLeast(64),
                    true
                )
            } else {
                sampleBitmap
            }

            var usedModel = preferredModelName
            val jsonStr = runWithFallback(preferredModelName) { model, modelId ->
                usedModel = modelId
                val buffer = StringBuilder()
                val prompt = content {
                    image(scaled)
                    text(
                        "Inspect this image/video frame as a senior colorist and restoration engineer. " +
                            "Detect the scene type, score visual quality (1-100), diagnose blur/noise/lighting/color issues, " +
                            "and output balanced enhancement parameters."
                    )
                }
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (scaled !== sampleBitmap) scaled.recycle()
            if (jsonStr.isBlank()) {
                return Result.failure(IllegalStateException("Gemini AI returned an empty analysis response."))
            }

            val obj = JSONObject(jsonStr)
            val sceneType = obj.optString("sceneType", "General Scene")
            val qualityScore = obj.optInt("qualityScore", 75).coerceIn(1, 100)
            val diagnosis = obj.optString("diagnosis", "Balanced detail and exposure.")

            val updatedSuite = currentSuite.copy(
                ai = currentSuite.ai.copy(
                    upscaleFactor = if (obj.optBoolean("recommend2xUpscale", false)) UpscaleFactor.X2 else currentSuite.ai.upscaleFactor,
                    detailReconstruction = obj.optDouble("detailReconstruction", 0.35).toFloat().coerceIn(0f, 1f),
                    noiseRemoval = obj.optDouble("noiseRemoval", 0.25).toFloat().coerceIn(0f, 1f),
                    lowLightEnhancement = obj.optDouble("lowLightLift", 0.0).toFloat().coerceIn(0f, 1f),
                    faceRestoration = obj.optDouble("faceRestoration", 0.0).toFloat().coerceIn(0f, 1f),
                    colorRestoration = 0.25f,
                    autoQualityOptimize = true,
                    detectedSceneLabel = sceneType
                ),
                sharpen = currentSuite.sharpen.copy(
                    masterSharpen = obj.optDouble("masterSharpen", 0.35).toFloat().coerceIn(0f, 1f)
                ),
                color = currentSuite.color.copy(
                    exposure = obj.optDouble("exposureOffset", 0.0).toFloat().coerceIn(-0.8f, 0.8f),
                    contrast = obj.optDouble("contrastOffset", 0.1).toFloat().coerceIn(-0.5f, 0.5f),
                    saturation = obj.optDouble("saturationOffset", 0.08).toFloat().coerceIn(-0.5f, 0.5f),
                    temperature = obj.optDouble("temperatureOffset", 0.0).toFloat().coerceIn(-0.5f, 0.5f)
                )
            )

            Result.success(
                AiSceneAnalysisResult(
                    sceneType = sceneType,
                    qualityScore = qualityScore,
                    diagnosis = diagnosis,
                    recommendedSuite = updatedSuite,
                    modelUsed = usedModel
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI scene analysis timed out", e)
            Result.failure(Exception("AI scene analysis timed out. Check connection or try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI scene analysis failed", e)
            Result.failure(e)
        }
    }

    suspend fun cloudRestorePhoto(
        inputBitmap: Bitmap,
        instruction: String
    ): Result<Bitmap> {
        return try {
            val scaled = if (inputBitmap.width > 1280 || inputBitmap.height > 1280) {
                val ratio = minOf(1280f / inputBitmap.width, 1280f / inputBitmap.height)
                Bitmap.createScaledBitmap(
                    inputBitmap,
                    (inputBitmap.width * ratio).toInt().coerceAtLeast(64),
                    (inputBitmap.height * ratio).toInt().coerceAtLeast(64),
                    true
                )
            } else {
                inputBitmap
            }

            val restored = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                val response = imageRestoreModel.generateContent(
                    content {
                        image(scaled)
                        text(instruction)
                    }
                )
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
            }

            if (scaled !== inputBitmap) scaled.recycle()
            if (restored != null) {
                Result.success(restored)
            } else {
                Result.failure(IllegalStateException("Model returned no restored image."))
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("Cloud AI restoration timed out after 60s."))
        } catch (e: QuotaExceededException) {
            Result.failure(Exception("Quota exceeded or Blaze plan required for Gemini image restoration."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud AI photo restoration failed", e)
            Result.failure(e)
        }
    }

    suspend fun testCustomEndpoint(
        endpointUrl: String,
        apiKey: String
    ): EndpointCheckResult = withContext(Dispatchers.IO) {
        if (endpointUrl.isBlank()) {
            return@withContext EndpointCheckResult(false, 0, 0L, "Endpoint URL is empty.")
        }
        val parsed = endpointUrl.trim().toHttpUrlOrNull()
            ?: return@withContext EndpointCheckResult(false, 0, 0L, "Invalid URL format (use https://...).")
        val start = System.currentTimeMillis()
        try {
            val reqBuilder = Request.Builder()
                .url(parsed)
                .get()
            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
            }
            val response = httpClient.newCall(reqBuilder.build()).execute()
            val latency = System.currentTimeMillis() - start
            val code = response.code
            response.close()
            if (code in 200..399) {
                EndpointCheckResult(true, code, latency, "Connected (${code}) in ${latency}ms")
            } else {
                EndpointCheckResult(false, code, latency, "Endpoint responded HTTP $code")
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            EndpointCheckResult(false, 0, latency, e.localizedMessage ?: "Network connection failed")
        }
    }
}
