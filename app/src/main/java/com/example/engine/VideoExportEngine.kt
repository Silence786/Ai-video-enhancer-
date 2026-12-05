package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.data.model.EnhancementSuite
import com.example.data.model.ExportCodec
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

@OptIn(UnstableApi::class)
object VideoExportEngine {

    data class VideoExportOutput(
        val file: File,
        val sizeBytes: Long,
        val durationMs: Long,
        val verifiedWidth: Int,
        val verifiedHeight: Int,
        val mediaStoreUri: Uri?
    )

    suspend fun exportVideo(
        context: Context,
        sourcePath: String,
        sourceDurationMs: Long,
        suite: EnhancementSuite,
        fileNamePrefix: String,
        saveToGallery: Boolean,
        onProgress: (Float) -> Unit,
        onTransformerReady: (Transformer) -> Unit = {}
    ): Result<VideoExportOutput> {
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val cleanPrefix = fileNamePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val isAudioOnly = suite.audio.extractAudioOnly
        val ext = if (isAudioOnly) "m4a" else suite.export.container.extension
        val outFile = File(exportsDir, "${cleanPrefix}_${System.currentTimeMillis()}.$ext")

        val mainHandler = Handler(Looper.getMainLooper())

        return suspendCancellableCoroutine { cont ->
            mainHandler.post {
                try {
                    val edit = suite.videoEdit
                    val mediaItemBuilder = MediaItem.Builder().setUri(Uri.fromFile(File(sourcePath)))
                    val trimStart = edit.trimStartMs.coerceAtLeast(0L)
                    val trimEnd = edit.trimEndMs.takeIf { it > trimStart + 200L } ?: sourceDurationMs
                    if (trimStart > 0L || (sourceDurationMs > 0L && trimEnd < sourceDurationMs)) {
                        mediaItemBuilder.setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(trimStart)
                                .setEndPositionMs(trimEnd.coerceAtLeast(trimStart + 200L))
                                .build()
                        )
                    }

                    val clipDuration = (trimEnd - trimStart).coerceAtLeast(sourceDurationMs)
                    val videoEffects = if (isAudioOnly) {
                        emptyList()
                    } else {
                        VideoGlEffectFactory.buildExportVideoEffects(
                            suite = suite,
                            targetResolution = suite.export.resolution,
                            targetFps = suite.export.fps
                        )
                    }

                    val removeOrigAudio = suite.audio.muteOriginal || suite.audio.replaceOriginalAudio
                    val origAudioProcessors = if (removeOrigAudio) {
                        emptyList()
                    } else {
                        VideoGlEffectFactory.buildAudioProcessors(suite.audio, clipDuration)
                    }

                    val primaryItem = EditedMediaItem.Builder(mediaItemBuilder.build())
                        .setRemoveVideo(isAudioOnly)
                        .setRemoveAudio(removeOrigAudio)
                        .setEffects(Effects(origAudioProcessors, videoEffects))
                        .build()

                    val targetBitrateBps = (suite.export.bitrateMbps * 1_000_000f * suite.export.qualityPreset.bitrateScale)
                        .toInt()
                        .coerceIn(1_500_000, 120_000_000)

                    val encoderFactory = DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder()
                                .setBitrate(targetBitrateBps)
                                .build()
                        )
                        .build()

                    val targetVideoMime = when (suite.export.codec) {
                        ExportCodec.HEVC -> MimeTypes.VIDEO_H265
                        ExportCodec.H264 -> MimeTypes.VIDEO_H264
                    }

                    lateinit var transformer: Transformer
                    val progressHolder = ProgressHolder()
                    var finished = false

                    val progressRunnable = object : Runnable {
                        override fun run() {
                            if (finished) return
                            val state = transformer.getProgress(progressHolder)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                            }
                            if (state != Transformer.PROGRESS_STATE_NOT_STARTED && !finished) {
                                mainHandler.postDelayed(this, 250L)
                            }
                        }
                    }

                    val listener = object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            finished = true
                            mainHandler.removeCallbacks(progressRunnable)
                            onProgress(1f)
                            val verified = verifyExportedFile(context, outFile, isAudioOnly, saveToGallery)
                            if (cont.isActive) cont.resume(verified)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            finished = true
                            mainHandler.removeCallbacks(progressRunnable)
                            outFile.delete()
                            if (cont.isActive) {
                                cont.resume(Result.failure(exportException))
                            }
                        }
                    }

                    val builder = Transformer.Builder(context)
                        .setEncoderFactory(encoderFactory)
                        .addListener(listener)
                    if (!isAudioOnly) {
                        builder.setVideoMimeType(targetVideoMime)
                    }
                    transformer = builder.build()
                    onTransformerReady(transformer)

                    cont.invokeOnCancellation {
                        mainHandler.post {
                            finished = true
                            mainHandler.removeCallbacks(progressRunnable)
                            runCatching { transformer.cancel() }
                            outFile.delete()
                        }
                    }

                    val bgUri = suite.audio.bgMusicUri
                    if (!isAudioOnly && !bgUri.isNullOrBlank()) {
                        val videoSequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(primaryItem))
                        val bgAudioProc = VideoGlEffectFactory.buildAudioProcessors(
                            suite.audio,
                            clipDuration,
                            overrideVolume = suite.audio.bgMusicVolume
                        )
                        val bgItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(bgUri)))
                            .setEffects(Effects(bgAudioProc, emptyList()))
                            .build()
                        val bgSequence = EditedMediaItemSequence.withAudioFrom(listOf(bgItem))
                            .buildUpon()
                            .setIsLooping(true)
                            .build()
                        val composition = Composition.Builder(videoSequence, bgSequence).build()
                        transformer.start(composition, outFile.absolutePath)
                    } else {
                        transformer.start(primaryItem, outFile.absolutePath)
                    }
                    mainHandler.postDelayed(progressRunnable, 200L)
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resume(Result.failure(t))
                }
            }
        }
    }

    private fun verifyExportedFile(
        context: Context,
        file: File,
        isAudioOnly: Boolean,
        saveToGallery: Boolean
    ): Result<VideoExportOutput> {
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalStateException("Exported file is empty or missing."))
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (!isAudioOnly && (w <= 0 || h <= 0)) {
                return Result.failure(IllegalStateException("Export verification failed: invalid video stream dimensions."))
            }
            val mediaStoreUri = if (saveToGallery) {
                saveMediaToDevice(context, file, isAudioOnly)
            } else null

            Result.success(
                VideoExportOutput(
                    file = file,
                    sizeBytes = file.length(),
                    durationMs = dur,
                    verifiedWidth = w,
                    verifiedHeight = h,
                    mediaStoreUri = mediaStoreUri
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun saveMediaToDevice(context: Context, file: File, isAudio: Boolean): Uri? {
        return try {
            val resolver = context.contentResolver
            val (collection, mime, relDir) = if (isAudio) {
                Triple(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    "audio/mp4",
                    "${Environment.DIRECTORY_MUSIC}/UltraAIEnhancer"
                )
            } else {
                val m = if (file.extension.equals("mov", true)) "video/quicktime" else "video/mp4"
                Triple(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    m,
                    "${Environment.DIRECTORY_MOVIES}/UltraAIEnhancer"
                )
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(collection, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            null
        }
    }
}
