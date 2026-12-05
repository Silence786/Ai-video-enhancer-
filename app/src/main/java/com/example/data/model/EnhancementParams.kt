package com.example.data.model

import com.squareup.moshi.JsonClass

enum class UpscaleFactor(val multiplier: Int, val label: String) {
    NONE(1, "1× Native"),
    X2(2, "2× Ultra"),
    X4(4, "4× Studio")
}

enum class FrameInterpolationTarget(val fps: Int, val label: String) {
    OFF(0, "Original FPS"),
    FPS_60(60, "60 FPS Smooth"),
    FPS_120(120, "120 FPS Ultra")
}

enum class SelectiveHueBand(val label: String, val centerHue: Float) {
    RED("Red", 0f),
    ORANGE("Orange", 30f),
    YELLOW("Yellow", 60f),
    GREEN("Green", 120f),
    CYAN("Cyan", 180f),
    BLUE("Blue", 240f),
    PURPLE("Purple", 275f),
    MAGENTA("Magenta", 315f)
}

enum class FilmLutPreset(val label: String) {
    NONE("None"),
    TEAL_ORANGE("Teal & Orange"),
    KODAK_2383("Kodak 2383"),
    FUJI_ETERNA("Fuji Eterna"),
    NOIR_MONO("Noir Mono"),
    NEON_CYBER("Neon Cyber"),
    CUSTOM_CUBE("Custom .cube LUT")
}

enum class TransitionEffectType(val label: String) {
    NONE("Cut"),
    CROSSFADE("Crossfade"),
    FADE_BLACK("Fade Black"),
    SLIDE("Slide"),
    ZOOM("Zoom")
}

enum class TextOverlayPosition(val label: String) {
    TOP("Top"),
    CENTER("Center"),
    BOTTOM("Bottom")
}

enum class ExportResolution(val label: String, val width: Int, val height: Int) {
    RES_480P("480p SD", 854, 480),
    RES_720P("720p HD", 1280, 720),
    RES_1080P("1080p FHD", 1920, 1080),
    RES_1440P("1440p QHD", 2560, 1440),
    RES_2K("2K DCI", 2048, 1080),
    RES_4K("4K UHD", 3840, 2160),
    RES_8K("8K UHD", 7680, 4320)
}

enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264 / AVC", "video/avc"),
    HEVC("H.265 / HEVC", "video/hevc")
}

enum class ExportContainer(val label: String, val extension: String) {
    MP4("MP4", "mp4"),
    MOV("MOV", "mov")
}

enum class ExportQualityPreset(val label: String, val bitrateScale: Float) {
    STANDARD("Standard", 0.7f),
    HIGH("High", 1.0f),
    ULTRA("Ultra", 1.45f),
    MASTER("Master", 2.0f)
}

enum class PhotoExportFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG Lossless", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp")
}

@JsonClass(generateAdapter = true)
data class AiEnhanceParams(
    val upscaleFactor: UpscaleFactor = UpscaleFactor.NONE,
    val detailReconstruction: Float = 0f,
    val textureReconstruction: Float = 0f,
    val noiseRemoval: Float = 0f,
    val motionBlurReduction: Float = 0f,
    val faceRestoration: Float = 0f,
    val skinDetailPreservation: Float = 0.65f,
    val lowLightEnhancement: Float = 0f,
    val colorRestoration: Float = 0f,
    val frameInterpolation: FrameInterpolationTarget = FrameInterpolationTarget.OFF,
    val videoStabilization: Boolean = false,
    val artifactRemoval: Float = 0f,
    val autoQualityOptimize: Boolean = false,
    val detectedSceneLabel: String = ""
)

@JsonClass(generateAdapter = true)
data class SharpenParams(
    val masterSharpen: Float = 0f,
    val detailSharpen: Float = 0f,
    val textureSharpen: Float = 0f,
    val structureSharpen: Float = 0f,
    val edgeSharpen: Float = 0f,
    val microContrast: Float = 0f,
    val fineDetail: Float = 0f,
    val clarity: Float = 0f,
    val radius: Float = 1.4f,
    val intensity: Float = 1.0f,
    val threshold: Float = 0.08f,
    val haloReduction: Float = 0.35f,
    val noiseProtection: Float = 0.25f
)

