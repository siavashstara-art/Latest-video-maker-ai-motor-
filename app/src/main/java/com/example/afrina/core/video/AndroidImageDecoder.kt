package com.example.afrina.core.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/**
 * Memory-bounded Android image validator, EXIF-normalizing decoder, and video keyframe extractor.
 * Validates dimensions and format via bounds-only pass before decoding downsampled bitmaps
 * so mid-range / older devices (like Galaxy/Redmi Note 8) never hold full-res photos in RAM.
 */
object AndroidImageDecoder {

    private val SUPPORTED_IMAGE_MIMES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
        "image/heic",
        "image/heif",
    )

    fun probeAndValidateImage(
        context: Context,
        item: VideoImageItem,
    ): Result<ValidatedImageMetadata> = runCatching {
        val uri = Uri.parse(item.uriString)
        val resolver = context.contentResolver
        val reportedMime = resolver.getType(uri)?.lowercase()

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw IllegalArgumentException("Unable to open selected image: ${item.uriString}")

        val detectedMime = bounds.outMimeType?.lowercase() ?: reportedMime
            ?: throw IllegalArgumentException("Unsupported or unreadable image format: ${item.uriString}")

        if (detectedMime !in SUPPORTED_IMAGE_MIMES && !detectedMime.startsWith("image/")) {
            throw IllegalArgumentException("Unsupported image MIME type: $detectedMime")
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("Invalid image dimensions (${bounds.outWidth}x${bounds.outHeight})")
        }

        val orientation = readExifOrientation(context, uri)
        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        ValidatedImageMetadata(
            uriString = item.uriString,
            mimeType = detectedMime,
            width = if (swapped) bounds.outHeight else bounds.outWidth,
            height = if (swapped) bounds.outWidth else bounds.outHeight,
            caption = item.caption.trim(),
            overlayPipUriString = item.overlayPipUriString?.takeIf { it.isNotBlank() },
            overlayTag = item.overlayTag?.takeIf { it.isNotBlank() },
            durationMsOverride = item.durationMsOverride?.coerceIn(
                VideoExportLimits.MIN_IMAGE_DURATION_MS,
                VideoExportLimits.MAX_IMAGE_DURATION_MS,
            ),
            motionPreset = item.motionPreset,
            scaleMode = item.scaleMode,
            transitionToNextOverride = item.transitionToNextOverride,
        )
    }

    fun decodeBoundedBitmap(
        context: Context,
        uriString: String,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap {
        val uri = Uri.parse(uriString)
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw IllegalStateException("Cannot open image stream: $uriString")

        val maxDesiredSide = (max(targetWidth, targetHeight) * 1.15f).toInt().coerceAtLeast(540)
        val sampleSize = computeInSampleSize(
            srcW = bounds.outWidth,
            srcH = bounds.outHeight,
            reqMaxSide = maxDesiredSide,
        )

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
        }

        val raw = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("Failed to decode image bitmap: $uriString")

        val orientation = readExifOrientation(context, uri)
        return applyExifTransform(raw, orientation)
    }

    /**
     * Extracts evenly-spaced high-res scene frames from a picked MP4/MOV video clip
     * into cache PNGs so creators can remix real video footage as editable timeline slides
     * (and optionally reuse the video's audio track via StreamingAudioTranscoder).
     */
    fun extractVideoKeyframesToCache(
        context: Context,
        videoUri: Uri,
        frameCount: Int = 4,
    ): Result<List<Uri>> = runCatching {
        val safeCount = frameCount.coerceIn(1, 8)
        val retriever = MediaMetadataRetriever()
        val cacheDir = File(context.cacheDir, "afrina_video_frames").apply { mkdirs() }
        val outputUris = mutableListOf<Uri>()
        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(500L) ?: 3_000L
            for (i in 0 until safeCount) {
                val frac = if (safeCount == 1) 0.5f else (i + 0.5f) / safeCount.toFloat()
                val timeUs = (durationMs * frac * 1_000L).toLong().coerceAtLeast(0L)
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: continue
                val outFile = File(cacheDir, "clip_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(outFile).use { fos ->
                    frame.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
                frame.recycle()
                outputUris += Uri.fromFile(outFile)
            }
            require(outputUris.isNotEmpty()) { "Could not decode any video frames from selected clip." }
            outputUris
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun applyExifTransform(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return source
        }
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (transformed != source) {
            source.recycle()
        }
        return transformed
    }

    private fun computeInSampleSize(srcW: Int, srcH: Int, reqMaxSide: Int): Int {
        var inSampleSize = 1
        val maxSide = max(srcW, srcH)
        while ((maxSide / inSampleSize) > (reqMaxSide * 1.35f)) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
