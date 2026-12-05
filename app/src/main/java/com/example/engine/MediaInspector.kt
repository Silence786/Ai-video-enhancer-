package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.data.model.ImportValidationResult
import com.example.data.model.MediaAsset
import com.example.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

object MediaInspector {
    private const val TAG = "MediaInspector"

    private val SUPPORTED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp")
    private val SUPPORTED_VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "mkv", "webm", "3gp")
    private val SUPPORTED_AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "ogg", "flac")

    suspend fun inspectAndCacheImport(
        context: Context,
        uri: Uri,
        forcedType: MediaType? = null
    ): ImportValidationResult = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty()
            var displayName = "imported_media"
            var sizeBytes = 0L

            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            val ext = displayName.substringAfterLast('.', "").lowercase()
            val detectedType = when {
                mimeType.startsWith("image/") || ext in SUPPORTED_IMAGE_EXTENSIONS -> MediaType.PHOTO
                mimeType.startsWith("video/") || ext in SUPPORTED_VIDEO_EXTENSIONS -> MediaType.VIDEO
                mimeType.startsWith("audio/") || ext in SUPPORTED_AUDIO_EXTENSIONS -> MediaType.AUDIO
                forcedType != null -> forcedType
                else -> null
            }

            if (detectedType == null) {
                return@withContext ImportValidationResult.Error(
                    message = "Unsupported format ($mimeType / .$ext). Select JPG, PNG, WEBP, HEIC, MP4, MOV, MKV, MP3, WAV, or M4A.",
                    fileName = displayName
                )
            }

            // Copy stream into private app storage so original media is preserved untouched
            val importsDir = File(context.filesDir, "imports").apply { mkdirs() }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val assetId = UUID.randomUUID().toString()
            val cacheFile = File(importsDir, "${assetId}_$safeName")

            val copiedBytes = resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cacheFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext ImportValidationResult.Error(
                message = "Unable to open selected file stream.",
                fileName = displayName
            )

            if (copiedBytes <= 0L) {
                cacheFile.delete()
                return@withContext ImportValidationResult.Error(
                    message = "Selected file is empty (0 bytes) or corrupted.",
                    fileName = displayName
                )
            }
            if (sizeBytes <= 0L) sizeBytes = copiedBytes

            when (detectedType) {
                MediaType.PHOTO -> inspectPhoto(context, cacheFile, assetId, uri, displayName, mimeType.ifBlank { "image/$ext" }, sizeBytes)
                MediaType.VIDEO -> inspectVideo(context, cacheFile, assetId, uri, displayName, mimeType.ifBlank { "video/$ext" }, sizeBytes)
                MediaType.AUDIO -> inspectAudio(cacheFile, assetId, uri, displayName, mimeType.ifBlank { "audio/$ext" }, sizeBytes)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission error inspecting URI", e)
            ImportValidationResult.Error("Permission denied accessing the selected file. Please re-select via system picker.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing media", e)
            ImportValidationResult.Error("Failed to import media: ${e.localizedMessage ?: "Corrupted or unsupported file"}")
        }
    }

    private fun inspectPhoto(
        context: Context,
        cacheFile: File,
        assetId: String,
        originalUri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long
    ): ImportValidationResult {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(cacheFile.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            cacheFile.delete()
            return ImportValidationResult.Error("Corrupted image header: unable to decode dimensions.", displayName)
        }

        val thumbPath = createImageThumbnail(context, cacheFile, assetId)
        return ImportValidationResult.Valid(
            MediaAsset(
                id = assetId,
                uriString = Uri.fromFile(cacheFile).toString(),
                displayName = displayName,
                mimeType = mimeType,
                mediaType = MediaType.PHOTO,
                sizeBytes = sizeBytes,
                width = boundsOpts.outWidth,
                height = boundsOpts.outHeight,
                thumbnailPath = thumbPath,
                localCachePath = cacheFile.absolutePath
            )
        )
    }

    private fun inspectVideo(
        context: Context,
        cacheFile: File,
        assetId: String,
        originalUri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long
    ): ImportValidationResult {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        try {
            retriever.setDataSource(cacheFile.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            var fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f

            var videoCodec = ""
            var audioCodec = ""
            var audioSampleRate = 0
            var audioChannels = 0

            extractor.setDataSource(cacheFile.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("video/")) {
                    videoCodec = trackMime.removePrefix("video/").uppercase()
                    if (fps <= 0f && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                    }
                } else if (trackMime.startsWith("audio/")) {
                    audioCodec = trackMime.removePrefix("audio/").uppercase()
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        audioSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        audioChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }

            if (width <= 0 || height <= 0) {
                cacheFile.delete()
                return ImportValidationResult.Error("Corrupted video stream or unsupported codec.", displayName)
            }

            val thumbBitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val thumbPath = thumbBitmap?.let { bmp ->
                val file = File(File(context.filesDir, "thumbs").apply { mkdirs() }, "$assetId.jpg")
                FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 85, out) }
                bmp.recycle()
                file.absolutePath
            }

            return ImportValidationResult.Valid(
                MediaAsset(
                    id = assetId,
                    uriString = Uri.fromFile(cacheFile).toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    mediaType = MediaType.VIDEO,
                    sizeBytes = sizeBytes,
                    width = width,
                    height = height,
                    durationMs = durationMs,
                    frameRate = if (fps > 0f) fps else 30f,
                    videoCodec = videoCodec.ifBlank { "AVC" },
                    audioCodec = audioCodec.ifBlank { "None" },
                    audioSampleRate = audioSampleRate,
                    audioChannels = audioChannels,
                    bitrateBps = bitrate,
                    thumbnailPath = thumbPath,
                    localCachePath = cacheFile.absolutePath
                )
            )
        } finally {
            runCatching { retriever.release() }
            runCatching { extractor.release() }
        }
    }

    private fun inspectAudio(
        cacheFile: File,
        assetId: String,
        originalUri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long
    ): ImportValidationResult {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        try {
            retriever.setDataSource(cacheFile.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            var audioCodec = ""
            var sampleRate = 0
            var channels = 0

            extractor.setDataSource(cacheFile.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("audio/")) {
                    audioCodec = trackMime.removePrefix("audio/").uppercase()
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                }
            }

            if (durationMs <= 0L && audioCodec.isBlank()) {
                cacheFile.delete()
                return ImportValidationResult.Error("Corrupted or unreadable audio stream.", displayName)
            }

            return ImportValidationResult.Valid(
                MediaAsset(
                    id = assetId,
                    uriString = Uri.fromFile(cacheFile).toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    mediaType = MediaType.AUDIO,
                    sizeBytes = sizeBytes,
                    durationMs = durationMs,
                    audioCodec = audioCodec.ifBlank { "AAC" },
                    audioSampleRate = sampleRate,
                    audioChannels = channels,
                    bitrateBps = bitrate,
                    localCachePath = cacheFile.absolutePath
                )
            )
        } finally {
            runCatching { retriever.release() }
            runCatching { extractor.release() }
        }
    }

    fun loadNormalizedBitmap(path: String, maxDimension: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        var inSampleSize = 1
        while ((opts.outWidth / inSampleSize) > maxDimension || (opts.outHeight / inSampleSize) > maxDimension) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            this.inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(path, decodeOpts) ?: return null

        val exifAngle = runCatching {
            val exif = ExifInterface(path)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        val oriented = if (exifAngle != 0f) {
            val m = Matrix().apply { postRotate(exifAngle) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                if (it !== raw) raw.recycle()
            }
        } else {
            raw
        }

        val scale = min(maxDimension.toFloat() / oriented.width, maxDimension.toFloat() / oriented.height)
        return if (scale < 1f) {
            val w = (oriented.width * scale).toInt().coerceAtLeast(1)
            val h = (oriented.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(oriented, w, h, true).also {
                if (it !== oriented) oriented.recycle()
            }
        } else {
            oriented
        }
    }

    suspend fun extractVideoFrame(path: String, positionMs: Long, maxDimension: Int): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val frame = retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
                ?: return@withContext null
            val scale = min(maxDimension.toFloat() / frame.width, maxDimension.toFloat() / frame.height)
            if (scale < 1f) {
                val w = (frame.width * scale).toInt().coerceAtLeast(1)
                val h = (frame.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(frame, w, h, true).also {
                    if (it !== frame) frame.recycle()
                }
            } else {
                frame
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting video frame", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractAudioWaveform(path: String, sampleBins: Int = 72): List<Float> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val peaks = MutableList(sampleBins) { 0.08f }
        try {
            extractor.setDataSource(path)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return@withContext peaks
            extractor.selectTrack(audioTrackIndex)

            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1_000_000L)
            } else {
                10_000_000L
            }
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var framesDecoded = 0

            // Sample across up to 80 buffers for fast responsive waveform extraction
            while (!outputDone && framesDecoded < 120) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(4_000L)
                    if (inIndex >= 0) {
                        val inBuffer = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                            // Jump ahead slightly for long tracks so we sample the whole timeline
                            val stepUs = (durationUs / sampleBins).coerceAtLeast(25_000L)
                            extractor.seekTo(pts + stepUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 4_000L)
                if (outIndex >= 0) {
                    if (info.size > 0) {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null) {
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val shortBuf = outBuf.asShortBuffer()
                            var maxAmp = 0
                            while (shortBuf.hasRemaining()) {
                                val amp = abs(shortBuf.get().toInt())
                                if (amp > maxAmp) maxAmp = amp
                            }
                            val bin = ((info.presentationTimeUs.toFloat() / durationUs) * sampleBins)
                                .toInt().coerceIn(0, sampleBins - 1)
                            val normalized = (maxAmp / 32767f).coerceIn(0.06f, 1f)
                            if (normalized > peaks[bin]) peaks[bin] = normalized
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    framesDecoded++
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                } else if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }
            peaks
        } catch (e: Exception) {
            Log.w(TAG, "Waveform extraction fallback", e)
            peaks
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun createImageThumbnail(context: Context, imageFile: File, assetId: String): String? {
        return try {
            val bmp = loadNormalizedBitmap(imageFile.absolutePath, 360) ?: return null
            val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val thumbFile = File(thumbDir, "$assetId.jpg")
            FileOutputStream(thumbFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            bmp.recycle()
            thumbFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
