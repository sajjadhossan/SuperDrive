package com.sajjadhossan.superdrive.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sajjadhossan.superdrive.notes.Note
import com.sajjadhossan.superdrive.notes.NoteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val loading: Boolean = true,
    val editing: Note? = null,
    val creating: Boolean = false,
)

class NotesViewModel(private val store: NoteStore) : ViewModel() {

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    private fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val notes = store.load().sortedByDescending { it.updatedAt }
            _uiState.update { it.copy(notes = notes, loading = false) }
        }
    }

    fun startCreate() {
        _uiState.update { it.copy(creating = true, editing = null) }
    }

    fun startEdit(note: Note) {
        _uiState.update { it.copy(editing = note, creating = false) }
    }

    fun cancelEditor() {
        _uiState.update { it.copy(editing = null, creating = false) }
    }

    fun save(title: String, body: String) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return
        val state = _uiState.value
        val note = (state.editing ?: Note(title = trimmedTitle, body = body)).copy(
            title = trimmedTitle,
            body = body,
            updatedAt = System.currentTimeMillis(),
        )
        val notes = (state.notes.filterNot { it.id == note.id } + note).sortedByDescending { it.updatedAt }
        _uiState.update { it.copy(notes = notes, editing = null, creating = false) }
        viewModelScope.launch(Dispatchers.IO) { store.save(notes) }
    }

    fun delete(note: Note) {
        val notes = _uiState.value.notes.filterNot { it.id == note.id }
        _uiState.update { it.copy(notes = notes, editing = null, creating = false) }
        viewModelScope.launch(Dispatchers.IO) { store.save(notes) }
    }

    companion object {
        fun factory(context: android.content.Context): ViewModelProvider.Factory = viewModelFactory {
            initializer { NotesViewModel(NoteStore(context)) }
        }
    }
}