@JsonClass(generateAdapter = true)
data class RgbColorSharpenParams(
    val masterRgbIntensity: Float = 0f,
    val redSharpen: Float = 0f,
    val greenSharpen: Float = 0f,
    val blueSharpen: Float = 0f,
    val yellowSharpen: Float = 0f,
    val orangeSharpen: Float = 0f,
    val pinkSharpen: Float = 0f,
    val purpleSharpen: Float = 0f,
    val cyanSharpen: Float = 0f,
    val colorDetail: Float = 0f,
    val colorEdgeEnhancement: Float = 0f,
    val redGain: Float = 1f,
    val greenGain: Float = 1f,
    val blueGain: Float = 1f,
    val colorMasking: Float = 0.2f,
    val colorProtection: Float = 0.3f,
    val colorSensitivity: Float = 0.5f,
    val previewColorBand: SelectiveHueBand? = null
)

@JsonClass(generateAdapter = true)
data class ColorGradingParams(
    val exposure: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val gamma: Float = 1.0f,
    val hue: Float = 0f,
    val curveShadow: Float = 0f,
    val curveMidtone: Float = 0f,
    val curveHighlight: Float = 0f,
    val liftR: Float = 0f,
    val liftG: Float = 0f,
    val liftB: Float = 0f,
    val gammaWheelR: Float = 0f,
    val gammaWheelG: Float = 0f,
    val gammaWheelB: Float = 0f,
    val gainR: Float = 0f,
    val gainG: Float = 0f,
    val gainB: Float = 0f,
    val hslBand: SelectiveHueBand = SelectiveHueBand.RED,
    val hslHueShift: Float = 0f,
    val hslSaturation: Float = 0f,
    val hslLightness: Float = 0f,
    val lutPreset: FilmLutPreset = FilmLutPreset.NONE,
    val lutIntensity: Float = 0.75f,
    val customLutPath: String? = null,
    val customLutName: String? = null
)

@JsonClass(generateAdapter = true)
data class EffectsParams(
    val motionBlur: Float = 0f,
    val directionalBlur: Float = 0f,
    val gaussianBlur: Float = 0f,
    val lensBlur: Float = 0f,
    val glow: Float = 0f,
    val bloom: Float = 0f,
    val rgbSplit: Float = 0f,
    val chromaticAberration: Float = 0f,
    val vignette: Float = 0f,
    val filmGrain: Float = 0f,
    val softFocus: Float = 0f,
    val glassEffect: Float = 0f,
    val glassBreak: Float = 0f,
    val neonGlow: Float = 0f,
    val lightLeak: Float = 0f,
    val lensFlare: Float = 0f,
    val cinematicGlow: Float = 0f,
    val colorize: Float = 0f,
    val colorizeHue: Float = 200f,
    val hdrLook: Float = 0f,
    val vintageLook: Float = 0f,
    val animeColorStyle: Float = 0f
)

