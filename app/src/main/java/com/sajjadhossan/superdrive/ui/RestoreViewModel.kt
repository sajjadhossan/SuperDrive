package com.sajjadhossan.superdrive.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.DriveRepository
import com.sajjadhossan.superdrive.backup.IndexedFile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RestoreUiState(
    val folders: List<String> = emptyList(),
    val folder: String? = null,
    val files: List<IndexedFile> = emptyList(),
    val loading: Boolean = false,
    val downloading: String? = null,
    val progress: Float = 0f,
    val indexedCount: Int? = null,
    val message: String? = null,
    val error: String? = null,
)

class RestoreViewModel(private val repository: DriveRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(RestoreUiState(folders = repository.folders()))
    val uiState: StateFlow<RestoreUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null

    fun refreshFolders() {
        _uiState.value = _uiState.value.copy(folders = repository.folders())
    }

    fun open(folder: String) {
        _uiState.value = _uiState.value.copy(
            folder = folder,
            files = emptyList(),
            loading = true,
            indexedCount = null,
            message = null,
            error = null,
        )
        viewModelScope.launch {
            repository.restoreIndex(folder)
                .onSuccess { count ->
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        files = repository.indexedFiles(folder),
                        indexedCount = count,
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = error.message ?: "Restore failed",
                    )
                }
        }
    }

    fun close() {
        downloadJob?.cancel()
        _uiState.value = RestoreUiState(folders = _uiState.value.folders)
    }

    fun download(entry: IndexedFile) {
        if (downloadJob?.isActive == true) return
        downloadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                downloading = entry.relativePath,
                progress = 0f,
                error = null,
            )
            repository.downloadFile(entry.folder, entry) { done, total ->
                if (total > 0) {
                    _uiState.value = _uiState.value.copy(progress = done.toFloat() / total)
                }
            }
                .onSuccess { path ->
                    _uiState.value = _uiState.value.copy(downloading = null, message = path)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        downloading = null,
                        error = error.message ?: "Download failed",
                    )
                }
        }
    }

    companion object {
        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { RestoreViewModel(DriveRepository(context, auth)) }
            }
    }
}
