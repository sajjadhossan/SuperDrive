package com.sajjadhossan.superdrive.ui

import android.content.Context
import android.os.Environment
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.BackupEngine
import com.sajjadhossan.superdrive.backup.DriveRepository
import com.sajjadhossan.superdrive.backup.IndexedFile
import com.sajjadhossan.superdrive.backup.UploadService
import com.sajjadhossan.superdrive.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

data class HomeUiState(
    val loading: Boolean = true,
    val totalFiles: Int = 0,
    val backedUpFiles: Int = 0,
    val backedUpBytes: Long = 0,
    val recent: List<IndexedFile> = emptyList(),
    val lastFolder: String? = null,
    val storageGranted: Boolean = false,
    val autoBackup: Boolean = false,
    val wifiOnly: Boolean = false,
    val lastBackupAt: Long? = null,
) {
    val percent: Int
        get() = if (totalFiles <= 0) 0 else (backedUpFiles * 100 / totalFiles).coerceIn(0, 100)
}

class HomeViewModel(
    private val context: Context,
    private val repository: DriveRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        load(scanStorage = true)
    }

    /** Cheap refresh (index only) when the dashboard is shown again. */
    fun refresh() {
        if (_uiState.value.loading) return
        load(scanStorage = false)
    }

    private fun load(scanStorage: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val indexed = repository.allIndexedFiles()
                    val granted = repository.hasStorageAccess()
                    val total = if (scanStorage && granted) {
                        val root = Environment.getExternalStorageDirectory()
                        var count = 0
                        root.walkTopDown()
                            .onEnter { it == root || it.name != "Android" }
                            .forEach { file ->
                                if (file.isFile && file.length() > 0) count++
                            }
                        count
                    } else {
                        _uiState.value.totalFiles
                    }
                    Triple(indexed, total, granted)
                }.getOrNull()
            } ?: return@launch
            val (indexed, total, granted) = result
            val settings = SettingsStore.newInstance(context)
            _uiState.update {
                it.copy(
                    loading = false,
                    totalFiles = total,
                    backedUpFiles = indexed.size,
                    backedUpBytes = indexed.sumOf { entry -> entry.size },
                    recent = indexed.sortedByDescending { entry -> entry.uploadedAt }.take(RECENT_LIMIT),
                    lastFolder = indexed.maxByOrNull { entry -> entry.uploadedAt }?.folder
                        ?: repository.folders().firstOrNull(),
                    storageGranted = granted,
                    autoBackup = settings.autoBackupEnabled(),
                    wifiOnly = settings.backupWifiOnly(),
                    lastBackupAt = indexed.maxOfOrNull { entry -> entry.uploadedAt },
                )
            }
        }
    }

    fun startBackup(): Boolean {
        val folder = _uiState.value.lastFolder ?: return false
        if (!_uiState.value.storageGranted || BackupEngine.isRunning) return false
        BackupEngine.start(
            repository,
            folder,
            folder in SettingsStore.newInstance(context).deleteAfterBackupFolders(),
        )
        UploadService.start(context, folder)
        return true
    }

    companion object {
        private const val RECENT_LIMIT = 12

        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val appContext = context.applicationContext
                    HomeViewModel(appContext, DriveRepository(appContext, auth))
                }
            }
    }
}

@Composable
fun BackupSummaryCard(state: HomeUiState) {
    val progress by animateFloatAsState(
        if (state.loading) 0f else state.percent / 100f,
        label = "summary-progress",
    )
    ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_summary_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (state.loading) {
                    ShimmerBox(Modifier.width(56.dp).height(28.dp))
                } else {
                    Text(
                        "${state.percent}%",
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(
                    R.string.home_summary_detail,
                    formatBytes(state.backedUpBytes),
                    state.backedUpFiles,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun QuickActions(
    canBackup: Boolean,
    onBackupNow: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenFiles: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickAction(
            iconRes = R.drawable.ic_cloud_upload,
            label = stringResource(R.string.home_quick_backup),
            modifier = Modifier.weight(1f),
            enabled = canBackup,
            onClick = onBackupNow,
        )
        QuickAction(
            iconRes = R.drawable.ic_photo_library,
            label = stringResource(R.string.home_gallery_title),
            modifier = Modifier.weight(1f),
            onClick = onOpenGallery,
        )
        QuickAction(
            iconRes = R.drawable.ic_folder,
            label = stringResource(R.string.home_files_title),
            modifier = Modifier.weight(1f),
            onClick = onOpenFiles,
        )
    }
}

@Composable
private fun QuickAction(
    iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    ElevatedCard(
        modifier = modifier
            .pressScale(interaction)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(22.dp).alpha(if (enabled) 1f else 0.4f),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
            )
        }
    }
}

@Composable
fun RecentUploads(entries: List<IndexedFile>, onOpen: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.home_recent),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { "${it.folder}|${it.relativePath}|${it.modifiedAt}" }) { entry ->
                val localImage = remember(entry.folder, entry.relativePath) {
                    File(entry.folder, entry.relativePath)
                        .takeIf { it.isFile && it.name.matches(IMAGE_REGEX) }
                }
                val model: Any? = entry.thumbnail ?: localImage
                val request = remember(model) {
                    model?.let { ImageRequest.Builder(context).data(it).crossfade(true).build() }
                }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onOpen),
                ) {
                    if (request != null) {
                        SubcomposeAsyncImage(
                            model = request,
                            contentDescription = File(entry.relativePath).name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = { ShimmerBox(Modifier.fillMaxSize()) },
                            error = {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        painterResource(R.drawable.ic_image),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_file),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatusChips(state: HomeUiState) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusChip(
            iconRes = if (state.autoBackup) R.drawable.ic_bolt else R.drawable.ic_pause,
            label = stringResource(
                if (state.autoBackup) R.string.home_chip_auto_on else R.string.home_chip_auto_off,
            ),
        )
        StatusChip(
            iconRes = R.drawable.ic_wifi,
            label = stringResource(
                if (state.wifiOnly) R.string.home_chip_wifi_on else R.string.home_chip_wifi_off,
            ),
        )
        StatusChip(
            iconRes = R.drawable.ic_schedule,
            label = state.lastBackupAt?.let { time ->
                stringResource(R.string.home_chip_last, formatDateTime(time))
            } ?: stringResource(R.string.home_chip_never),
        )
    }
}

@Composable
private fun StatusChip(iconRes: Int, label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun GetStartedCard() {
    ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.home_get_started_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            listOf(
                R.string.home_get_started_step1,
                R.string.home_get_started_step2,
                R.string.home_get_started_step3,
            ).forEachIndexed { index, step ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(
                        "${index + 1}.",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(step), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
}

private fun formatDateTime(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))

private val IMAGE_REGEX = Regex(".*\\.(jpg|jpeg|png|webp|gif|heic|heif|bmp)$", RegexOption.IGNORE_CASE)

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.US, "%.1f KB", bytes / 1_000.0)
    else -> "$bytes B"
}
