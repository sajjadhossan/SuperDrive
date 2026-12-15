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

data class DevicePicture(
    val file: File,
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
    val pictures: List<DevicePicture> = emptyList(),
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

    /** Counts files on the phone, how many are backed up, and collects the device picture gallery. */
    private fun loadOverview() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val indexedPaths = repository.allIndexedFiles()
                        .map { File(it.folder, it.relativePath).absolutePath }
                        .toHashSet()
                    val root = Environment.getExternalStorageDirectory()
                    var total = 0
                    val pictures = mutableListOf<DevicePicture>()
                    root.walkTopDown()
                        .onEnter { it == root || it.name != "Android" }
                        .forEach { file ->
                            if (!file.isFile || file.length() <= 0L) return@forEach
                            total++
                            if (IMAGE_EXTENSIONS.matches(file.name.lowercase(Locale.US))) {
                                pictures += DevicePicture(
                                    file = file,
                                    modifiedAt = file.lastModified(),
                                    backedUp = indexedPaths.contains(file.absolutePath),
                                )
                            }
                        }
                    pictures.sortByDescending { it.modifiedAt }
                    BackupStats(totalFiles = total, backedUpFiles = indexedPaths.size) to
                        pictures.take(MAX_PICTURES)
                }.getOrNull()
            }
            _uiState.update {
                it.copy(
                    stats = result?.first,
                    pictures = result?.second ?: emptyList(),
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
        private const val MAX_PICTURES = 300
        private val IMAGE_EXTENSIONS = Regex(".*\\.(jpg|jpeg|png|webp|gif|heic|heif|bmp)$")

        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                FileBrowserViewModel(appContext, DriveRepository(appContext, auth))
            }
        }
    }
}
