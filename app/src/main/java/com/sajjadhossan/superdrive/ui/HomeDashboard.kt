package com.sajjadhossan.superdrive.ui

import android.content.Context
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.SubcomposeAsyncImage
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.BackupEngine
import com.sajjadhossan.superdrive.backup.DriveRepository
import com.sajjadhossan.superdrive.backup.IndexedFile
import com.sajjadhossan.superdrive.backup.UploadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class HomeUiState(
    val loading: Boolean = true,
    val totalFiles: Int = 0,
    val backedUpFiles: Int = 0,
    val backedUpBytes: Long = 0,
    val recent: List<IndexedFile> = emptyList(),
    val lastFolder: String? = null,
    val storageGranted: Boolean = false,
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
                )
            }
        }
    }

    fun startBackup() {
        val folder = _uiState.value.lastFolder ?: return
        if (!_uiState.value.storageGranted || BackupEngine.isRunning) return
        BackupEngine.start(repository, folder)
        UploadService.start(context, folder)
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
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { if (state.loading) 0f else state.percent / 100f },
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
            glyph = "☁️",
            label = stringResource(R.string.home_quick_backup),
            modifier = Modifier.weight(1f),
            enabled = canBackup,
            onClick = onBackupNow,
        )
        QuickAction(
            glyph = "🖼️",
            label = stringResource(R.string.home_gallery_title),
            modifier = Modifier.weight(1f),
            onClick = onOpenGallery,
        )
        QuickAction(
            glyph = "📁",
            label = stringResource(R.string.home_files_title),
            modifier = Modifier.weight(1f),
            onClick = onOpenFiles,
        )
    }
}

@Composable
private fun QuickAction(
    glyph: String,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ElevatedCard(
        modifier = modifier.then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(glyph, fontSize = 22.sp, modifier = Modifier.alpha(if (enabled) 1f else 0.4f))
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
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onOpen),
                ) {
                    if (model != null) {
                        SubcomposeAsyncImage(
                            model = model,
                            contentDescription = File(entry.relativePath).name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = { ShimmerBox(Modifier.fillMaxSize()) },
                            error = {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("🖼️", style = MaterialTheme.typography.titleMedium)
                                }
                            },
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("📄", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

private val IMAGE_REGEX = Regex(".*\\.(jpg|jpeg|png|webp|gif|heic|heif|bmp)$", RegexOption.IGNORE_CASE)

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.US, "%.1f KB", bytes / 1_000.0)
    else -> "$bytes B"
}
