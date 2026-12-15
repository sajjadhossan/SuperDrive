package com.sajjadhossan.superdrive.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.SubcomposeAsyncImage
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.BackupEngine
import com.sajjadhossan.superdrive.backup.BackupState
import com.sajjadhossan.superdrive.backup.DriveRepository
import com.sajjadhossan.superdrive.backup.IndexedFile
import com.sajjadhossan.superdrive.backup.UploadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class BackupTreeNode(
    val name: String,
    val path: String,
    val directories: List<BackupTreeNode>,
    val files: List<IndexedFile>,
) {
    val totalFiles: Int = files.size + directories.sumOf { it.totalFiles }
}

data class BackupTreeUiState(
    val loading: Boolean = true,
    val roots: List<BackupTreeNode> = emptyList(),
    val downloading: IndexedFile? = null,
    val progress: Float = 0f,
    val error: String? = null,
)

class BackupTreeViewModel(
    private val repository: DriveRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupTreeUiState())
    val uiState: StateFlow<BackupTreeUiState> = _uiState

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { buildTree(repository.allIndexedFiles()) }
            }
            _uiState.update { state ->
                result.fold(
                    onSuccess = { tree -> state.copy(loading = false, roots = tree) },
                    onFailure = { error -> state.copy(loading = false, error = error.message) },
                )
            }
        }
    }

    fun open(entry: IndexedFile, onOpened: (File) -> Unit) {
        if (_uiState.value.downloading != null) return
        val local = File(entry.folder, entry.relativePath)
        if (local.isFile) {
            onOpened(local)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(downloading = entry, progress = 0f, error = null) }
            val result = repository.downloadFile(entry.folder, entry) { downloaded, total ->
                if (total > 0) _uiState.update { it.copy(progress = downloaded.toFloat() / total) }
            }
            _uiState.update { it.copy(downloading = null) }
            result.fold(
                onSuccess = { path -> onOpened(File(path)) },
                onFailure = { error -> _uiState.update { it.copy(error = error.message) } },
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun buildTree(entries: List<IndexedFile>): List<BackupTreeNode> {
        class MutableNode(val name: String, val path: String) {
            val directories = linkedMapOf<String, MutableNode>()
            val files = mutableListOf<IndexedFile>()
        }

        val roots = linkedMapOf<String, MutableNode>()
        for (entry in entries) {
            var node = roots.getOrPut(entry.folder) {
                MutableNode(File(entry.folder).name.ifEmpty { entry.folder }, entry.folder)
            }
            val segments = entry.relativePath.split('/', '\\').filter { it.isNotEmpty() }
            for (segment in segments.dropLast(1)) {
                val parentPath = node.path
                node = node.directories.getOrPut(segment) {
                    MutableNode(segment, "$parentPath/$segment")
                }
            }
            node.files += entry
        }

        fun freeze(node: MutableNode): BackupTreeNode = BackupTreeNode(
            name = node.name,
            path = node.path,
            directories = node.directories.values.map(::freeze).sortedBy { it.name.lowercase() },
            files = node.files.sortedByDescending { it.modifiedAt },
        )

        return roots.values.map(::freeze).sortedBy { it.name.lowercase() }
    }

    companion object {
        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                BackupTreeViewModel(DriveRepository(context.applicationContext, auth))
            }
        }
    }
}

