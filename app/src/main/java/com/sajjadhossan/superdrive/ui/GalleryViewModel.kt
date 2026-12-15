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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GalleryUiState(
    val items: List<IndexedFile> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val downloading: IndexedFile? = null,
    val progress: Float = 0f,
    val openedPath: String? = null,
    val error: String? = null,
)

class GalleryViewModel(private val repository: DriveRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(refreshing = true) }
            val fallback = _uiState.value.items
            val items = withContext(Dispatchers.IO) {
                runCatching {
                    val indexed = repository.allIndexedFiles()
                    indexed.map { it.folder }.distinct().forEach { folder ->
                        runCatching { repository.backfillThumbnails(folder) }
                    }
                    repository.allIndexedFiles()
                }.getOrDefault(fallback)
            }
            _uiState.update { it.copy(items = items, loading = false, refreshing = false) }
        }
    }

    fun downloadAndOpen(entry: IndexedFile) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _uiState.update {
                it.copy(downloading = entry, progress = 0f, error = null, openedPath = null)
            }
            val result = repository.downloadFile(entry.folder, entry) { downloaded, total ->
                if (total > 0) {
                    _uiState.update { state ->
                        state.copy(progress = downloaded.toFloat() / total)
                    }
                }
            }
            _uiState.update { state ->
                state.copy(
                    downloading = null,
                    openedPath = result.getOrNull(),
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun rename(entry: IndexedFile, newName: String) {
        viewModelScope.launch {
            repository.renameBackup(entry, newName)
                .onSuccess { refresh() }
                .onFailure { error -> _uiState.update { it.copy(error = error.message) } }
        }
    }

    fun delete(entry: IndexedFile) {
        viewModelScope.launch {
            repository.deleteBackup(entry)
                .onSuccess { refresh() }
                .onFailure { error -> _uiState.update { it.copy(error = error.message) } }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { GalleryViewModel(DriveRepository(context, auth)) }
            }
    }
}
