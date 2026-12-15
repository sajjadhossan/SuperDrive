package com.sajjadhossan.superdrive.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.IndexedFile
import java.io.File
import java.util.Locale

enum class MediaKind(val labelRes: Int, val iconRes: Int) {
    Photo(R.string.gallery_photos, R.drawable.ic_image),
    Video(R.string.gallery_videos, R.drawable.ic_movie),
    Audio(R.string.gallery_audio, R.drawable.ic_music),
    Document(R.string.gallery_docs, R.drawable.ic_file),
}

private val IMAGE_EXTENSIONS = Regex(".*\\.(jpg|jpeg|png|webp|gif|heic|heif|bmp)$")
private val VIDEO_EXTENSIONS = Regex(".*\\.(mp4|mkv|webm|3gp|mov|avi)$")
private val AUDIO_EXTENSIONS = Regex(".*\\.(mp3|m4a|aac|ogg|opus|wav|flac)$")

private fun IndexedFile.kind(): MediaKind {
    val name = relativePath.lowercase(Locale.US)
    val type = mime.lowercase(Locale.US)
    return when {
        type.startsWith("image/") || name.matches(IMAGE_EXTENSIONS) -> MediaKind.Photo
        type.startsWith("video/") || name.matches(VIDEO_EXTENSIONS) -> MediaKind.Video
        type.startsWith("audio/") || name.matches(AUDIO_EXTENSIONS) -> MediaKind.Audio
        else -> MediaKind.Document
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.US, "%.1f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun GallerySection(
    auth: TelegramAuth,
    snackbarHostState: SnackbarHostState,
    initialFilter: MediaKind? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val viewModel: GalleryViewModel = viewModel(factory = GalleryViewModel.factory(context, auth))
    val state by viewModel.uiState.collectAsState()
    var filter by remember(initialFilter) { mutableStateOf(initialFilter) }
    var viewerPath by remember { mutableStateOf<String?>(null) }
    var viewerFile by remember { mutableStateOf<File?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    var columns by rememberSaveable { mutableIntStateOf(3) }
    var renameTarget by remember { mutableStateOf<IndexedFile?>(null) }
    var deleteTarget by remember { mutableStateOf<IndexedFile?>(null) }

    val filtered = remember(state.items, filter) {
        state.items
            .filter { filter == null || it.kind() == filter }
            .sortedByDescending { it.modifiedAt }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.folder } }

    LaunchedEffect(state.openedPath) {
        val path = state.openedPath ?: return@LaunchedEffect
        val entry = state.items.firstOrNull {
            File(it.folder, it.relativePath).absolutePath == path
        } ?: return@LaunchedEffect
        when (entry.kind()) {
            MediaKind.Photo -> viewerPath = path
            else -> {
                val file = File(path)
                if (!FileOpener.launch(context, file)) {
                    if (FileOpener.inlineViewer(file.name) != null) viewerFile = file
                    else openError = context.getString(R.string.gallery_no_app)
                }
            }
        }
    }

    LaunchedEffect(state.error, openError) {
        val message = state.error ?: openError ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = if (state.error != null) context.getString(R.string.retry) else null,
            withDismissAction = true,
        )
        if (state.error != null) {
            viewModel.clearError()
            if (result == SnackbarResult.ActionPerformed) viewModel.refresh()
        } else {
            openError = null
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.gallery_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.gallery_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filter == null,
                onClick = { filter = null },
                label = { Text(stringResource(R.string.gallery_all)) },
            )
            listOf(MediaKind.Photo, MediaKind.Video, MediaKind.Audio, MediaKind.Document).forEach { kind ->
                FilterChip(
                    selected = filter == kind,
                    onClick = { filter = kind },
                    label = { Text(stringResource(kind.labelRes)) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.gallery_view),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            listOf(1, 2, 3).forEach { count ->
                FilterChip(
                    selected = columns == count,
                    onClick = { columns = count },
                    label = { Text("$count") },
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val contentKey = when {
            state.loading -> 0
            filtered.isEmpty() -> 1
            else -> 2
        }
        Crossfade(targetState = contentKey, label = "gallery-content") { content ->
            when (content) {
                0 -> ShimmerGrid()
                1 -> EmptyState(
                    iconRes = R.drawable.ic_photo_library,
                    message = stringResource(R.string.gallery_empty),
                )
                else -> PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        grouped.forEach { (folder, entries) ->
                            item(span = { GridItemSpan(maxLineSpan) }, key = "folder:$folder") {
                                androidx.compose.material3.ElevatedCard(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_folder),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                File(folder).name.ifEmpty { folder },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                stringResource(R.string.gallery_folder_items, entries.size),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            items(entries, key = { "${it.folder}|${it.relativePath}|${it.modifiedAt}" }) { entry ->
                                MediaCell(
                                    entry = entry,
                                    columns = columns,
                                    onClick = { viewModel.downloadAndOpen(entry) },
                                    onRename = { renameTarget = entry },
                                    onDelete = { deleteTarget = entry },
                                )
                            }
                        }
                    }
                }
            }
        }
        state.downloading?.let { entry ->
            Spacer(Modifier.height(12.dp))
            Text(
                File(entry.relativePath).name,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val downloadProgress by animateFloatAsState(state.progress, label = "download-progress")
            LinearProgressIndicator(
                progress = { downloadProgress },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    renameTarget?.let { entry ->
        var name by remember(entry) { mutableStateOf(File(entry.relativePath).name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.gallery_rename)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.gallery_rename_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.rename(entry, name.trim())
                        renameTarget = null
                    },
                    enabled = name.isNotBlank() && name.trim() != File(entry.relativePath).name,
                ) { Text(stringResource(R.string.gallery_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.gallery_cancel))
                }
            },
        )
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.gallery_delete)) },
            text = {
                Text(stringResource(R.string.gallery_delete_confirm, File(entry.relativePath).name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.delete(entry)
                        deleteTarget = null
                    },
                ) {
                    Text(
                        stringResource(R.string.gallery_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.gallery_cancel))
                }
            },
        )
    }

    viewerPath?.let { startIndex ->
        Dialog(
            onDismissRequest = { viewerPath = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val photos = filtered.filter { it.kind() == MediaKind.Photo }
            val initialIndex = photos.indexOfFirst {
                File(it.folder, it.relativePath).absolutePath == startIndex
            }
            if (photos.isEmpty() || initialIndex < 0) return@Dialog
            val pagerState = rememberPagerState(
                initialPage = initialIndex,
                pageCount = { photos.size },
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { File(photos[it].folder, photos[it].relativePath).absolutePath },
            ) { page ->
                val path = File(photos[page].folder, photos[page].relativePath).absolutePath
                var scale by remember(path) { mutableStateOf(1f) }
                var offsetX by remember(path) { mutableStateOf(0f) }
                var offsetY by remember(path) { mutableStateOf(0f) }
                Box(
                    modifier = Modifier.fillMaxSize().clickable { viewerPath = null },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = File(path),
                        contentDescription = File(path).name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY,
                            )
                            .transformable(
                                state = rememberTransformableState { zoomChange, panChange, _ ->
                                    val newScale = (scale * zoomChange).coerceIn(1f, 6f)
                                    if (newScale > 1f) {
                                        scale = newScale
                                        offsetX += panChange.x
                                        offsetY += panChange.y
                                    } else {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                },
                                canPan = { scale > 1f },
                            )
                            .pointerInput(path) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1f) {
                                            scale = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        } else {
                                            scale = 3f
                                        }
                                    },
                                )
                            },
                    )
                }
            }
        }
    }

    viewerFile?.let { file ->
        FileViewerDialog(file) { viewerFile = null }
    }
}

@Composable
private fun MediaCell(
    entry: IndexedFile,
    columns: Int,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val fileName = File(entry.relativePath).name
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val previewHeight = when (columns) {
        1 -> 180.dp
        2 -> 120.dp
        else -> 84.dp
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(previewHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            val kind = entry.kind()
            val localFile = remember(entry.folder, entry.relativePath) {
                File(entry.folder, entry.relativePath).takeIf { it.isFile }
            }
            val videoFrame =
                if (kind == MediaKind.Video) rememberMediaThumbnail(localFile) else null
            val preview: Any? = entry.thumbnail ?: videoFrame ?: localFile?.takeIf { kind == MediaKind.Photo }
            val request = remember(preview) {
                preview?.let { ImageRequest.Builder(context).data(it).crossfade(true).build() }
            }
            if (request != null) {
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                    error = {
                        Icon(
                            painterResource(entry.kind().iconRes),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                    },
                )
            } else {
                Icon(
                    painterResource(entry.kind().iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Icon(
                    painterResource(entry.kind().iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp),
                )
            }
            var menuOpen by remember { mutableStateOf(false) }
            Box(Modifier.align(Alignment.TopEnd).padding(2.dp)) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_rename)) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_delete)) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            File(entry.relativePath).name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            formatSize(entry.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
