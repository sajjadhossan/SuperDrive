package com.sajjadhossan.superdrive.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileBrowserSection(
    auth: TelegramAuth,
    snackbarHostState: SnackbarHostState,
    viewModel: FileBrowserViewModel = viewModel(factory = FileBrowserViewModel.factory(LocalContext.current, auth)),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var openError by remember { mutableStateOf<String?>(null) }
    var viewerFile by remember { mutableStateOf<File?>(null) }

    val openEntry: (File) -> Unit = { file ->
        if (!FileOpener.launch(context, file)) {
            if (FileOpener.inlineViewer(file.name) != null) viewerFile = file
            else openError = context.getString(R.string.gallery_no_app)
        }
    }

    LaunchedEffect(openError) {
        val message = openError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message, withDismissAction = true)
        openError = null
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message, withDismissAction = true)
        viewModel.clearMessage()
    }

    BackHandler(enabled = state.canGoUp) { viewModel.goUp() }

    Column(Modifier.fillMaxWidth()) {
        var tab by rememberSaveable { mutableIntStateOf(0) }
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(stringResource(R.string.files_phone_tab)) },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(stringResource(R.string.files_backup_tab)) },
            )
        }
        if (tab == 1) {
            BackupTreeSection(auth = auth, snackbarHostState = snackbarHostState)
            return@Column
        }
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
                        openEntry(media.file)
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
        var renameTarget by remember { mutableStateOf<File?>(null) }
        var deleteTarget by remember { mutableStateOf<File?>(null) }

        when {
            state.loading -> ShimmerList(rows = 5, avatar = false)
            state.entries.isEmpty() -> EmptyState(
                iconRes = R.drawable.ic_folder_open,
                message = stringResource(R.string.files_empty),
            )
            else -> BoxWithConstraints {
                val columns = if (maxWidth >= 600.dp) 4 else 2
                val gap = 10.dp
                val cardWidth = (maxWidth - gap * (columns - 1)) / columns
                Column {
                    if (directories.isNotEmpty()) {
                        Text(
                            stringResource(R.string.files_folders),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            verticalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            directories.forEach { entry ->
                                FolderCard(
                                    entry = entry,
                                    stats = state.folderStats[entry.file.absolutePath],
                                    autoEnabled = entry.file.absolutePath in state.autoFolders,
                                    deleteEnabled = entry.file.absolutePath in state.deleteFolders,
                                    modifier = Modifier.width(cardWidth),
                                    onClick = { viewModel.open(entry.file.absolutePath) },
                                    onToggleAuto = { viewModel.toggleAutoFolder(entry.file.absolutePath) },
                                    onToggleDelete = { viewModel.toggleDeleteFolder(entry.file.absolutePath) },
                                    onRename = { renameTarget = entry.file },
                                    onDelete = { deleteTarget = entry.file },
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    if (files.isNotEmpty()) {
                        Text(
                            stringResource(R.string.files_files),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            verticalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            files.forEach { entry ->
                                FileCard(
                                    entry = entry,
                                    modifier = Modifier.width(cardWidth),
                                    onClick = { openEntry(entry.file) },
                                    onRename = { renameTarget = entry.file },
                                    onDelete = { deleteTarget = entry.file },
                                )
                            }
                        }
                    }
                }
            }
        }

        renameTarget?.let { target ->
            RenameDialog(
                target = target,
                onDismiss = { renameTarget = null },
                onConfirm = { newName ->
                    renameTarget = null
                    viewModel.rename(target, newName)
                },
            )
        }

        deleteTarget?.let { target ->
            DeleteDialog(
                target = target,
                onDismiss = { deleteTarget = null },
                onConfirm = {
                    deleteTarget = null
                    viewModel.delete(target)
                },
            )
        }

        state.error?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = viewModel::clearError) { Text(stringResource(R.string.restore_close)) }
        }
    }

    viewerFile?.let { file ->
        FileViewerDialog(file) { viewerFile = null }
    }
}

@Composable
private fun FolderCard(
    entry: BrowserEntry,
    stats: BackupStats?,
    autoEnabled: Boolean,
    deleteEnabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onToggleAuto: () -> Unit,
    onToggleDelete: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    ElevatedCard(modifier = modifier, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_folder),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                EntryMenu(
                    autoEnabled = autoEnabled,
                    deleteEnabled = deleteEnabled,
                    showBackupOptions = true,
                    onToggleAuto = onToggleAuto,
                    onToggleDelete = onToggleDelete,
                    onRename = onRename,
                    onDelete = onDelete,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                entry.file.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onClick),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.files_count, stats?.totalFiles ?: 0),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            val percent = stats?.percent ?: 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "$percent%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (autoEnabled || deleteEnabled) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (autoEnabled) StatusPill(stringResource(R.string.backup_auto))
                    if (deleteEnabled) StatusPill(stringResource(R.string.backup_delete))
                }
            }
        }
    }
}