@Composable
fun BackupTreeSection(auth: TelegramAuth, snackbarHostState: SnackbarHostState) {
    val context = LocalContext.current
    val viewModel: BackupTreeViewModel = viewModel(
        factory = BackupTreeViewModel.factory(context, auth),
    )
    val state by viewModel.uiState.collectAsState()
    val backupState by BackupEngine.state.collectAsState()
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var viewerFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) { viewModel.refresh() }

    LaunchedEffect(state.error) {
        val message = state.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearError()
    }

    LaunchedEffect(backupState) {
        if (backupState is BackupState.Finished || backupState is BackupState.Failed) {
            viewModel.refresh()
        }
    }

    val open: (IndexedFile) -> Unit = { entry ->
        viewModel.open(entry) { file ->
            if (!FileOpener.launch(context, file) && FileOpener.inlineViewer(file.name) != null) {
                viewerFile = file
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        when (val running = backupState) {
            is BackupState.Scanning, is BackupState.Uploading -> ElevatedCard(shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        stringResource(R.string.upload_notification_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (running is BackupState.Uploading) {
                        Text(
                            running.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LinearProgressIndicator(
                            progress = {
                                if (running.fileSize > 0) running.uploadedBytes.toFloat() / running.fileSize else 0f
                            },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        )
                        Text(
                            "${running.doneFiles}/${running.totalFiles}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        )
                    }
                    TextButton(
                        onClick = {
                            UploadService.stop(context)
                            BackupEngine.cancel()
                        },
                    ) {
                        Text(stringResource(R.string.backup_stop))
                    }
                }
            }
            is BackupState.Failed -> Text(
                running.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
            else -> Unit
        }
        when {
            state.loading -> ShimmerList(rows = 4, avatar = false)
            state.roots.isEmpty() -> EmptyState(
                R.drawable.ic_cloud_upload,
                stringResource(R.string.files_backup_empty),
            )
            else -> state.roots.forEach { root ->
                BackupNodeRow(
                    node = root,
                    expanded = expanded,
                    onToggle = { path ->
                        expanded = if (path in expanded) expanded - path else expanded + path
                    },
                    onOpen = open,
                    downloadingKey = state.downloading?.let { "${it.folder}|${it.relativePath}" },
                )
            }
        }
        state.downloading?.let { entry ->
            Spacer(Modifier.height(8.dp))
            Text(
                File(entry.relativePath).name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
        }
    }

    viewerFile?.let { file -> FileViewerDialog(file) { viewerFile = null } }
}

@Composable
private fun BackupNodeRow(
    node: BackupTreeNode,
    depth: Int = 0,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
    onOpen: (IndexedFile) -> Unit,
    downloadingKey: String?,
) {
    val isExpanded = node.path in expanded
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().padding(start = (depth * 10).dp, bottom = 6.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggle(node.path) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(if (isExpanded) R.drawable.ic_folder_open else R.drawable.ic_folder),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    node.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.files_count, node.totalFiles),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isExpanded) {
                node.directories.forEach { child ->
                    BackupNodeRow(
                        node = child,
                        depth = depth + 1,
                        expanded = expanded,
                        onToggle = onToggle,
                        onOpen = onOpen,
                        downloadingKey = downloadingKey,
                    )
                }
                node.files.forEach { entry ->
                    BackupFileRow(
                        entry = entry,
                        downloading = downloadingKey == "${entry.folder}|${entry.relativePath}",
                        onClick = { onOpen(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupFileRow(entry: IndexedFile, downloading: Boolean, onClick: () -> Unit) {
    val localFile = remember(entry.folder, entry.relativePath) {
        File(entry.folder, entry.relativePath).takeIf { it.isFile }
    }
    val mime = remember(entry.relativePath) { FileOpener.mimeOf(entry.relativePath) }
    val videoFrame = if (mime.startsWith("video/")) rememberMediaThumbnail(localFile, maxSize = 96) else null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when {
                videoFrame != null -> Image(
                    bitmap = videoFrame,
                    contentDescription = entry.relativePath,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                mime.startsWith("image/") && localFile != null -> SubcomposeAsyncImage(
                    model = localFile,
                    contentDescription = entry.relativePath,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Icon(
                    painterResource(iconFor(mime)),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                File(entry.relativePath).name,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                formatTreeSize(entry.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (downloading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
            )
        }
    }
}

private fun iconFor(mime: String): Int = when {
    mime.startsWith("image/") -> R.drawable.ic_image
    mime.startsWith("video/") -> R.drawable.ic_movie
    mime.startsWith("audio/") -> R.drawable.ic_music
    mime == "application/pdf" -> R.drawable.ic_pdf
    mime == "application/zip" || mime.contains("rar") || mime.contains("7z") -> R.drawable.ic_zip
    mime == "application/vnd.android.package-archive" -> R.drawable.ic_android
    mime.startsWith("text/") -> R.drawable.ic_description
    else -> R.drawable.ic_file
}

private fun formatTreeSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    if (unit < 0) unit = 0
    return String.format(Locale.US, "%.1f %s", value, units[unit])
}
