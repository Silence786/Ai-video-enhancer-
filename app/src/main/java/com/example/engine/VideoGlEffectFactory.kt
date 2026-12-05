package com.example.engine

import android.content.Context
import android.graphics.Color
import android.opengl.GLES20
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.Crop
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import com.example.data.model.AudioParams
import com.example.data.model.EnhancementSuite
import com.example.data.model.ExportResolution
import com.example.data.model.FilmLutPreset
import com.example.data.model.TextOverlayPosition
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@OptIn(UnstableApi::class)
object VideoGlEffectFactory {

    fun buildPreviewVideoEffects(suite: EnhancementSuite): List<Effect> {
        return buildVideoEffectsInternal(suite, targetResolution = null, targetFps = null)
    }

    fun buildExportVideoEffects(
        suite: EnhancementSuite,
        targetResolution: ExportResolution,
        targetFps: Int
    ): List<Effect> {
        return buildVideoEffectsInternal(suite, targetResolution, targetFps)
    }

    private fun buildVideoEffectsInternal(
        suite: EnhancementSuite,
        targetResolution: ExportResolution?,
        targetFps: Int?
    ): List<Effect> {
        val effects = mutableListOf<Effect>()
        val edit = suite.videoEdit

        // 1. Crop (normalized -1..1 in Media3)
        if (edit.cropLeft > 0.01f || edit.cropTop > 0.01f || edit.cropRight < 0.99f || edit.cropBottom < 0.99f) {
            val left = (edit.cropLeft * 2f - 1f).coerceIn(-0.95f, 0.9f)
            val right = (edit.cropRight * 2f - 1f).coerceIn(left + 0.1f, 1f)
            val top = (1f - edit.cropTop * 2f).coerceIn(-0.9f, 1f)
            val bottom = (1f - edit.cropBottom * 2f).coerceIn(-1f, top - 0.1f)
            effects.add(Crop(left, right, bottom, top))
        }

        // 2. Rotation
        if (edit.rotationDegrees % 360 != 0) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(edit.rotationDegrees.toFloat())
                    .build()
            )
        }

        // 3. Speed adjustment (slow motion / fast motion)
        if (abs(edit.speedMultiplier - 1.0f) > 0.05f) {
            effects.add(SpeedChangeEffect(edit.speedMultiplier.coerceIn(0.25f, 4.0f)))
        }

        // 4. Target Export Resolution scaling
        if (targetResolution != null) {
            effects.add(Presentation.createForHeight(targetResolution.height))
        }

        // 5. Custom OpenGL ES 2.0 Shader for Sharpen, RGB Sharpen, Color Grading, LUTs & FX
        effects.add(UltraGlShaderEffect(suite))

        // 6. Text / Subtitle Overlay
        val combinedOverlay = listOfNotNull(
            edit.textOverlay.takeIf { it.isNotBlank() },
            edit.subtitleText.takeIf { it.isNotBlank() }
        ).joinToString("\n")
        if (combinedOverlay.isNotBlank()) {
            val spannable = SpannableString(combinedOverlay).apply {
                setSpan(
                    ForegroundColorSpan(Color.WHITE),
                    0,
                    length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            val yPos = when (edit.textOverlayPosition) {
                TextOverlayPosition.TOP -> 0.72f
                TextOverlayPosition.CENTER -> 0f
                TextOverlayPosition.BOTTOM -> -0.72f
            }
            val overlaySettings = StaticOverlaySettings.Builder()
                .setOverlayFrameAnchor(0f, 0f)
                .setBackgroundFrameAnchor(0f, yPos)
                .build()
            val textOverlay = TextOverlay.createStaticTextOverlay(spannable, overlaySettings)
            effects.add(OverlayEffect(listOf(textOverlay)))
        }

        return effects
    }

    fun buildAudioProcessors(
        audio: AudioParams,
        totalDurationMs: Long,
        overrideVolume: Float? = null
    ): List<AudioProcessor> {
        val vol = overrideVolume ?: if (audio.muteOriginal) 0f else audio.originalVolume
        val needsAudioProc = abs(vol - 1.0f) > 0.02f ||
            audio.normalizeAudio ||
            audio.noiseReduction > 0.02f ||
            audio.fadeInMs > 0L ||
            audio.fadeOutMs > 0L
        return if (needsAudioProc) {
            listOf(
                UltraAudioProcessor(
                    gain = vol,
                    normalize = audio.normalizeAudio,
                    noiseGate = audio.noiseReduction,
                    fadeInMs = audio.fadeInMs,
                    fadeOutMs = audio.fadeOutMs,
                    totalDurationMs = totalDurationMs
                )
            )
        } else {
            emptyList()
        }
    }
}

@OptIn(UnstableApi::class)
private class UltraGlShaderEffect(
    private val suite: EnhancementSuite
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return UltraGlShaderProgram(useHdr, suite)
    }
}

