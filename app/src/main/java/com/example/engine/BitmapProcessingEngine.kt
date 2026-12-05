package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.data.model.AiEnhanceParams
import com.example.data.model.ColorGradingParams
import com.example.data.model.EnhancementSuite
import com.example.data.model.FilmLutPreset
import com.example.data.model.PhotoExportFormat
import com.example.data.model.RgbColorSharpenParams
import com.example.data.model.SelectiveHueBand
import com.example.data.model.SharpenParams
import com.example.data.model.UpscaleFactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object BitmapProcessingEngine {

    private var cachedLutPath: String? = null
    private var cachedLut: CubeLut3D? = null

    suspend fun processBitmap(
        source: Bitmap,
        suite: EnhancementSuite,
        applyUpscale: Boolean = false
    ): Bitmap = withContext(Dispatchers.Default) {
        // 1. Crop & Rotate first
        var working = applyCropAndRotate(source, suite)

        // 2. AI Upscaling (real bicubic/Lanczos upsample before sharpening when exporting or upscaling)
        if (applyUpscale && suite.ai.upscaleFactor != UpscaleFactor.NONE) {
            val factor = suite.ai.upscaleFactor.multiplier
            val targetW = (working.width * factor).coerceAtMost(4096)
            val targetH = (working.height * factor).coerceAtMost(4096)
            if (targetW > working.width || targetH > working.height) {
                val upscaled = Bitmap.createScaledBitmap(working, targetW, targetH, true)
                if (upscaled !== working && working !== source) working.recycle()
                working = upscaled
            }
        }

        val w = working.width
        val h = working.height
        var pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)

        // 3. AI Denoising / Artifact Removal (edge-preserving bilateral approximation)
        val denoiseStrength = max(suite.ai.noiseRemoval, suite.ai.artifactRemoval * 0.8f)
        if (denoiseStrength > 0.02f) {
            pixels = applyEdgePreservingDenoise(pixels, w, h, denoiseStrength, suite.ai.skinDetailPreservation)
        }

        // 4. Color Grading, Curves, Color Wheels, HSL, Film Presets, Custom .cube LUT, AI Low-Light & Color Restore
        val customLut = loadCustomLutIfNeeded(suite.color)
        applyColorGradingAndAiTone(pixels, suite.color, suite.ai, customLut)

        // 5. Professional Sharpen Engine + AI Detail/Texture/Deblur/Face Reconstruction
        pixels = applyProfessionalSharpening(pixels, w, h, suite.sharpen, suite.ai)

        // 6. RGB Color Sharpening (per-channel + 8 spectral hue bands + masking + preview)
        if (hasActiveRgbSharpen(suite.rgbSharpen)) {
            pixels = applyRgbColorSharpening(pixels, w, h, suite.rgbSharpen)
        }

        // 7. Video & Photo Effects Library
        pixels = BitmapEffectsProcessor.applyAllEffects(pixels, w, h, suite.effects)

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, w, 0, 0, w, h)
        if (working !== source) working.recycle()

        // 8. Canvas Optical Overlays (Light Leak, Lens Flare) & Text/Subtitles
        BitmapEffectsProcessor.applyOpticalOverlays(result, suite.effects)
        BitmapEffectsProcessor.drawTextOverlay(
            result,
            suite.videoEdit.textOverlay,
            suite.videoEdit.subtitleText,
            suite.videoEdit.textOverlayPosition
        )
        result
    }

    suspend fun exportPhotoToFile(
        context: Context,
        sourcePath: String,
        suite: EnhancementSuite,
        fileNamePrefix: String,
        saveToGallery: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val baseBitmap = MediaInspector.loadNormalizedBitmap(sourcePath, maxDimension = 3840)
                ?: return@withContext Result.failure(IllegalStateException("Unable to decode source photo."))

            val processed = processBitmap(baseBitmap, suite, applyUpscale = true)
            if (processed !== baseBitmap) baseBitmap.recycle()

            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val ext = suite.export.photoFormat.extension
            val cleanPrefix = fileNamePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
            val outFile = File(exportsDir, "${cleanPrefix}_${System.currentTimeMillis()}.$ext")

            val compressFormat = when (suite.export.photoFormat) {
                PhotoExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
                PhotoExportFormat.PNG -> Bitmap.CompressFormat.PNG
                PhotoExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }

            FileOutputStream(outFile).use { fos ->
                processed.compress(compressFormat, suite.export.photoQuality.coerceIn(50, 100), fos)
            }
            processed.recycle()

            if (suite.export.preserveExif && suite.export.photoFormat == PhotoExportFormat.JPEG) {
                copyExifMetadata(sourcePath, outFile.absolutePath)
            }

            if (saveToGallery) {
                saveImageToMediaStore(context, outFile, suite.export.photoFormat.mimeType)
            }

            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveImageToMediaStore(context: Context, file: File, mimeType: String): Uri? {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/UltraAIEnhancer")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            null
        }
    }

    private fun copyExifMetadata(srcPath: String, dstPath: String) {
        runCatching {
            val src = ExifInterface(srcPath)
            val dst = ExifInterface(dstPath)
            val tags = listOf(
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_ISO_SPEED_RATINGS
            )
            tags.forEach { tag ->
                src.getAttribute(tag)?.let { dst.setAttribute(tag, it) }
            }
            dst.saveAttributes()
        }
    }

    private fun applyCropAndRotate(source: Bitmap, suite: EnhancementSuite): Bitmap {
        val edit = suite.videoEdit
        val left = (edit.cropLeft.coerceIn(0f, 0.9f) * source.width).roundToInt()
        val top = (edit.cropTop.coerceIn(0f, 0.9f) * source.height).roundToInt()
        val right = (edit.cropRight.coerceIn(0.1f, 1f) * source.width).roundToInt().coerceAtLeast(left + 16)
        val bottom = (edit.cropBottom.coerceIn(0.1f, 1f) * source.height).roundToInt().coerceAtLeast(top + 16)
        val cropW = (right - left).coerceIn(16, source.width - left)
        val cropH = (bottom - top).coerceIn(16, source.height - top)

        val needsCrop = left > 0 || top > 0 || cropW < source.width || cropH < source.height
        val needsRotate = edit.rotationDegrees % 360 != 0
        if (!needsCrop && !needsRotate) return source

        val matrix = Matrix().apply {
            if (needsRotate) postRotate(edit.rotationDegrees.toFloat())
        }
        return Bitmap.createBitmap(source, left, top, cropW, cropH, matrix, true)
    }

    private fun loadCustomLutIfNeeded(color: ColorGradingParams): CubeLut3D? {
        if (color.lutPreset != FilmLutPreset.CUSTOM_CUBE || color.customLutPath.isNullOrBlank()) {
            return null
        }
        if (cachedLutPath == color.customLutPath && cachedLut != null) {
            return cachedLut
        }
        return runCatching {
            val parsed = CubeLutParser.parseFile(File(color.customLutPath))
            cachedLutPath = color.customLutPath
            cachedLut = parsed
            parsed
        }.getOrNull()
    }

    private fun applyEdgePreservingDenoise(
        src: IntArray,
        width: Int,
        height: Int,
        strength: Float,
        skinPreservation: Float
    ): IntArray {
        val smoothed = BitmapEffectsProcessor.fastBoxBlur(src, width, height, radius = if (strength > 0.55f) 2 else 1)
        val out = IntArray(src.size)
        val edgeThresh = 0.08f + (1f - strength) * 0.14f + skinPreservation * 0.05f
        for (i in src.indices) {
            val s = src[i]
            val b = smoothed[i]
            val sr = ((s shr 16) and 0xFF) / 255f
            val sg = ((s shr 8) and 0xFF) / 255f
            val sb = (s and 0xFF) / 255f
            val br = ((b shr 16) and 0xFF) / 255f
            val bg = ((b shr 8) and 0xFF) / 255f
            val bb = (b and 0xFF) / 255f
            val diff = (abs(sr - br) + abs(sg - bg) + abs(sb - bb)) / 3f
            val blend = if (diff < edgeThresh) strength * 0.72f else strength * 0.15f
            val r = ((sr + (br - sr) * blend) * 255f).roundToInt().coerceIn(0, 255)
            val g = ((sg + (bg - sg) * blend) * 255f).roundToInt().coerceIn(0, 255)
            val bl = ((sb + (bb - sb) * blend) * 255f).roundToInt().coerceIn(0, 255)
            val a = (s ushr 24) and 0xFF
            out[i] = (a shl 24) or (r shl 16) or (g shl 8) or bl
        }
        return out
    }

    private fun applyColorGradingAndAiTone(
        pixels: IntArray,
        c: ColorGradingParams,
        ai: AiEnhanceParams,
        customLut: CubeLut3D?
    ) {
        val expMul = 2f.pow(c.exposure + ai.lowLightEnhancement * 0.45f)
        val contrastMul = 1f + c.contrast + (if (ai.autoQualityOptimize) 0.12f else 0f)
        val satMul = 1f + c.saturation + ai.colorRestoration * 0.25f
        val gammaInv = 1f / c.gamma.coerceIn(0.35f, 2.5f)
        val hsv = FloatArray(3)

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            var r = ((px shr 16) and 0xFF) / 255f
            var g = ((px shr 8) and 0xFF) / 255f
            var b = (px and 0xFF) / 255f

            // AI Low-Light & Exposure + Brightness
            if (ai.lowLightEnhancement > 0.01f) {
                val lift = ai.lowLightEnhancement * 0.18f
                r = (r + lift * (1f - r) * (1f - r))
                g = (g + lift * (1f - g) * (1f - g))
                b = (b + lift * (1f - b) * (1f - b))
            }
            r = r * expMul + c.brightness * 0.4f
            g = g * expMul + c.brightness * 0.4f
            b = b * expMul + c.brightness * 0.4f

            // Temperature & Tint
            r += c.temperature * 0.14f + c.tint * 0.05f
            g -= c.tint * 0.10f
            b -= c.temperature * 0.14f - c.tint * 0.05f

            // Whites, Blacks, Highlights, Shadows
            val lum = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
            val shadowWeight = (1f - lum) * (1f - lum)
            val highWeight = lum * lum
            val toneOffset = c.shadows * 0.28f * shadowWeight +
                c.highlights * 0.28f * highWeight +
                c.blacks * 0.18f * (1f - lum) +
                c.whites * 0.18f * lum
            r += toneOffset
            g += toneOffset
            b += toneOffset

            // Color Wheels: Lift (shadows), Gamma (mids), Gain (highlights)
            val midWeight = 4f * lum * (1f - lum)
            r = r * (1f + c.gainR * 0.5f) + c.liftR * 0.25f * shadowWeight + c.gammaWheelR * 0.25f * midWeight
            g = g * (1f + c.gainG * 0.5f) + c.liftG * 0.25f * shadowWeight + c.gammaWheelG * 0.25f * midWeight
            b = b * (1f + c.gainB * 0.5f) + c.liftB * 0.25f * shadowWeight + c.gammaWheelB * 0.25f * midWeight

            // RGB Curves (Shadow / Midtone / Highlight)
            val curveOffset = c.curveShadow * 0.22f * shadowWeight +
                c.curveMidtone * 0.22f * midWeight +
                c.curveHighlight * 0.22f * highWeight
            r += curveOffset
            g += curveOffset
            b += curveOffset

            // Contrast & Gamma
            r = ((r - 0.5f) * contrastMul + 0.5f).coerceIn(0f, 1f).pow(gammaInv)
            g = ((g - 0.5f) * contrastMul + 0.5f).coerceIn(0f, 1f).pow(gammaInv)
            b = ((b - 0.5f) * contrastMul + 0.5f).coerceIn(0f, 1f).pow(gammaInv)

            // Saturation, Vibrance, Hue, and Selective HSL
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            val avg = (r + g + b) / 3f
            val vibBoost = 1f + c.vibrance * (1f - chroma)
            val totalSat = (satMul * vibBoost).coerceIn(0f, 2.5f)
            r = (avg + (r - avg) * totalSat).coerceIn(0f, 1f)
            g = (avg + (g - avg) * totalSat).coerceIn(0f, 1f)
            b = (avg + (b - avg) * totalSat).coerceIn(0f, 1f)

            if (abs(c.hue) > 0.5f || abs(c.hslHueShift) > 0.5f || abs(c.hslSaturation) > 0.01f || abs(c.hslLightness) > 0.01f) {
                android.graphics.Color.RGBToHSV(
                    (r * 255f).roundToInt().coerceIn(0, 255),
                    (g * 255f).roundToInt().coerceIn(0, 255),
                    (b * 255f).roundToInt().coerceIn(0, 255),
                    hsv
                )
                var hDeg = (hsv[0] + c.hue + 360f) % 360f
                val bandDiff = min(abs(hDeg - c.hslBand.centerHue), 360f - abs(hDeg - c.hslBand.centerHue))
                val bandWeight = (1f - bandDiff / 45f).coerceIn(0f, 1f)
                hDeg = (hDeg + c.hslHueShift * bandWeight + 360f) % 360f
                hsv[0] = hDeg
                hsv[1] = (hsv[1] * (1f + c.hslSaturation * bandWeight)).coerceIn(0f, 1f)
                hsv[2] = (hsv[2] + c.hslLightness * 0.35f * bandWeight).coerceIn(0f, 1f)
                val outCol = android.graphics.Color.HSVToColor(hsv)
                r = android.graphics.Color.red(outCol) / 255f
                g = android.graphics.Color.green(outCol) / 255f
                b = android.graphics.Color.blue(outCol) / 255f
            }

            // Film LUT Preset or Custom .cube 3D LUT
            if (c.lutPreset != FilmLutPreset.NONE && c.lutIntensity > 0.01f) {
                val (lr, lg, lb) = when (c.lutPreset) {
                    FilmLutPreset.TEAL_ORANGE -> {
                        val tr = (r * 1.08f + (1f - lum) * -0.04f + lum * 0.06f).coerceIn(0f, 1f)
                        val tg = (g * 1.01f).coerceIn(0f, 1f)
                        val tb = (b * 0.94f + (1f - lum) * 0.09f).coerceIn(0f, 1f)
                        Triple(tr, tg, tb)
                    }
                    FilmLutPreset.KODAK_2383 -> {
                        val kr = (r * 1.06f + 0.02f).coerceIn(0f, 1f)
                        val kg = (g * 1.02f).coerceIn(0f, 1f)
                        val kb = (b * 0.91f + 0.03f * (1f - lum)).coerceIn(0f, 1f)
                        Triple(kr, kg, kb)
                    }
                    FilmLutPreset.FUJI_ETERNA -> {
                        val fr = (r * 0.96f + 0.03f).coerceIn(0f, 1f)
                        val fg = (g * 1.04f + 0.02f).coerceIn(0f, 1f)
                        val fb = (b * 1.03f + 0.02f).coerceIn(0f, 1f)
                        Triple(fr, fg, fb)
                    }
                    FilmLutPreset.NOIR_MONO -> {
                        val mono = (0.299f * r + 0.587f * g + 0.114f * b)
                        val crisp = ((mono - 0.5f) * 1.28f + 0.5f).coerceIn(0f, 1f)
                        Triple(crisp, crisp, crisp)
                    }
                    FilmLutPreset.NEON_CYBER -> {
                        val nr = (r * 1.08f + (1f - g) * 0.05f).coerceIn(0f, 1f)
                        val ng = (g * 0.95f + b * 0.05f).coerceIn(0f, 1f)
                        val nb = (b * 1.15f + 0.05f).coerceIn(0f, 1f)
                        Triple(nr, ng, nb)
                    }
                    FilmLutPreset.CUSTOM_CUBE -> {
                        customLut?.sample(r, g, b) ?: Triple(r, g, b)
                    }
                    FilmLutPreset.NONE -> Triple(r, g, b)
                }
                val li = c.lutIntensity
                r = (r + (lr - r) * li).coerceIn(0f, 1f)
                g = (g + (lg - g) * li).coerceIn(0f, 1f)
                b = (b + (lb - b) * li).coerceIn(0f, 1f)
            }

            pixels[i] = (a shl 24) or
                ((r * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                ((g * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                (b * 255f).roundToInt().coerceIn(0, 255)
        }
    }

    private fun applyProfessionalSharpening(
        src: IntArray,
        width: Int,
        height: Int,
        s: SharpenParams,
        ai: AiEnhanceParams
    ): IntArray {
        val totalSharp = (
            s.masterSharpen * 1.1f +
                s.detailSharpen * 0.8f +
                s.textureSharpen * 0.7f +
                s.structureSharpen * 0.6f +
                s.edgeSharpen * 0.9f +
                s.fineDetail * 0.75f +
                ai.detailReconstruction * 0.85f +
                ai.textureReconstruction * 0.7f +
                ai.motionBlurReduction * 0.75f +
                ai.faceRestoration * 0.35f
            ) * s.intensity

        val clarityAmount = s.clarity + s.microContrast * 0.85f
        if (totalSharp <= 0.01f && clarityAmount <= 0.01f) return src

        val fineRadius = s.radius.roundToInt().coerceIn(1, 5)
        val fineBlur = BitmapEffectsProcessor.fastBoxBlur(src, width, height, fineRadius)
        val coarseBlur = if (clarityAmount > 0.01f || s.structureSharpen > 0.01f) {
            BitmapEffectsProcessor.fastBoxBlur(src, width, height, radius = (fineRadius * 3).coerceIn(3, 12))
        } else fineBlur

        val out = IntArray(src.size)
        val threshold255 = s.threshold * 255f
        val haloCap = (1f - s.haloReduction * 0.75f) * 95f + 15f
        val noiseGuard = s.noiseProtection * 28f

        for (i in src.indices) {
            val px = src[i]
            val fb = fineBlur[i]
            val cb = coarseBlur[i]
            val a = (px ushr 24) and 0xFF
            val sr = (px shr 16) and 0xFF
            val sg = (px shr 8) and 0xFF
            val sb = px and 0xFF

            val dr = (sr - ((fb shr 16) and 0xFF)).toFloat()
            val dg = (sg - ((fb shr 8) and 0xFF)).toFloat()
            val db = (sb - (fb and 0xFF)).toFloat()

            val detailMag = (abs(dr) + abs(dg) + abs(db)) / 3f
            val sharpGain = if (detailMag < threshold255 || detailMag < noiseGuard) {
                0f
            } else {
                totalSharp * 0.85f
            }

            val cr = (sr - ((cb shr 16) and 0xFF)) * clarityAmount * 0.45f
            val cg = (sg - ((cb shr 8) and 0xFF)) * clarityAmount * 0.45f
            val cbDiff = (sb - (cb and 0xFF)) * clarityAmount * 0.45f

            val addR = (dr * sharpGain).coerceIn(-haloCap, haloCap) + cr
            val addG = (dg * sharpGain).coerceIn(-haloCap, haloCap) + cg
            val addB = (db * sharpGain).coerceIn(-haloCap, haloCap) + cbDiff

            out[i] = (a shl 24) or
                ((sr + addR).roundToInt().coerceIn(0, 255) shl 16) or
                ((sg + addG).roundToInt().coerceIn(0, 255) shl 8) or
                (sb + addB).roundToInt().coerceIn(0, 255)
        }
        return out
    }

    private fun hasActiveRgbSharpen(r: RgbColorSharpenParams): Boolean {
        return r.masterRgbIntensity > 0.01f ||
            r.redSharpen > 0.01f || r.greenSharpen > 0.01f || r.blueSharpen > 0.01f ||
            r.yellowSharpen > 0.01f || r.orangeSharpen > 0.01f || r.pinkSharpen > 0.01f ||
            r.purpleSharpen > 0.01f || r.cyanSharpen > 0.01f ||
            r.colorDetail > 0.01f || r.colorEdgeEnhancement > 0.01f ||
            abs(r.redGain - 1f) > 0.01f || abs(r.greenGain - 1f) > 0.01f || abs(r.blueGain - 1f) > 0.01f ||
            r.previewColorBand != null
    }

    private fun applyRgbColorSharpening(
        src: IntArray,
        width: Int,
        height: Int,
        rgb: RgbColorSharpenParams
    ): IntArray {
        val blurred = BitmapEffectsProcessor.fastBoxBlur(src, width, height, radius = 2)
        val out = IntArray(src.size)
        val hsv = FloatArray(3)
        val master = (rgb.masterRgbIntensity + rgb.colorDetail * 0.5f + rgb.colorEdgeEnhancement * 0.6f).coerceIn(0f, 2f)
        val bandTolerance = 45f - rgb.colorSensitivity * 22f

        for (i in src.indices) {
            val px = src[i]
            val bl = blurred[i]
            val a = (px ushr 24) and 0xFF
            var r = ((px shr 16) and 0xFF) * rgb.redGain
            var g = ((px shr 8) and 0xFF) * rgb.greenGain
            var b = (px and 0xFF) * rgb.blueGain

            android.graphics.Color.RGBToHSV(
                r.roundToInt().coerceIn(0, 255),
                g.roundToInt().coerceIn(0, 255),
                b.roundToInt().coerceIn(0, 255),
                hsv
            )
            val hue = hsv[0]
            val sat = hsv[1]

            // Individual Color Preview Masking mode
            if (rgb.previewColorBand != null) {
                val targetHue = rgb.previewColorBand.centerHue
                val diff = min(abs(hue - targetHue), 360f - abs(hue - targetHue))
                val match = (1f - diff / bandTolerance).coerceIn(0f, 1f) * sat
                if (match < 0.15f) {
                    val gray = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
                    out[i] = (a shl 24) or (gray shl 16) or (gray shl 8) or gray
                    continue
                }
            }

            fun bandWeight(centerHue: Float): Float {
                val d = min(abs(hue - centerHue), 360f - abs(hue - centerHue))
                return (1f - d / bandTolerance).coerceIn(0f, 1f)
            }

            val hueBoost = (
                rgb.yellowSharpen * bandWeight(SelectiveHueBand.YELLOW.centerHue) +
                    rgb.orangeSharpen * bandWeight(SelectiveHueBand.ORANGE.centerHue) +
                    rgb.pinkSharpen * bandWeight(SelectiveHueBand.MAGENTA.centerHue) +
                    rgb.purpleSharpen * bandWeight(SelectiveHueBand.PURPLE.centerHue) +
                    rgb.cyanSharpen * bandWeight(SelectiveHueBand.CYAN.centerHue)
                ) * (0.4f + sat * 0.6f)

            val maskWeight = (1f - rgb.colorMasking * (1f - sat)).coerceIn(0.1f, 1f)
            val protectCap = (1f - rgb.colorProtection * 0.55f).coerceIn(0.25f, 1f)

            val dr = (r - ((bl shr 16) and 0xFF)) * (master * 0.5f + rgb.redSharpen * 1.2f + hueBoost) * maskWeight * protectCap
            val dg = (g - ((bl shr 8) and 0xFF)) * (master * 0.5f + rgb.greenSharpen * 1.2f + hueBoost) * maskWeight * protectCap
            val db = (b - (bl and 0xFF)) * (master * 0.5f + rgb.blueSharpen * 1.2f + hueBoost) * maskWeight * protectCap

            r = (r + dr).coerceIn(0f, 255f)
            g = (g + dg).coerceIn(0f, 255f)
            b = (b + db).coerceIn(0f, 255f)

            out[i] = (a shl 24) or
                (r.roundToInt().coerceIn(0, 255) shl 16) or
                (g.roundToInt().coerceIn(0, 255) shl 8) or
                b.roundToInt().coerceIn(0, 255)
        }
        return out
    }
}
