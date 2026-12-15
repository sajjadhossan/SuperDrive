package com.sajjadhossan.superdrive.ui

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Extracts video frames for previews, with a small in-memory cache. */
object MediaThumbnails {

    private const val MAX_CACHED = 32

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHED) {}

    private fun key(file: File): String =
        "${file.absolutePath}|${file.lastModified()}|${file.length()}"

    fun cached(file: File): Bitmap? = cache.get(key(file))

    suspend fun load(file: File, maxSize: Int): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = key(file)
        cache.get(cacheKey)?.let { return@withContext it }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    0,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxSize,
                    maxSize,
                )
            } else {
                retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { scale(it, maxSize) }
            }
            frame?.let { cache.put(cacheKey, it) }
            frame
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scale(bitmap: Bitmap, maxSize: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxSize) return bitmap
        val factor = maxSize.toFloat() / largest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * factor).toInt().coerceAtLeast(1),
            (bitmap.height * factor).toInt().coerceAtLeast(1),
            true,
        )
    }
}

/** Loads a video frame off the main thread; null while loading or when the file is not a video. */
@Composable
fun rememberMediaThumbnail(file: File?, maxSize: Int = 320): ImageBitmap? {
    val cached = file?.let { MediaThumbnails.cached(it) }
    val state = produceState(initialValue = cached, key1 = file, key2 = maxSize) {
        if (value == null && file != null) {
            value = MediaThumbnails.load(file, maxSize)
        }
    }
    return state.value?.asImageBitmap()
}
