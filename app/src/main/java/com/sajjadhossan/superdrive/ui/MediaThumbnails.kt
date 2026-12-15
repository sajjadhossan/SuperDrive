package com.sajjadhossan.superdrive.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.ParcelFileDescriptor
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

/** Renders the first page of a PDF as a small preview; null while loading or when it cannot be read. */
@Composable
fun rememberPdfThumbnail(file: File?, maxWidth: Int = 480): ImageBitmap? {
    val state = produceState<Bitmap?>(initialValue = null, key1 = file, key2 = maxWidth) {
        if (file == null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        if (renderer.pageCount == 0) return@use null
                        renderer.openPage(0).use { page ->
                            val width = minOf(maxWidth, page.width).coerceAtLeast(1)
                            val height = (width.toFloat() * page.height / page.width)
                                .toInt()
                                .coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    }
                }
            }.getOrNull()
        }
    }
    return state.value?.asImageBitmap()
}

/** Reads the beginning of a text-like file for a code preview; null while loading. */
@Composable
fun rememberTextPreview(file: File?, maxChars: Int = 400): String? {
    val state = produceState<String?>(initialValue = null, key1 = file, key2 = maxChars) {
        if (file == null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                file.bufferedReader().use { reader ->
                    val buffer = CharArray(maxChars)
                    val read = reader.read(buffer)
                    if (read <= 0) null else String(buffer, 0, read).trim()
                }
            }.getOrNull()
        }
    }
    return state.value
}
