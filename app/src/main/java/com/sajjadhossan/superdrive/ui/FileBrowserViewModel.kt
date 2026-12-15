package com.sajjadhossan.superdrive.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.DriveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class BrowserEntry(
    val file: File,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedAt: Long,
)

data class BackupStats(val totalFiles: Int, val backedUpFiles: Int) {
    val percent: Int
        get() = if (totalFiles <= 0) 0 else (backedUpFiles * 100 / totalFiles).coerceIn(0, 100)
}

data class DeviceMedia(
    val file: File,
    val kind: MediaKind,
    val modifiedAt: Long,
    val backedUp: Boolean,
)

data class FileBrowserUiState(
    val currentPath: String = "",
    val entries: List<BrowserEntry> = emptyList(),
    val loading: Boolean = true,
    val storageGranted: Boolean = true,
    val showHidden: Boolean = true,
    val stats: BackupStats? = null,
    val media: List<DeviceMedia> = emptyList(),
    val mediaFilter: MediaKind? = null,
    val mediaLoading: Boolean = true,
    val error: String? = null,
) {
    val canGoUp: Boolean
        get() = currentPath.isNotEmpty() && File(currentPath).parentFile != null
}

class FileBrowserViewModel(
    private val context: Context,
    private val repository: DriveRepository,
) : ViewModel() {

    private val prefs = context.getSharedPreferences("files_browser", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(FileBrowserUiState())
    val uiState: StateFlow<FileBrowserUiState> = _uiState.asStateFlow()

    init {
        val granted = hasStorageAccess()
        val hidden = prefs.getBoolean(KEY_SHOW_HIDDEN, true)
        _uiState.update { it.copy(storageGranted = granted, showHidden = hidden) }
        if (granted) {
            open(Environment.getExternalStorageDirectory().absolutePath)
            loadOverview()
        } else {
            _uiState.update { it.copy(loading = false, mediaLoading = false) }
        }
    }

    private fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    fun refresh() {
        val granted = hasStorageAccess()
        _uiState.update { it.copy(storageGranted = granted) }
        if (granted) {
            open(_uiState.value.currentPath.ifEmpty {
                Environment.getExternalStorageDirectory().absolutePath
            })
            loadOverview()
        }
    }

    fun setMediaFilter(kind: MediaKind?) {
        _uiState.update { it.copy(mediaFilter = kind) }
    }

    /** Counts files on the phone, how many are backed up, and collects the device media gallery. */
    private fun loadOverview() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val indexedPaths = repository.allIndexedFiles()
                        .map { File(it.folder, it.relativePath).absolutePath }
                        .toHashSet()
                    val root = Environment.getExternalStorageDirectory()
                    var total = 0
                    val byKind = MediaKind.entries.associateWith { mutableListOf<DeviceMedia>() }
                    root.walkTopDown()
                        .onEnter { it == root || it.name != "Android" }
                        .forEach { file ->
                            if (!file.isFile || file.length() <= 0L) return@forEach
                            total++
                            val kind = kindOf(file.name) ?: return@forEach
                            byKind.getValue(kind) += DeviceMedia(
                                file = file,
                                kind = kind,
                                modifiedAt = file.lastModified(),
                                backedUp = indexedPaths.contains(file.absolutePath),
                            )
                        }
                    val media = byKind.values
                        .flatMap { list ->
                            list.sortByDescending { it.modifiedAt }
                            list.take(MAX_MEDIA_PER_KIND)
                        }
                        .sortedByDescending { it.modifiedAt }
                    BackupStats(totalFiles = total, backedUpFiles = indexedPaths.size) to media
                }.getOrNull()
            }
            _uiState.update {
                it.copy(
                    stats = result?.first,
                    media = result?.second ?: emptyList(),
                    mediaLoading = false,
                )
            }
        }
    }

    fun open(path: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(currentPath = path, loading = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                val directory = File(path)
                if (!directory.isDirectory) {
                    null
                } else {
                    val showHidden = _uiState.value.showHidden
                    directory.listFiles()
                        ?.filter { showHidden || !it.name.startsWith(".") }
                        ?.map {
                            BrowserEntry(
                                file = it,
                                isDirectory = it.isDirectory,
                                size = if (it.isFile) it.length() else 0L,
                                modifiedAt = it.lastModified(),
                            )
                        }
                        ?.sortedWith(
                            compareByDescending<BrowserEntry> { it.isDirectory }
                                .thenBy { it.file.name.lowercase() },
                        )
                }
            }
            if (result == null) {
                _uiState.update { it.copy(loading = false, error = "Cannot read $path") }
            } else {
                _uiState.update { it.copy(entries = result, loading = false) }
            }
        }
    }

    fun goUp() {
        val parent = File(_uiState.value.currentPath).parentFile
        if (parent != null) open(parent.absolutePath)
    }

    fun toggleHidden() {
        val showHidden = !_uiState.value.showHidden
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN, showHidden).apply()
        _uiState.update { it.copy(showHidden = showHidden) }
        open(_uiState.value.currentPath)
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        private const val KEY_SHOW_HIDDEN = "show_hidden"
        private const val MAX_MEDIA_PER_KIND = 120
        private val IMAGE_EXTENSIONS = Regex(".*\\.(jpg|jpeg|png|webp|gif|heic|heif|bmp)$")
        private val VIDEO_EXTENSIONS = Regex(".*\\.(mp4|mkv|webm|3gp|mov|avi|m4v)$")
        private val AUDIO_EXTENSIONS = Regex(".*\\.(mp3|m4a|aac|ogg|opus|wav|flac|amr)$")
        private val DOCUMENT_EXTENSIONS =
            Regex(".*\\.(pdf|doc|docx|txt|md|rtf|csv|json|xml|ppt|pptx|xls|xlsx|zip|rar|7z|apk|epub)$")

        private fun kindOf(name: String): MediaKind? {
            val lower = name.lowercase(Locale.US)
            return when {
                lower.matches(IMAGE_EXTENSIONS) -> MediaKind.Photo
                lower.matches(VIDEO_EXTENSIONS) -> MediaKind.Video
                lower.matches(AUDIO_EXTENSIONS) -> MediaKind.Audio
                lower.matches(DOCUMENT_EXTENSIONS) -> MediaKind.Document
                else -> null
            }
        }

        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                FileBrowserViewModel(appContext, DriveRepository(appContext, auth))
            }
        }
    }
}
