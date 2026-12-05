package com.example.data.model

import com.squareup.moshi.JsonClass

enum class MediaType {
    PHOTO,
    VIDEO,
    AUDIO
}

@JsonClass(generateAdapter = true)
data class MediaAsset(
    val id: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val frameRate: Float = 0f,
    val videoCodec: String = "",
    val audioCodec: String = "",
    val audioSampleRate: Int = 0,
    val audioChannels: Int = 0,
    val bitrateBps: Long = 0L,
    val thumbnailPath: String? = null,
    val localCachePath: String? = null,
    val addedAt: Long = System.currentTimeMillis()
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "Audio Only"

    val formattedSize: String
        get() {
            val kb = sizeBytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format("%.2f GB", gb)
                mb >= 1.0 -> String.format("%.1f MB", mb)
                else -> String.format("%.0f KB", kb.coerceAtLeast(1.0))
            }
        }

    val formattedDuration: String
        get() {
            if (durationMs <= 0L) return "--:--"
            val totalSeconds = durationMs / 1000L
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            return String.format("%02d:%02d", mins, secs)
        }
}

sealed interface ImportValidationResult {
    data class Valid(val asset: MediaAsset) : ImportValidationResult
    data class Error(val message: String, val fileName: String = "") : ImportValidationResult
}

data class HardwareCapabilitiesInfo(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val gpuRenderer: String,
    val maxSupportedWidth: Int,
    val maxSupportedHeight: Int,
    val supportsHevc: Boolean,
    val maxSupportedFps: Int,
    val supports8k: Boolean,
    val supports4k: Boolean,
    val supports120Fps: Boolean,
    val recommendedPreviewScale: Float
)

data class StorageStats(
    val appFilesBytes: Long,
    val cacheBytes: Long,
    val exportsBytes: Long,
    val freeDeviceBytes: Long,
    val totalDeviceBytes: Long
)