@JsonClass(generateAdapter = true)
data class VideoEditParams(
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val splitPointsMs: List<Long> = emptyList(),
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val rotationDegrees: Int = 0,
    val speedMultiplier: Float = 1.0f,
    val transitionType: TransitionEffectType = TransitionEffectType.NONE,
    val textOverlay: String = "",
    val textOverlayPosition: TextOverlayPosition = TextOverlayPosition.BOTTOM,
    val subtitleText: String = "",
    val subtitleStartMs: Long = 0L,
    val subtitleEndMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class AudioParams(
    val originalVolume: Float = 1.0f,
    val muteOriginal: Boolean = false,
    val bgMusicUri: String? = null,
    val bgMusicName: String? = null,
    val bgMusicVolume: Float = 0.7f,
    val replaceOriginalAudio: Boolean = false,
    val normalizeAudio: Boolean = false,
    val noiseReduction: Float = 0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val extractAudioOnly: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ExportConfig(
    val resolution: ExportResolution = ExportResolution.RES_1080P,
    val fps: Int = 30,
    val codec: ExportCodec = ExportCodec.H264,
    val container: ExportContainer = ExportContainer.MP4,
    val bitrateMbps: Int = 14,
    val qualityPreset: ExportQualityPreset = ExportQualityPreset.HIGH,
    val photoFormat: PhotoExportFormat = PhotoExportFormat.JPEG,
    val photoQuality: Int = 95,
    val preserveExif: Boolean = true
)

@JsonClass(generateAdapter = true)
data class EnhancementSuite(
    val ai: AiEnhanceParams = AiEnhanceParams(),
    val sharpen: SharpenParams = SharpenParams(),
    val rgbSharpen: RgbColorSharpenParams = RgbColorSharpenParams(),
    val color: ColorGradingParams = ColorGradingParams(),
    val effects: EffectsParams = EffectsParams(),
    val videoEdit: VideoEditParams = VideoEditParams(),
    val audio: AudioParams = AudioParams(),
    val export: ExportConfig = ExportConfig()
)

@JsonClass(generateAdapter = true)
data class CustomSharpenProfile(
    val name: String,
    val params: SharpenParams
)

data class StudioPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val suite: EnhancementSuite
)

object BuiltInPresets {
    val dashboardPresets: List<StudioPreset> = listOf(
        StudioPreset(
            id = "ai_cinema_4k",
            name = "Cinema 4K Clarity",
            subtitle = "Detail + Teal/Orange + Halo-safe Sharpen",
            suite = EnhancementSuite(
                ai = AiEnhanceParams(
                    upscaleFactor = UpscaleFactor.X2,
                    detailReconstruction = 0.55f,
                    noiseRemoval = 0.3f,
                    colorRestoration = 0.35f,
                    autoQualityOptimize = true
                ),
                sharpen = SharpenParams(
                    masterSharpen = 0.45f,
                    detailSharpen = 0.4f,
                    clarity = 0.3f,
                    haloReduction = 0.5f,
                    noiseProtection = 0.4f
                ),
                color = ColorGradingParams(
                    contrast = 0.16f,
                    vibrance = 0.22f,
                    lutPreset = FilmLutPreset.TEAL_ORANGE,
                    lutIntensity = 0.5f
                ),
                effects = EffectsParams(cinematicGlow = 0.18f, vignette = 0.15f)
            )
        ),
        StudioPreset(
            id = "low_light_rescue",
            name = "Night Vision Rescue",
            subtitle = "Low-light lift + Denoise + Deblur",
            suite = EnhancementSuite(
                ai = AiEnhanceParams(
                    noiseRemoval = 0.65f,
                    lowLightEnhancement = 0.7f,
                    motionBlurReduction = 0.4f,
                    artifactRemoval = 0.45f
                ),
                sharpen = SharpenParams(
                    masterSharpen = 0.3f,
                    noiseProtection = 0.75f
                ),
                color = ColorGradingParams(
                    exposure = 0.35f,
                    shadows = 0.45f,
                    contrast = 0.12f,
                    saturation = 0.1f
                )
            )
        ),
        StudioPreset(
            id = "portrait_pro",
            name = "Portrait Pro Skin",
            subtitle = "Face detail + Skin preservation + Soft bloom",
            suite = EnhancementSuite(
                ai = AiEnhanceParams(
                    faceRestoration = 0.65f,
                    skinDetailPreservation = 0.85f,
                    noiseRemoval = 0.25f,
                    colorRestoration = 0.2f
                ),
                sharpen = SharpenParams(
                    detailSharpen = 0.35f,
                    fineDetail = 0.4f,
                    haloReduction = 0.6f
                ),
                rgbSharpen = RgbColorSharpenParams(
                    masterRgbIntensity = 0.25f,
                    orangeSharpen = 0.2f,
                    colorProtection = 0.65f
                ),
                effects = EffectsParams(softFocus = 0.15f, bloom = 0.14f)
            )
        ),
        StudioPreset(
            id = "anime_neon",
            name = "Anime Neon Pop",
            subtitle = "Crisp line edges + Neon glow + Vibrant LUT",
            suite = EnhancementSuite(
                sharpen = SharpenParams(
                    masterSharpen = 0.55f,
                    edgeSharpen = 0.65f,
                    structureSharpen = 0.4f
                ),
                rgbSharpen = RgbColorSharpenParams(
                    masterRgbIntensity = 0.55f,
                    cyanSharpen = 0.5f,
                    pinkSharpen = 0.45f,
                    purpleSharpen = 0.45f
                ),
                color = ColorGradingParams(
                    contrast = 0.2f,
                    saturation = 0.25f,
                    lutPreset = FilmLutPreset.NEON_CYBER,
                    lutIntensity = 0.55f
                ),
                effects = EffectsParams(animeColorStyle = 0.6f, neonGlow = 0.3f)
            )
        )
    )

    val sharpenPresets: List<Pair<String, SharpenParams>> = listOf(
        "Balanced Crisp" to SharpenParams(masterSharpen = 0.4f, detailSharpen = 0.35f, clarity = 0.2f, haloReduction = 0.5f, noiseProtection = 0.4f),
        "Micro Texture" to SharpenParams(masterSharpen = 0.3f, textureSharpen = 0.65f, fineDetail = 0.55f, microContrast = 0.4f, radius = 1.1f),
        "Edge Punch" to SharpenParams(masterSharpen = 0.5f, edgeSharpen = 0.7f, structureSharpen = 0.45f, threshold = 0.12f, haloReduction = 0.6f),
        "Portrait Safe" to SharpenParams(detailSharpen = 0.28f, fineDetail = 0.35f, haloReduction = 0.75f, noiseProtection = 0.7f, threshold = 0.2f)
    )

    val rgbSharpenPresets: List<Pair<String, RgbColorSharpenParams>> = listOf(
        "True Spectrum" to RgbColorSharpenParams(masterRgbIntensity = 0.45f, redSharpen = 0.35f, greenSharpen = 0.35f, blueSharpen = 0.35f, colorDetail = 0.4f),
        "Golden Hour Warm" to RgbColorSharpenParams(masterRgbIntensity = 0.5f, redSharpen = 0.45f, orangeSharpen = 0.6f, yellowSharpen = 0.5f, colorEdgeEnhancement = 0.35f),
        "Cyber Cyan/Magenta" to RgbColorSharpenParams(masterRgbIntensity = 0.6f, cyanSharpen = 0.7f, pinkSharpen = 0.6f, purpleSharpen = 0.55f, colorDetail = 0.5f),
        "Nature Emerald" to RgbColorSharpenParams(masterRgbIntensity = 0.5f, greenSharpen = 0.7f, cyanSharpen = 0.4f, yellowSharpen = 0.35f, colorProtection = 0.45f)
    )

    val effectPresets: List<Pair<String, EffectsParams>> = listOf(
        "Clean Studio" to EffectsParams(),
        "Cinematic Anamorphic" to EffectsParams(cinematicGlow = 0.35f, lensFlare = 0.22f, vignette = 0.28f, filmGrain = 0.12f),
        "Cyberpunk Glitch" to EffectsParams(rgbSplit = 0.38f, chromaticAberration = 0.4f, neonGlow = 0.45f, glow = 0.25f),
        "Shattered Glass" to EffectsParams(glassBreak = 0.55f, glassEffect = 0.35f, chromaticAberration = 0.2f),
        "HDR Drama" to EffectsParams(hdrLook = 0.72f, vignette = 0.2f),
        "Retro Kodak" to EffectsParams(vintageLook = 0.65f, filmGrain = 0.32f, lightLeak = 0.35f, vignette = 0.3f)
    )
}