@Composable
private fun FileCard(
    entry: BrowserEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    ElevatedCard(modifier = modifier, shape = RoundedCornerShape(18.dp)) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onClick),
            ) {
                FileThumbnail(file = entry.file)
                Box(Modifier.align(Alignment.TopEnd)) {
                    EntryMenu(
                        autoEnabled = false,
                        deleteEnabled = false,
                        showBackupOptions = false,
                        onToggleAuto = {},
                        onToggleDelete = {},
                        onRename = onRename,
                        onDelete = onDelete,
                    )
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    entry.file.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    formatSize(entry.size) + " · " + shortDate.format(Date(entry.modifiedAt)),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FileThumbnail(file: File) {
    val ext = file.extension.lowercase()
    val videoThumbnail = if (ext in VIDEO_EXTENSIONS) rememberMediaThumbnail(file) else null
    val pdfThumbnail = if (ext == "pdf") rememberPdfThumbnail(file) else null
    val textPreview = if (ext in TEXT_EXTENSIONS) rememberTextPreview(file) else null
    when {
        ext in IMAGE_EXTENSIONS -> SubcomposeAsyncImage(
            model = file,
            contentDescription = file.name,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { ShimmerBox(Modifier.fillMaxSize()) },
            error = { ExtensionTile(file) },
        )
        videoThumbnail != null -> Image(
            bitmap = videoThumbnail,
            contentDescription = file.name,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        pdfThumbnail != null -> Image(
            bitmap = pdfThumbnail,
            contentDescription = file.name,
            contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
            modifier = Modifier.fillMaxSize(),
        )
        textPreview != null -> Text(
            textPreview,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize().padding(8.dp),
            overflow = TextOverflow.Clip,
        )
        else -> ExtensionTile(file)
    }
}

@Composable
private fun ExtensionTile(file: File) {
    val ext = file.extension.uppercase().ifEmpty { "FILE" }
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconFor(file.name)),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            ext,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryMenu(
    autoEnabled: Boolean,
    deleteEnabled: Boolean,
    showBackupOptions: Boolean,
    onToggleAuto: () -> Unit,
    onToggleDelete: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.cd_more),
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (showBackupOptions) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.backup_auto) + if (autoEnabled) " ✓" else "") },
                    onClick = {
                        onToggleAuto()
                        expanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.backup_delete) + if (deleteEnabled) " ✓" else "") },
                    onClick = {
                        onToggleDelete()
                        expanded = false
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.gallery_rename)) },
                onClick = {
                    onRename()
                    expanded = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (showBackupOptions) R.string.files_delete_folder else R.string.files_delete_file)) },
                onClick = {
                    onDelete()
                    expanded = false
                },
            )
        }
    }
}

@Composable
private fun StatusPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun RenameDialog(target: File, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember(target) { mutableStateOf(target.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.gallery_rename_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank() && name.trim() != target.name,
            ) { Text(stringResource(R.string.gallery_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun DeleteDialog(target: File, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_delete)) },
        text = {
            Text(
                if (target.isDirectory) {
                    stringResource(R.string.files_delete_folder_warning, target.name)
                } else {
                    stringResource(R.string.files_delete_file_warning, target.name)
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.gallery_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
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
        val videoThumbnail =
            if (media.kind == MediaKind.Video) rememberMediaThumbnail(media.file) else null
        when {
            media.kind == MediaKind.Photo -> SubcomposeAsyncImage(
                model = media.file,
                contentDescription = media.file.name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(96.dp),
                loading = { ShimmerBox(Modifier.fillMaxWidth().height(96.dp)) },
                error = { MediaKindFallback(media.kind) },
            )
            videoThumbnail != null -> Image(
                bitmap = videoThumbnail,
                contentDescription = media.file.name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(96.dp),
            )
            else -> Column(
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

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v")
private val TEXT_EXTENSIONS =
    setOf("html", "htm", "json", "xml", "txt", "md", "csv", "tsv", "log", "ini", "yml", "yaml")
