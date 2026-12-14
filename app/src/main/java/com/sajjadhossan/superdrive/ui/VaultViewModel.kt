package com.sajjadhossan.superdrive.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.vault.VaultEntry
import com.sajjadhossan.superdrive.vault.VaultStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VaultUiState(
    val entries: List<VaultEntry> = emptyList(),
    val loading: Boolean = true,
    val selected: VaultEntry? = null,
    val editing: VaultEntry? = null,
    val creating: Boolean = false,
    val generatorVisible: Boolean = false,
)

class VaultViewModel(private val store: VaultStore) : ViewModel() {

    private val _uiState = MutableStateFlow(VaultUiState())
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val entries = store.load().sortedBy { it.title.lowercase() }
            _uiState.update { state ->
                state.copy(
                    entries = entries,
                    loading = false,
                    selected = entries.firstOrNull { it.id == state.selected?.id },
                )
            }
        }
    }

    fun select(entry: VaultEntry?) = _uiState.update { it.copy(selected = entry) }

    fun startCreate() = _uiState.update { it.copy(creating = true, editing = null) }

    fun startEdit(entry: VaultEntry) =
        _uiState.update { it.copy(editing = entry, creating = false, selected = null) }

    fun cancelEditor() = _uiState.update { it.copy(editing = null, creating = false) }

    fun showGenerator(visible: Boolean) = _uiState.update { it.copy(generatorVisible = visible) }

    fun save(entry: VaultEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = _uiState.value.entries.filterNot { it.id == entry.id } + entry
            store.save(current)
            val entries = current.sortedBy { it.title.lowercase() }
            _uiState.update {
                it.copy(entries = entries, editing = null, creating = false, selected = entries.firstOrNull { saved -> saved.id == entry.id })
            }
        }
    }

    fun delete(entry: VaultEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = _uiState.value.entries.filterNot { it.id == entry.id }
            store.save(current)
            _uiState.update { it.copy(entries = current, selected = null) }
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer { VaultViewModel(VaultStore(context)) }
        }
    }
}
