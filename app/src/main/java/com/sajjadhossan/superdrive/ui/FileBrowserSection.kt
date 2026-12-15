package com.sajjadhossan.superdrive.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun FileBrowserSection(
    auth: TelegramAuth,
    snackbarHostState: SnackbarHostState,
    viewModel: FileBrowserViewModel = viewModel(factory = FileBrowserViewModel.factory(LocalContext.current, auth)),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var openError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openError) {
        val message = openError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message, withDismissAction = true)
        openError = null
    }

    BackHandler(enabled = state.canGoUp) { viewModel.goUp() }

    Column(Modifier.fillMaxWidth()) {
        if (!state.storageGranted) {
            ElevatedCard(shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.storage_permission_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.storage_permission_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.Button(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${context.packageName}"),
                            )
                            val launched = runCatching { context.startActivity(intent) }.isSuccess
                            if (!launched) {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.storage_permission_grant)) }
                }
            }
            return@Column
        }

        state.stats?.let { stats ->
            val statsProgress by animateFloatAsState(stats.percent / 100f, label = "stats-progress")
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.files_stats_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${stats.percent}%",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { statsProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(
                            R.string.files_stats_detail,
                            stats.backedUpFiles,
                            stats.totalFiles,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Text(
            stringResource(R.string.files_device_gallery),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.files_device_gallery_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        val filteredMedia = remember(state.media, state.mediaFilter) {
            state.mediaFilter?.let { kind -> state.media.filter { it.kind == kind } } ?: state.media
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = state.mediaFilter == null,
                onClick = { viewModel.setMediaFilter(null) },
                label = { Text(stringResource(R.string.gallery_all)) },
            )
            MediaKind.entries.forEach { kind ->
                FilterChip(
                    selected = state.mediaFilter == kind,
                    onClick = { viewModel.setMediaFilter(kind) },
                    label = { Text(stringResource(kind.labelRes)) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            state.mediaLoading -> ShimmerGrid(cells = 6)
            filteredMedia.isEmpty() -> EmptyState(
                iconRes = R.drawable.ic_photo_library,
                message = stringResource(R.string.files_device_gallery_empty),
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 96.dp),
                modifier = Modifier.fillMaxWidth().height(280.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filteredMedia, key = { it.file.absolutePath }) { media ->
                    DeviceMediaCell(media = media) {
                        openError = openFile(context, media.file)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = viewModel::goUp, enabled = state.canGoUp) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.cd_up))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    File(state.currentPath).name.ifEmpty { state.currentPath },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    state.currentPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = viewModel::toggleHidden) {
                Text(
                    if (state.showHidden) stringResource(R.string.files_hide_hidden)
                    else stringResource(R.string.files_show_hidden),
                )
            }
            IconButton(onClick = viewModel::refresh) {
                Icon(
                    painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.cd_refresh),
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        val directories = remember(state.entries) { state.entries.filter { it.isDirectory } }
        val files = remember(state.entries) { state.entries.filterNot { it.isDirectory } }

        when {
            state.loading -> ShimmerList(rows = 5, avatar = false)
            state.entries.isEmpty() -> EmptyState(
                iconRes = R.drawable.ic_folder_open,
                message = stringResource(R.string.files_empty),
            )
            else -> BoxWithConstraints {
                if (maxWidth >= 600.dp) {
                    Row {
                        Column(Modifier.width(260.dp)) {
                            directories.forEach { entry ->
                                FileRow(
                                    entry = entry,
                                    onClick = { viewModel.open(entry.file.absolutePath) },
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            files.forEach { entry ->
                                FileRow(
                                    entry = entry,
                                    onClick = { openError = openFile(context, entry.file) },
                                )
                            }
                        }
                    }
                } else {
                    Column {
                        state.entries.forEach { entry ->
                            FileRow(
                                entry = entry,
                                onClick = {
                                    if (entry.isDirectory) {
                                        viewModel.open(entry.file.absolutePath)
                                    } else {
                                        openError = openFile(context, entry.file)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        state.error?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = viewModel::clearError) { Text(stringResource(R.string.restore_close)) }
        }
    }
}

private fun openFile(context: android.content.Context, file: File): String? = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val mime = context.contentResolver.getType(uri) ?: guessMime(file.name)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, null))
    null
} catch (_: ActivityNotFoundException) {
    context.getString(R.string.gallery_no_app)
} catch (_: IllegalArgumentException) {
    context.getString(R.string.files_cannot_open)
}

private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "mp4" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    "mp3" -> "audio/mpeg"
    "m4a" -> "audio/mp4"
    "wav" -> "audio/wav"
    "pdf" -> "application/pdf"
    "apk" -> "application/vnd.android.package-archive"
    "zip" -> "application/zip"
    "txt" -> "text/plain"
    "json" -> "application/json"
    else -> "*/*"
}

@Composable
private fun FileRow(entry: BrowserEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(if (entry.isDirectory) R.drawable.ic_folder else iconFor(entry.file.name)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.file.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = if (entry.isDirectory) {
                stringResource(R.string.files_folder)
            } else {
                formatSize(entry.size) + " · " +
                    shortDate.format(Date(entry.modifiedAt))
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DeviceMediaCell(media: DeviceMedia, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        if (media.kind == MediaKind.Photo) {
            SubcomposeAsyncImage(
                model = media.file,
                contentDescription = media.file.name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(96.dp),
                loading = { ShimmerBox(Modifier.fillMaxWidth().height(96.dp)) },
                error = { MediaKindFallback(media.kind) },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(media.kind.iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    media.file.name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        ) {
            Icon(
                painter = painterResource(
                    if (media.backedUp) R.drawable.ic_check_circle else R.drawable.ic_unchecked,
                ),
                contentDescription = stringResource(
                    if (media.backedUp) R.string.cd_backed_up else R.string.cd_not_backed_up,
                ),
                tint = if (media.backedUp) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun MediaKindFallback(kind: MediaKind) {
    Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(kind.iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
    }
}

private fun iconFor(name: String): Int = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg", "png", "webp", "gif", "heic", "bmp" -> R.drawable.ic_image
    "mp4", "mkv", "webm", "3gp", "mov", "avi" -> R.drawable.ic_movie
    "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac" -> R.drawable.ic_music
    "pdf" -> R.drawable.ic_pdf
    "zip", "rar", "7z", "tar", "gz" -> R.drawable.ic_zip
    "apk" -> R.drawable.ic_android
    else -> R.drawable.ic_file
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return String.format(java.util.Locale.US, "%.1f %s", value, units[unit])
}

private val shortDate: DateFormat = DateFormat.getDateInstance(DateFormat.SHORT)
