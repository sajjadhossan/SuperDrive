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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class BrowserEntry(
    val file: File,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedAt: Long,
)

data class FileBrowserUiState(
    val currentPath: String = "",
    val entries: List<BrowserEntry> = emptyList(),
    val loading: Boolean = true,
    val storageGranted: Boolean = true,
    val showHidden: Boolean = true,
    val error: String? = null,
) {
    val canGoUp: Boolean
        get() = currentPath.isNotEmpty() && File(currentPath).parentFile != null
}

class FileBrowserViewModel(private val context: Context) : ViewModel() {

    private val prefs = context.getSharedPreferences("files_browser", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(FileBrowserUiState())
    val uiState: StateFlow<FileBrowserUiState> = _uiState.asStateFlow()

    init {
        val granted = hasStorageAccess()
        val hidden = prefs.getBoolean(KEY_SHOW_HIDDEN, true)
        _uiState.update { it.copy(storageGranted = granted, showHidden = hidden) }
        if (granted) open(Environment.getExternalStorageDirectory().absolutePath)
        else _uiState.update { it.copy(loading = false) }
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
        if (granted) open(_uiState.value.currentPath.ifEmpty {
            Environment.getExternalStorageDirectory().absolutePath
        })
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

        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer { FileBrowserViewModel(context.applicationContext) }
        }
    }
}
