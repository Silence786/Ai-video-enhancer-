package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ExportCodec
import com.example.data.model.ExportResolution
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ultra_ai_settings")

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    GERMAN("de", "Deutsch"),
    JAPANESE("ja", "日本語"),
    ARABIC("ar", "العربية")
}

enum class PreviewQuality(val label: String, val maxDim: Int) {
    FAST("Fast (720px)", 720),
    BALANCED("Balanced (1080px)", 1080),
    FULL("Full (1600px)", 1600)
}

enum class AiModelOption(val modelId: String, val label: String, val subtitle: String) {
    GEMINI_4_HYDROGEN("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Default flagship multimodal analyzer (App Check)"),
    GEMINI_35_LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Ultra-fast low-latency scene analyzer"),
    GEMINI_NANO_BANANA("gemini-nano-banana-2.1", "Gemini Nano Banana 2.1", "Cloud AI photo restoration & upscaling"),
    CUSTOM_ENDPOINT("custom", "Custom Cloud Endpoint", "User-configured REST endpoint + encrypted API key")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val previewQuality: PreviewQuality = PreviewQuality.BALANCED,
    val defaultResolution: ExportResolution = ExportResolution.RES_1080P,
    val defaultFps: Int = 30,
    val defaultCodec: ExportCodec = ExportCodec.H264,
    val defaultEnhancementStrength: Float = 0.5f,
    val selectedAiModel: AiModelOption = AiModelOption.GEMINI_4_HYDROGEN,
    val customEndpointUrl: String = "",
    val wifiOnlyCloudAi: Boolean = false,
    val autoSaveProjects: Boolean = true,
    val notifyOnExportComplete: Boolean = true,
    val stripLocationExifOnExport: Boolean = false
)

class AppSettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val PREVIEW_QUALITY = stringPreferencesKey("preview_quality")
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_resolution")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val DEFAULT_CODEC = stringPreferencesKey("default_codec")
        val DEFAULT_STRENGTH = floatPreferencesKey("default_strength")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val CUSTOM_ENDPOINT = stringPreferencesKey("custom_endpoint")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val NOTIFY_EXPORT = booleanPreferencesKey("notify_export")
        val STRIP_LOCATION = booleanPreferencesKey("strip_location")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "") }.getOrDefault(ThemeMode.DARK),
            language = runCatching { AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: "") }.getOrDefault(AppLanguage.ENGLISH),
            previewQuality = runCatching { PreviewQuality.valueOf(prefs[Keys.PREVIEW_QUALITY] ?: "") }.getOrDefault(PreviewQuality.BALANCED),
            defaultResolution = runCatching { ExportResolution.valueOf(prefs[Keys.DEFAULT_RESOLUTION] ?: "") }.getOrDefault(ExportResolution.RES_1080P),
            defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
            defaultCodec = runCatching { ExportCodec.valueOf(prefs[Keys.DEFAULT_CODEC] ?: "") }.getOrDefault(ExportCodec.H264),
            defaultEnhancementStrength = prefs[Keys.DEFAULT_STRENGTH] ?: 0.5f,
            selectedAiModel = runCatching { AiModelOption.valueOf(prefs[Keys.AI_MODEL] ?: "") }.getOrDefault(AiModelOption.GEMINI_4_HYDROGEN),
            customEndpointUrl = prefs[Keys.CUSTOM_ENDPOINT] ?: "",
            wifiOnlyCloudAi = prefs[Keys.WIFI_ONLY] ?: false,
            autoSaveProjects = prefs[Keys.AUTO_SAVE] ?: true,
            notifyOnExportComplete = prefs[Keys.NOTIFY_EXPORT] ?: true,
            stripLocationExifOnExport = prefs[Keys.STRIP_LOCATION] ?: false
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = AppSettings(
                themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "") }.getOrDefault(ThemeMode.DARK),
                language = runCatching { AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: "") }.getOrDefault(AppLanguage.ENGLISH),
                previewQuality = runCatching { PreviewQuality.valueOf(prefs[Keys.PREVIEW_QUALITY] ?: "") }.getOrDefault(PreviewQuality.BALANCED),
                defaultResolution = runCatching { ExportResolution.valueOf(prefs[Keys.DEFAULT_RESOLUTION] ?: "") }.getOrDefault(ExportResolution.RES_1080P),
                defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
                defaultCodec = runCatching { ExportCodec.valueOf(prefs[Keys.DEFAULT_CODEC] ?: "") }.getOrDefault(ExportCodec.H264),
                defaultEnhancementStrength = prefs[Keys.DEFAULT_STRENGTH] ?: 0.5f,
                selectedAiModel = runCatching { AiModelOption.valueOf(prefs[Keys.AI_MODEL] ?: "") }.getOrDefault(AiModelOption.GEMINI_4_HYDROGEN),
                customEndpointUrl = prefs[Keys.CUSTOM_ENDPOINT] ?: "",
                wifiOnlyCloudAi = prefs[Keys.WIFI_ONLY] ?: false,
                autoSaveProjects = prefs[Keys.AUTO_SAVE] ?: true,
                notifyOnExportComplete = prefs[Keys.NOTIFY_EXPORT] ?: true,
                stripLocationExifOnExport = prefs[Keys.STRIP_LOCATION] ?: false
            )
            val next = transform(current)
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.LANGUAGE] = next.language.name
            prefs[Keys.PREVIEW_QUALITY] = next.previewQuality.name
            prefs[Keys.DEFAULT_RESOLUTION] = next.defaultResolution.name
            prefs[Keys.DEFAULT_FPS] = next.defaultFps
            prefs[Keys.DEFAULT_CODEC] = next.defaultCodec.name
            prefs[Keys.DEFAULT_STRENGTH] = next.defaultEnhancementStrength
            prefs[Keys.AI_MODEL] = next.selectedAiModel.name
            prefs[Keys.CUSTOM_ENDPOINT] = next.customEndpointUrl
            prefs[Keys.WIFI_ONLY] = next.wifiOnlyCloudAi
            prefs[Keys.AUTO_SAVE] = next.autoSaveProjects
            prefs[Keys.NOTIFY_EXPORT] = next.notifyOnExportComplete
            prefs[Keys.STRIP_LOCATION] = next.stripLocationExifOnExport
        }
    }

    suspend fun resetAll() {
        context.settingsDataStore.edit { it.clear() }
    }
}
