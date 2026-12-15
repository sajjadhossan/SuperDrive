package com.sajjadhossan.superdrive.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sajjadhossan.superdrive.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_TEXT_CHARS = 500_000
private const val MAX_CACHED_PDF_PAGES = 6

/** Full-screen in-app viewer for text, HTML and PDF files. */
@Composable
fun FileViewerDialog(file: File, onClose: () -> Unit) {
    val viewer = FileOpener.inlineViewer(file.name) ?: return
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        file.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.restore_close))
                    }
                }
                when (viewer) {
                    InlineViewer.Text -> TextViewer(file)
                    InlineViewer.Html -> HtmlViewer(file)
                    InlineViewer.Pdf -> PdfViewer(file)
                }
            }
        }
    }
}

@Composable
private fun TextViewer(file: File) {
    val text by produceState<String?>(null, file) {
        value = withContext(Dispatchers.IO) { runCatching { readLimited(file) }.getOrNull() }
    }
    val content = text
    if (content == null) {
        ShimmerList(rows = 6, avatar = false)
    } else {
        SelectionContainer {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            ) {
                Text(
                    content,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
        }
    }
}

private fun readLimited(file: File): String {
    val builder = StringBuilder()
    file.bufferedReader().use { reader ->
        val buffer = CharArray(8192)
        while (builder.length < MAX_TEXT_CHARS) {
            val read = reader.read(buffer)
            if (read < 0) break
            builder.append(buffer, 0, minOf(read, MAX_TEXT_CHARS - builder.length))
        }
    }
    return builder.toString()
}

@Composable
private fun HtmlViewer(file: File) {
    val html by produceState<String?>(null, file) {
        value = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrNull() }
    }
    val content = html
    if (content == null) {
        ShimmerList(rows = 6, avatar = false)
    } else {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    setBackgroundColor(Color.TRANSPARENT)
                }
            },
            update = { it.loadDataWithBaseURL(null, content, "text/html", "UTF-8", null) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PdfViewer(file: File) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx().toInt() }
        val source = remember(file, widthPx) { PdfPageSource(file) }
        if (source.pageCount == 0) {
            Text(
                stringResource(R.string.files_cannot_open),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.error,
            )
            return@BoxWithConstraints
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(8.dp),
        ) {
            items(count = source.pageCount) { index ->
                val page by produceState<Bitmap?>(null, index) {
                    value = source.render(index, widthPx)
                }
                val bitmap = page
                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth,
                    )
                } else {
                    ShimmerBox(Modifier.fillMaxWidth().height(320.dp))
                }
            }
        }
    }
}

/**
 * Renders PDF pages on demand. Each render opens its own [PdfRenderer] so a page
 * can never race with the dialog being closed.
 */
private class PdfPageSource(file: File) {

    private val file = file
    private val mutex = Mutex()
    private val cache = object : LruCache<Int, Bitmap>(MAX_CACHED_PDF_PAGES) {}

    val pageCount: Int = runCatching {
        ParcelFileDescriptor.open(this.file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { it.pageCount }
        }
    }.getOrDefault(0)

    suspend fun render(index: Int, maxWidth: Int): Bitmap? = mutex.withLock {
        cache.get(index)?.let { return it }
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        val page = renderer.openPage(index)
                        try {
                            val ratio = page.height.toFloat() / page.width.toFloat()
                            val width = minOf(maxWidth, page.width).coerceAtLeast(1)
                            val height = (width * ratio).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            cache.put(index, bitmap)
                            bitmap
                        } finally {
                            page.close()
                        }
                    }
                }
            }.getOrNull()
        }
    }
}
