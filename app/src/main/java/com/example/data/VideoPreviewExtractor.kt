package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExtractedVideoPreview(
    val displayName: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val bitrateBps: Long,
    val rotationDeg: Int,
    val frames: List<Bitmap>
)

class VideoPreviewExtractor(private val context: Context) {

    suspend fun extract(uri: Uri): Result<ExtractedVideoPreview> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0

            val sampleCount = if (durationMs > 800L) 6 else 1
            val frames = mutableListOf<Bitmap>()
            for (i in 0 until sampleCount) {
                val timeUs = if (durationMs > 0 && sampleCount > 1) {
                    (durationMs * 1000L * i) / sampleCount
                } else {
                    0L
                }
                val rawBitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (rawBitmap != null) {
                    frames.add(downscaleIfNeeded(rawBitmap, 960))
                }
            }

            if (frames.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("No decodable video frames found"))
            }

            Result.success(
                ExtractedVideoPreview(
                    displayName = resolveDisplayName(uri),
                    width = width,
                    height = height,
                    durationMs = durationMs,
                    bitrateBps = bitrate,
                    rotationDeg = rotation,
                    frames = frames
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = if (w >= h) maxDim.toFloat() / w else maxDim.toFloat() / h
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    return cursor.getString(idx) ?: "selected_video.mp4"
                }
            }
        }
        return uri.lastPathSegment ?: "selected_video.mp4"
    }
}
