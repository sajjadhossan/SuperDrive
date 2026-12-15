package com.sajjadhossan.superdrive.backup

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    val autoFolders: Set<String> = emptySet(),
    val deleteFolders: Set<String> = emptySet(),
    val backup: BackupState = BackupState.Idle,
    val isRunning: Boolean = false,
)

class DriveViewModel(
    private val repository: DriveRepository,
    private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DriveUiState())
    val uiState: StateFlow<DriveUiState> = _uiState.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            BackupEngine.state.collect { state ->
                _uiState.update {
                    it.copy(
                        backup = state,
                        isRunning = state is BackupState.Scanning || state is BackupState.Uploading,
                    )
                }
            }
        }
    }

    fun refresh() {
        _uiState.update {
            it.copy(
                storageGranted = repository.hasStorageAccess(),
                folders = repository.folders(),
                autoFolders = SettingsStore.newInstance(appContext).autoBackupFolders(),
                deleteFolders = SettingsStore.newInstance(appContext).deleteAfterBackupFolders(),
            )
        }
    }

    fun toggleAutoFolder(path: String) {
        val settings = SettingsStore.newInstance(appContext)
        val current = settings.autoBackupFolders().toMutableSet()
        if (!current.add(path)) current.remove(path)
        settings.setAutoBackupFolders(current)
        _uiState.update { it.copy(autoFolders = current) }
    }

    fun toggleDeleteFolder(path: String) {
        val settings = SettingsStore.newInstance(appContext)
        val current = settings.deleteAfterBackupFolders().toMutableSet()
        if (!current.add(path)) current.remove(path)
        settings.setDeleteAfterBackupFolders(current)
        _uiState.update { it.copy(deleteFolders = current) }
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
        if (BackupEngine.isRunning) return
        BackupEngine.start(
            repository,
            folder,
            folder in SettingsStore.newInstance(appContext).deleteAfterBackupFolders(),
        )
        UploadService.start(appContext, folder)
    }

    fun cancelBackup() {
        UploadService.stop(appContext)
        BackupEngine.cancel()
    }

    companion object {
        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { DriveViewModel(DriveRepository(context, auth), context.applicationContext) }
            }
    }
}
