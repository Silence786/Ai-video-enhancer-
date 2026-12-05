package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.util.Log
import com.example.data.model.ExportResolution
import com.example.data.model.HardwareCapabilitiesInfo
import com.example.data.model.StorageStats
import java.io.File

object HardwareCapabilities {
    private const val TAG = "HardwareCapabilities"

    fun inspect(context: Context): HardwareCapabilitiesInfo {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1024L)
        val availableRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(256L)

        var maxWidth = 1920
        var maxHeight = 1080
        var maxFps = 60
        var supportsHevc = false

        try {
            val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
            for (info in codecList.codecInfos) {
                if (!info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.equals("video/hevc", ignoreCase = true)) {
                        supportsHevc = true
                    }
                    if (type.equals("video/avc", ignoreCase = true) ||
                        type.equals("video/hevc", ignoreCase = true)
                    ) {
                        val caps = info.getCapabilitiesForType(type)
                        val videoCaps = caps.videoCapabilities ?: continue
                        val supportedWidths = videoCaps.supportedWidths
                        val supportedHeights = videoCaps.supportedHeights
                        if (supportedWidths.upper > maxWidth) {
                            maxWidth = supportedWidths.upper
                        }
                        if (supportedHeights.upper > maxHeight) {
                            maxHeight = supportedHeights.upper
                        }
                        val fpsUpper = videoCaps.supportedFrameRates.upper
                        if (fpsUpper > maxFps) {
                            maxFps = fpsUpper.coerceAtMost(120)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying MediaCodecList", e)
        }

        val gpuRenderer = queryGpuRenderer()
        val supports4k = maxWidth >= 3840 && maxHeight >= 2160
        val supports8k = maxWidth >= 7680 && maxHeight >= 4320
        val supports120Fps = maxFps >= 120
        val previewScale = when {
            availableRamMb >= 3000 -> 1.0f
            availableRamMb >= 1500 -> 0.75f
            else -> 0.5f
        }

        return HardwareCapabilitiesInfo(
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            gpuRenderer = gpuRenderer,
            maxSupportedWidth = maxWidth,
            maxSupportedHeight = maxHeight,
            supportsHevc = supportsHevc,
            maxSupportedFps = maxFps.coerceIn(30, 120),
            supports8k = supports8k,
            supports4k = supports4k,
            supports120Fps = supports120Fps,
            recommendedPreviewScale = previewScale
        )
    }

    fun isResolutionSupported(
        resolution: ExportResolution,
        caps: HardwareCapabilitiesInfo
    ): Boolean {
        return resolution.width <= caps.maxSupportedWidth &&
            resolution.height <= caps.maxSupportedHeight
    }

    fun isFpsSupported(fps: Int, caps: HardwareCapabilitiesInfo): Boolean {
        return fps <= caps.maxSupportedFps
    }

    fun queryStorageStats(context: Context): StorageStats {
        val filesDir = context.filesDir
        val cacheDir = context.cacheDir
        val exportsDir = File(filesDir, "exports")
        val exportsBytes = directorySize(exportsDir)
        val appFilesBytes = (directorySize(filesDir) - exportsBytes).coerceAtLeast(0L)
        val cacheBytes = directorySize(cacheDir)
        val freeBytes = filesDir.usableSpace
        val totalBytes = filesDir.totalSpace
        return StorageStats(
            appFilesBytes = appFilesBytes,
            cacheBytes = cacheBytes,
            exportsBytes = exportsBytes,
            freeDeviceBytes = freeBytes,
            totalDeviceBytes = totalBytes
        )
    }

    fun clearAppCache(context: Context): Long {
        val before = directorySize(context.cacheDir)
        deleteRecursively(context.cacheDir, keepRoot = true)
        val tempDir = File(context.filesDir, "temp")
        if (tempDir.exists()) deleteRecursively(tempDir, keepRoot = false)
        val after = directorySize(context.cacheDir)
        return (before - after).coerceAtLeast(0L)
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += if (child.isDirectory) directorySize(child) else child.length()
        }
        return total
    }

    private fun deleteRecursively(file: File, keepRoot: Boolean) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursively(it, keepRoot = false) }
        }
        if (!keepRoot) {
            file.delete()
        }
    }

    private fun queryGpuRenderer(): String {
        return try {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return "OpenGL ES GPU"
            }
            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
            val config = configs[0] ?: return "OpenGL ES GPU"
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            val eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            val surfAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            val eglSurface = EGL14.eglCreatePbufferSurface(display, config, surfAttribs, 0)
            EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "OpenGL ES GPU"
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, eglSurface)
            EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
            renderer
        } catch (_: Throwable) {
            "OpenGL ES GPU"
        }
    }
}
