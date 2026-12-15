package com.sajjadhossan.superdrive.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.R
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.DriveRepository
import com.sajjadhossan.superdrive.settings.AutoBackupScheduler
import com.sajjadhossan.superdrive.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val showHiddenFiles: Boolean = true,
    val wifiOnly: Boolean = false,
    val chargingOnly: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val autoBackupIntervalMinutes: Int = SettingsStore.DEFAULT_INTERVAL_MINUTES,
    val cleaningUp: Boolean = false,
    val storageBytes: Long = 0L,
    val repairing: Boolean = false,
    val repaired: Int? = null,
    val message: String? = null,
    val error: String? = null,
)

class SettingsViewModel(
    private val context: Context,
    private val repository: DriveRepository,
) : ViewModel() {

    private val settings = SettingsStore.newInstance(context)
    private val fileBrowserPrefs =
        context.getSharedPreferences("files_browser", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(loadState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private fun loadState() = SettingsUiState(
        showHiddenFiles = settings.showHiddenFiles(),
        wifiOnly = settings.backupWifiOnly(),
        chargingOnly = settings.backupChargingOnly(),
        autoBackupEnabled = settings.autoBackupEnabled(),
        autoBackupIntervalMinutes = settings.autoBackupIntervalMinutes(),
        storageBytes = repository.totalIndexedBytes(),
    )

    fun setShowHiddenFiles(value: Boolean) {
        settings.setShowHiddenFiles(value)
        // The file browser keeps its own copy of this preference.
        fileBrowserPrefs.edit().putBoolean("show_hidden", value).apply()
        _uiState.update { it.copy(showHiddenFiles = value) }
    }

    fun setWifiOnly(value: Boolean) {
        settings.setBackupWifiOnly(value)
        AutoBackupScheduler.apply(context)
        _uiState.update { it.copy(wifiOnly = value) }
    }

    fun setChargingOnly(value: Boolean) {
        settings.setBackupChargingOnly(value)
        AutoBackupScheduler.apply(context)
        _uiState.update { it.copy(chargingOnly = value) }
    }

    fun setAutoBackupEnabled(value: Boolean) {
        settings.setAutoBackupEnabled(value)
        AutoBackupScheduler.apply(context)
        _uiState.update { it.copy(autoBackupEnabled = value) }
    }

    fun setAutoBackupIntervalMinutes(value: Int) {
        settings.setAutoBackupIntervalMinutes(value)
        AutoBackupScheduler.apply(context)
        _uiState.update { it.copy(autoBackupIntervalMinutes = value) }
    }

    /** Deletes the local copies of backed-up files in the folders enabled for deletion. */
    fun deleteBackedUpFiles() {
        if (_uiState.value.cleaningUp) return
        viewModelScope.launch {
            _uiState.update { it.copy(cleaningUp = true, message = null, error = null) }
            val folders = settings.deleteAfterBackupFolders()
            if (folders.isEmpty()) {
                _uiState.update {
                    it.copy(cleaningUp = false, message = context.getString(R.string.settings_cleanup_none))
                }
                return@launch
            }
            runCatching {
                withContext(Dispatchers.IO) { repository.deleteBackedUpFiles(folders) }
            }.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        cleaningUp = false,
                        message = context.getString(R.string.settings_cleanup_done, count),
                    )
                }
            }.onFailure { error ->
                _uiState.update { it.copy(cleaningUp = false, error = error.message) }
            }
        }
    }

    fun refreshStorage() {
        _uiState.update { it.copy(storageBytes = repository.totalIndexedBytes()) }
    }

    fun repairIndex() {
        if (_uiState.value.repairing) return
        viewModelScope.launch {
            _uiState.update { it.copy(repairing = true, repaired = null, error = null) }
            val result = runCatching {
                withContext(Dispatchers.IO) { repository.repairThumbnails() }
            }
            result
                .onSuccess { count ->
                    _uiState.update {
                        it.copy(
                            repairing = false,
                            repaired = count,
                            storageBytes = repository.totalIndexedBytes(),
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(repairing = false, error = error.message) }
                }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    companion object {
        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    SettingsViewModel(
                        context.applicationContext,
                        DriveRepository(context, auth),
                    )
                }
            }
    }
}
