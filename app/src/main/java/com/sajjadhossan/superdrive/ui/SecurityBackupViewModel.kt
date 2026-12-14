package com.sajjadhossan.superdrive.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.backup.DriveRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityBackupUiState(
    val busy: Boolean = false,
    val backedUp: Int? = null,
    val restored: Int? = null,
    val error: String? = null,
)

class SecurityBackupViewModel(private val repository: DriveRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(SecurityBackupUiState())
    val uiState: StateFlow<SecurityBackupUiState> = _uiState.asStateFlow()

    fun backup() {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, backedUp = null, restored = null, error = null) }
        viewModelScope.launch {
            repository.backupSecurityData()
                .onSuccess { count -> _uiState.update { it.copy(busy = false, backedUp = count) } }
                .onFailure { failure ->
                    _uiState.update { it.copy(busy = false, error = failure.message ?: "backup failed") }
                }
        }
    }

    fun restore() {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, backedUp = null, restored = null, error = null) }
        viewModelScope.launch {
            repository.restoreSecurityData()
                .onSuccess { count -> _uiState.update { it.copy(busy = false, restored = count) } }
                .onFailure { failure ->
                    _uiState.update { it.copy(busy = false, error = failure.message ?: "restore failed") }
                }
        }
    }

    companion object {
        fun factory(context: Context, auth: TelegramAuth): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SecurityBackupViewModel(DriveRepository(context, auth)) }
            }
    }
}
