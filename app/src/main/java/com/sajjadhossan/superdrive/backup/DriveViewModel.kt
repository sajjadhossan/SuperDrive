package com.sajjadhossan.superdrive.backup

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.auth.TelegramAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface BackupState {
    data object Idle : BackupState
    data class Scanning(val folder: String) : BackupState
    data class Uploading(
        val folder: String,
        val fileName: String,
        val uploadedBytes: Long,
        val fileSize: Long,
        val doneFiles: Int,
        val totalFiles: Int,
        val failedFiles: Int,
    ) : BackupState

    data class Finished(
        val folder: String,
        val uploaded: Int,
        val skipped: Int,
        val failed: Int,
    ) : BackupState

    data class Failed(val message: String) : BackupState
}

data class DriveUiState(
    val storageGranted: Boolean = false,
    val folders: List<String> = emptyList(),
    val backup: BackupState = BackupState.Idle,
    val isRunning: Boolean = false,
)

class DriveViewModel(private val repository: DriveRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(DriveUiState())
    val uiState: StateFlow<DriveUiState> = _uiState.asStateFlow()

    private var backupJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        _uiState.update {
            it.copy(storageGranted = repository.hasStorageAccess(), folders = repository.folders())
        }
    }

    fun addFolder(path: String) {
        repository.addFolder(path)
        refresh()
    }

    fun removeFolder(path: String) {
        repository.removeFolder(path)
        refresh()
    }

    fun isPreset(path: String): Boolean = repository.isPreset(path)

    fun startBackup(folder: String) {
        if (backupJob?.isActive == true) return
        backupJob = viewModelScope.launch { runBackup(folder) }
    }

    fun cancelBackup() {
        backupJob?.cancel()
        backupJob = null
        _uiState.update { it.copy(backup = BackupState.Idle, isRunning = false) }
    }

    private suspend fun runBackup(folder: String) {
        _uiState.update { it.copy(backup = BackupState.Scanning(folder), isRunning = true) }
        val files = withContext(Dispatchers.IO) {
            File(folder).walkTopDown().filter { it.isFile && it.length() > 0 }.toList()
        }
        val pending = files.filterNot { repository.isUploaded(folder, it) }
        if (pending.isEmpty() && repository.indexCount(folder) == 0) {
            _uiState.update {
                it.copy(
                    backup = BackupState.Finished(folder, uploaded = 0, skipped = files.size, failed = 0),
                    isRunning = false,
                )
            }
            return
        }
        val chatId = repository.ensureChannel(folder).getOrElse { error ->
            _uiState.update {
                it.copy(
                    backup = BackupState.Failed(error.message ?: "channel unavailable"),
                    isRunning = false,
                )
            }
            return
        }
        var uploaded = 0
        var failed = 0
        for (file in pending) {
            val relative = file.relativeTo(File(folder)).path
            repository.uploadFile(chatId, file, relative) { uploadedBytes, total ->
                _uiState.update {
                    it.copy(
                        backup = BackupState.Uploading(
                            folder = folder,
                            fileName = file.name,
                            uploadedBytes = uploadedBytes,
                            fileSize = total,
                            doneFiles = uploaded,
                            totalFiles = pending.size,
                            failedFiles = failed,
                        ),
                    )
                }
            }.onSuccess { uploadedFile ->
                repository.recordUpload(folder, file, chatId, uploadedFile)
                uploaded++
            }.onFailure {
                failed++
            }
        }
        val manifest = repository.uploadManifest(folder, chatId)
        if (manifest.isFailure) {
            _uiState.update {
                it.copy(
                    backup = BackupState.Failed(manifest.exceptionOrNull()?.message ?: "manifest upload failed"),
                    isRunning = false,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                backup = BackupState.Finished(folder, uploaded, files.size - pending.size, failed),
                isRunning = false,
            )
        }
    }

    companion object {
        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { DriveViewModel(DriveRepository(context, auth)) }
            }
    }
}
