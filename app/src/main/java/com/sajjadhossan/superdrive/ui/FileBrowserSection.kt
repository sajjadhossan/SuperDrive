package com.sajjadhossan.superdrive.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun FileBrowserSection(viewModel: FileBrowserViewModel = viewModel(factory = FileBrowserViewModel.factory(LocalContext.current))) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var openError by remember { mutableStateOf<String?>(null) }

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
        }
        Spacer(Modifier.height(8.dp))

        when {
            state.loading -> ShimmerList(rows = 5, avatar = false)
            state.entries.isEmpty() -> Text(
                stringResource(R.string.files_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> BoxWithConstraints {
                if (maxWidth >= 600.dp) {
                    Row {
                        Column(Modifier.width(260.dp)) {
                            state.entries.filter { it.isDirectory }.forEach { entry ->
                                FileRow(
                                    entry = entry,
                                    onClick = { viewModel.open(entry.file.absolutePath) },
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            state.entries.filterNot { it.isDirectory }.forEach { entry ->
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

        openError?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
            Text(if (entry.isDirectory) "📁" else iconFor(entry.file.name))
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
                    DateFormat.getDateInstance(DateFormat.SHORT).format(Date(entry.modifiedAt))
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun iconFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg", "png", "webp", "gif", "heic", "bmp" -> "🖼️"
    "mp4", "mkv", "webm", "3gp", "mov", "avi" -> "🎬"
    "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac" -> "🎵"
    "pdf" -> "📕"
    "zip", "rar", "7z", "tar", "gz" -> "🗜️"
    "apk" -> "🤖"
    "txt", "md", "json", "xml", "csv", "log" -> "📄"
    else -> "📄"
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
