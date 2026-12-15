package com.sajjadhossan.superdrive.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.BackupState
import com.sajjadhossan.superdrive.backup.DriveViewModel
import java.io.File

@Composable
fun BackupSection(auth: TelegramAuth) {
    val context = LocalContext.current
    val viewModel: DriveViewModel = viewModel(
        factory = DriveViewModel.factory(context.applicationContext, auth),
    )
    val state by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val view = LocalView.current
    DisposableEffect(state.isRunning) {
        view.keepScreenOn = state.isRunning
        onDispose { view.keepScreenOn = false }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.refresh() }

    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.backup_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(12.dp))
        if (!state.storageGranted) {
            StoragePermissionCard(
                onGrant = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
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
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            ),
                        )
                    }
                },
            )
        } else {
            FolderList(
                folders = state.folders,
                autoFolders = state.autoFolders,
                deleteFolders = state.deleteFolders,
                enabled = !state.isRunning,
                isPreset = viewModel::isPreset,
                onBackup = viewModel::startBackup,
                onRemove = viewModel::removeFolder,
                onToggleAuto = viewModel::toggleAutoFolder,
                onToggleDelete = viewModel::toggleDeleteFolder,
                onAdd = viewModel::addFolder,
            )
            Spacer(Modifier.height(12.dp))
            BackupStatus(state.backup, onStop = viewModel::cancelBackup)
        }
    }
}

@Composable
private fun StoragePermissionCard(onGrant: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.storage_permission_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.storage_permission_body),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onGrant, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.storage_permission_grant))
            }
        }
    }
}

@Composable
private fun FolderList(
    folders: List<String>,
    autoFolders: Set<String>,
    deleteFolders: Set<String>,
    enabled: Boolean,
    isPreset: (String) -> Boolean,
    onBackup: (String) -> Unit,
    onRemove: (String) -> Unit,
    onToggleAuto: (String) -> Unit,
    onToggleDelete: (String) -> Unit,
    onAdd: (String) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        folders.forEach { folder ->
            FolderRow(
                path = folder,
                enabled = enabled,
                removable = !isPreset(folder),
                autoEnabled = autoFolders.contains(folder),
                deleteEnabled = deleteFolders.contains(folder),
                onBackup = { onBackup(folder) },
                onRemove = { onRemove(folder) },
                onToggleAuto = { onToggleAuto(folder) },
                onToggleDelete = { onToggleDelete(folder) },
            )
        }
        if (folders.isEmpty()) {
            Text(
                stringResource(R.string.backup_no_folders),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = { showDialog = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.backup_add_folder))
        }
    }
    if (showDialog) {
        AddFolderDialog(
            onDismiss = { showDialog = false },
            onAdd = {
                onAdd(it)
                showDialog = false
            },
        )
    }
}

@Composable
private fun FolderRow(
    path: String,
    enabled: Boolean,
    removable: Boolean,
    autoEnabled: Boolean,
    deleteEnabled: Boolean,
    onBackup: () -> Unit,
    onRemove: () -> Unit,
    onToggleAuto: () -> Unit,
    onToggleDelete: () -> Unit,
) {
    val name = remember(path) { File(path).name }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    path,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FolderChip(
                        label = stringResource(R.string.backup_auto),
                        checked = autoEnabled,
                        enabled = enabled,
                        onClick = onToggleAuto,
                    )
                    FolderChip(
                        label = stringResource(R.string.backup_delete),
                        checked = deleteEnabled,
                        enabled = enabled,
                        onClick = onToggleDelete,
                    )
                }
            }
            IconButton(onClick = onBackup, enabled = enabled) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.backup_start),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            if (removable) {
                IconButton(onClick = onRemove, enabled = enabled) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.backup_delete_folder),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderChip(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = checked,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
    )
}

@Composable
private fun AddFolderDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var path by remember { mutableStateOf("") }
    val isValid = remember(path) { path.trim().let { it.isNotEmpty() && File(it).isDirectory } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_add_folder_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.backup_add_folder_hint)) },
                    singleLine = true,
                )
                if (path.isNotBlank() && !isValid) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.backup_add_folder_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(path.trim()) }, enabled = isValid) {
                Text(stringResource(R.string.backup_add_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_cancel)) }
        },
    )
}

@Composable
private fun BackupStatus(backup: BackupState, onStop: () -> Unit) {
    if (backup is BackupState.Idle) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            when (backup) {
                is BackupState.Scanning -> {
                    Text(
                        "${stringResource(R.string.backup_scanning)} ${File(backup.folder).name}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                is BackupState.Uploading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${backup.doneFiles}/${backup.totalFiles} · ${backup.fileName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val fraction = if (backup.fileSize > 0) {
                        (backup.uploadedBytes.toFloat() / backup.fileSize).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${formatBytes(backup.uploadedBytes)} / ${formatBytes(backup.fileSize)}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (backup.failedFiles > 0) {
                        Text(
                            stringResource(R.string.backup_failed_count, backup.failedFiles),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onStop) { Text(stringResource(R.string.backup_stop)) }
                }

                is BackupState.Finished -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${stringResource(R.string.backup_finished)} · ${File(backup.folder).name}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.backup_uploaded_count, backup.uploaded),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        stringResource(R.string.backup_skipped_count, backup.skipped),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (backup.failed > 0) {
                        Text(
                            stringResource(R.string.backup_failed_count, backup.failed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                is BackupState.Failed -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.backup_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(backup.message, style = MaterialTheme.typography.bodySmall)
                }

                BackupState.Idle -> Unit
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble() / 1024
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return "%.1f %s".format(value, units[index])
}
