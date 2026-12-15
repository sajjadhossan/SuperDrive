package com.sajjadhossan.superdrive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import java.util.Locale

@Composable
fun SettingsSection(
    auth: TelegramAuth,
    onLogout: () -> Unit,
    viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(LocalContext.current, auth),
    ),
) {
    val state by viewModel.uiState.collectAsState()
    var showCleanupConfirm by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsGroup(title = stringResource(R.string.settings_general)) {
            SettingSwitch(
                title = stringResource(R.string.settings_show_hidden),
                description = stringResource(R.string.settings_show_hidden_desc),
                checked = state.showHiddenFiles,
                onCheckedChange = viewModel::setShowHiddenFiles,
            )
        }

        SettingsGroup(title = stringResource(R.string.settings_backup)) {
            SettingSwitch(
                title = stringResource(R.string.settings_wifi_only),
                description = stringResource(R.string.settings_wifi_only_desc),
                checked = state.wifiOnly,
                onCheckedChange = viewModel::setWifiOnly,
            )
            SettingSwitch(
                title = stringResource(R.string.settings_charging_only),
                description = stringResource(R.string.settings_charging_only_desc),
                checked = state.chargingOnly,
                onCheckedChange = viewModel::setChargingOnly,
            )
            SettingSwitch(
                title = stringResource(R.string.settings_auto_backup),
                description = stringResource(R.string.settings_auto_backup_desc),
                checked = state.autoBackupEnabled,
                onCheckedChange = viewModel::setAutoBackupEnabled,
            )
            if (state.autoBackupEnabled) {
                Text(
                    stringResource(R.string.settings_auto_backup_interval),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val intervals = listOf(30, 60, 120, 360, 720, 1440)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    intervals.take(4).forEach { minutes ->
                        FilterChip(
                            selected = state.autoBackupIntervalMinutes == minutes,
                            onClick = { viewModel.setAutoBackupIntervalMinutes(minutes) },
                            label = { Text(formatInterval(minutes)) },
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showCleanupConfirm = true },
                    enabled = !state.cleaningUp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(
                            if (state.cleaningUp) R.string.settings_cleanup_running
                            else R.string.settings_cleanup,
                        ),
                    )
                }
                state.message?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        SettingsGroup(title = stringResource(R.string.settings_storage)) {
            Text(
                stringResource(
                    R.string.settings_storage_used,
                    formatSize(state.storageBytes),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = viewModel::repairIndex,
                enabled = !state.repairing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (state.repairing) {
                        stringResource(R.string.settings_repairing)
                    } else {
                        stringResource(R.string.settings_repair)
                    },
                )
            }
            state.repaired?.let { count ->
                Text(
                    stringResource(R.string.settings_repair_done, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }

        state.error?.let { error ->
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (showCleanupConfirm) {
            AlertDialog(
                onDismissRequest = { showCleanupConfirm = false },
                title = { Text(stringResource(R.string.settings_cleanup_title)) },
                text = { Text(stringResource(R.string.settings_cleanup_warning)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteBackedUpFiles()
                            showCleanupConfirm = false
                        },
                    ) { Text(stringResource(R.string.settings_cleanup_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { showCleanupConfirm = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }

        TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.logout),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatInterval(minutes: Int): String {
    val hours = minutes / 60
    return if (minutes % 60 == 0 && hours > 0) "${hours}h" else "${minutes}m"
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
    return String.format(Locale.US, "%.1f %s", value, units[unit])
}