@OptIn(UnstableApi::class)
private class UltraGlShaderProgram(
    useHdr: Boolean,
    private val suite: EnhancementSuite
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var inputWidth = 1
    private var inputHeight = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        if (glProgram == null) {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
                setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
            }
        }
        return Size(this.inputWidth, this.inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        val c = suite.color
        val s = suite.sharpen
        val ai = suite.ai
        val rgb = suite.rgbSharpen
        val fx = suite.effects

        val sharpenStrength = (
            s.masterSharpen * 0.9f +
                s.detailSharpen * 0.6f +
                s.edgeSharpen * 0.7f +
                s.clarity * 0.35f +
                ai.detailReconstruction * 0.65f +
                ai.motionBlurReduction * 0.5f +
                rgb.masterRgbIntensity * 0.4f
            ) * s.intensity

        val exposureBoost = c.exposure + ai.lowLightEnhancement * 0.45f
        val contrastMul = 1f + c.contrast + (if (ai.autoQualityOptimize) 0.1f else 0f) + fx.hdrLook * 0.2f
        val satMul = 1f + c.saturation + c.vibrance * 0.45f + ai.colorRestoration * 0.22f
        val lutMode = when (c.lutPreset) {
            FilmLutPreset.NONE -> 0f
            FilmLutPreset.TEAL_ORANGE -> 1f
            FilmLutPreset.KODAK_2383 -> 2f
            FilmLutPreset.FUJI_ETERNA -> 3f
            FilmLutPreset.NOIR_MONO -> 4f
            FilmLutPreset.NEON_CYBER, FilmLutPreset.CUSTOM_CUBE -> 5f
        }

        program.use()
        program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
        program.setFloatsUniform("uTexelSize", floatArrayOf(1f / inputWidth, 1f / inputHeight))
        program.setFloatUniform("uSharpen", sharpenStrength.coerceIn(0f, 3.0f))
        program.setFloatUniform("uBlur", (fx.gaussianBlur + fx.softFocus * 0.5f + ai.noiseRemoval * 0.35f).coerceIn(0f, 2f))
        program.setFloatUniform("uExposure", exposureBoost)
        program.setFloatUniform("uBrightness", c.brightness * 0.35f)
        program.setFloatUniform("uContrast", contrastMul.coerceIn(0.3f, 2.5f))
        program.setFloatUniform("uSaturation", satMul.coerceIn(0f, 2.5f))
        program.setFloatUniform("uTemperature", c.temperature)
        program.setFloatUniform("uTint", c.tint)
        program.setFloatUniform("uGamma", c.gamma.coerceIn(0.35f, 2.5f))
        program.setFloatUniform("uVignette", fx.vignette)
        program.setFloatUniform("uRgbSplit", max(fx.rgbSplit, fx.chromaticAberration * 0.8f))
        program.setFloatUniform("uGlow", max(fx.glow, max(fx.bloom, fx.cinematicGlow)))
        program.setFloatUniform("uVintage", fx.vintageLook)
        program.setFloatUniform("uGrain", fx.filmGrain)
        program.setFloatUniform("uLutMode", lutMode)
        program.setFloatUniform("uLutIntensity", c.lutIntensity)
        program.setFloatsUniform("uRgbGain", floatArrayOf(rgb.redGain, rgb.greenGain, rgb.blueGain))
        program.setFloatUniform("uTimeSec", (presentationTimeUs / 1_000_000f) % 100f)
        program.bindAttributesAndUniforms()

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        glProgram?.delete()
        glProgram = null
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uSharpen;
            uniform float uBlur;
            uniform float uExposure;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uGamma;
            uniform float uVignette;
            uniform float uRgbSplit;
            uniform float uGlow;
            uniform float uVintage;
            uniform float uGrain;
            uniform float uLutMode;
            uniform float uLutIntensity;
            uniform vec3 uRgbGain;
            uniform float uTimeSec;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 center = texture2D(uTexSampler, uv);
                vec3 col = center.rgb;

                // Chromatic / RGB Split
                if (uRgbSplit > 0.005) {
                    float shift = uRgbSplit * 0.012;
                    col.r = texture2D(uTexSampler, clamp(uv + vec2(shift, 0.0), 0.0, 1.0)).r;
                    col.b = texture2D(uTexSampler, clamp(uv - vec2(shift, 0.0), 0.0, 1.0)).b;
                }

                // 4-neighbor sample for Sharpening, Blur & Glow
                vec3 n1 = texture2D(uTexSampler, clamp(uv + vec2(uTexelSize.x * 1.5, 0.0), 0.0, 1.0)).rgb;
                vec3 n2 = texture2D(uTexSampler, clamp(uv - vec2(uTexelSize.x * 1.5, 0.0), 0.0, 1.0)).rgb;
                vec3 n3 = texture2D(uTexSampler, clamp(uv + vec2(0.0, uTexelSize.y * 1.5), 0.0, 1.0)).rgb;
                vec3 n4 = texture2D(uTexSampler, clamp(uv - vec2(0.0, uTexelSize.y * 1.5), 0.0, 1.0)).rgb;
                vec3 neighborAvg = (n1 + n2 + n3 + n4) * 0.25;

                if (uBlur > 0.01) {
                    col = mix(col, neighborAvg, clamp(uBlur * 0.55, 0.0, 0.85));
                }
                if (uSharpen > 0.01) {
                    vec3 detail = clamp(col - neighborAvg, -0.35, 0.35);
                    col = clamp(col + detail * uSharpen, 0.0, 1.0);
                }
                if (uGlow > 0.01) {
                    float lumN = dot(neighborAvg, vec3(0.299, 0.587, 0.114));
                    col += max(neighborAvg - 0.55, 0.0) * uGlow * 1.15 * lumN;
                }

                // Exposure, Brightness, Temperature, Tint, RGB Gain
                col *= pow(2.0, uExposure);
                col += vec3(uBrightness);
                col.r += uTemperature * 0.12 + uTint * 0.04;
                col.g -= uTint * 0.08;
                col.b -= uTemperature * 0.12 - uTint * 0.04;
                col *= uRgbGain;

                // Contrast & Gamma
                col = clamp((col - 0.5) * uContrast + 0.5, 0.0, 1.0);
                col = pow(col, vec3(1.0 / max(uGamma, 0.35)));

                // Saturation
                float lum = dot(col, vec3(0.299, 0.587, 0.114));
                col = clamp(mix(vec3(lum), col, uSaturation), 0.0, 1.0);

                // Film LUT Presets
                if (uLutMode > 0.5 && uLutIntensity > 0.01) {
                    vec3 lutCol = col;
                    if (uLutMode < 1.5) {
                        lutCol = vec3(col.r * 1.08 + lum * 0.04, col.g * 1.01, col.b * 0.92 + (1.0 - lum) * 0.08);
                    } else if (uLutMode < 2.5) {
                        lutCol = vec3(col.r * 1.06 + 0.02, col.g * 1.02, col.b * 0.90);
                    } else if (uLutMode < 3.5) {
                        lutCol = vec3(col.r * 0.96 + 0.03, col.g * 1.04 + 0.02, col.b * 1.03);
                    } else if (uLutMode < 4.5) {
                        float mono = clamp((lum - 0.5) * 1.25 + 0.5, 0.0, 1.0);
                        lutCol = vec3(mono);
                    } else {
                        lutCol = vec3(col.r * 1.08, col.g * 0.95, col.b * 1.15 + 0.04);
                    }
                    col = mix(col, clamp(lutCol, 0.0, 1.0), uLutIntensity);
                }

                // Vintage Look
                if (uVintage > 0.01) {
                    vec3 sepia = vec3(
                        dot(col, vec3(0.393, 0.769, 0.189)),
                        dot(col, vec3(0.349, 0.686, 0.168)),
                        dot(col, vec3(0.272, 0.534, 0.131))
                    );
                    col = mix(col, sepia + 0.03, uVintage * 0.7);
                }

                // Film Grain
                if (uGrain > 0.01) {
                    float noise = fract(sin(dot(uv + uTimeSec * 0.01, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
                    col += noise * uGrain * 0.18;
                }

                // Vignette
                if (uVignette > 0.01) {
                    float d = distance(uv, vec2(0.5, 0.5));
                    col *= clamp(1.0 - d * d * uVignette * 1.6, 0.15, 1.0);
                }

                gl_FragColor = vec4(clamp(col, 0.0, 1.0), center.a);
            }
        """
    }
}

@OptIn(UnstableApi::class)
class UltraAudioProcessor(
    private val gain: Float,
    private val normalize: Boolean,
    private val noiseGate: Float,
    private val fadeInMs: Long,
    private val fadeOutMs: Long,
    private val totalDurationMs: Long
) : BaseAudioProcessor() {

    private var processedSamples = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun onFlush() {
        processedSamples = 0L
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outBuffer: ByteBuffer = replaceOutputBuffer(remaining)
        outBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val inBuf = inputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val gateThreshold = (noiseGate * 2200f).toInt()

        while (inBuf.remaining() >= 2) {
            var sample = inBuf.getShort().toFloat()

            // Noise gate reduction
            if (noiseGate > 0.02f && abs(sample) < gateThreshold) {
                sample *= (1f - noiseGate * 0.85f)
            }

            // Soft limiter / normalization boost
            if (normalize) {
                sample *= 1.35f
            }

            // Fade In / Fade Out envelope
            val timeMs = (processedSamples / channels) * 1000L / sampleRate
            var fadeScale = 1f
            if (fadeInMs > 0L && timeMs < fadeInMs) {
                fadeScale *= (timeMs.toFloat() / fadeInMs).coerceIn(0f, 1f)
            }
            if (fadeOutMs > 0L && totalDurationMs > fadeOutMs && timeMs > (totalDurationMs - fadeOutMs)) {
                val remMs = (totalDurationMs - timeMs).coerceAtLeast(0L)
                fadeScale *= (remMs.toFloat() / fadeOutMs).coerceIn(0f, 1f)
            }

            val scaled = (sample * gain * fadeScale).coerceIn(-32767f, 32767f).toInt().toShort()
            outBuffer.putShort(scaled)
            processedSamples++
        }

        inputBuffer.position(inputBuffer.limit())
        outBuffer.flip()
    }
}
