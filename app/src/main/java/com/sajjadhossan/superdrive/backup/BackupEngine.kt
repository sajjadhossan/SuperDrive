package com.sajjadhossan.superdrive.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Process-wide backup runner. It is owned by [UploadService] so the upload keeps
 * running while the app is in the background, and observed by the UI.
 */
object BackupEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    private var job: Job? = null

    val isRunning: Boolean
        get() = job?.isActive == true

    fun start(repository: DriveRepository, folder: String, deleteAfterBackup: Boolean = false) {
        if (job?.isActive == true) return
        // Reset the shared state synchronously so observers (UploadService, UI)
        // never react to the previous run's terminal state.
        _state.value = BackupState.Scanning(folder)
        job = scope.launch {
            try {
                run(repository, folder, deleteAfterBackup)
            } catch (cancelled: CancellationException) {
                _state.value = BackupState.Idle
                throw cancelled
            } catch (error: Exception) {
                _state.value = BackupState.Failed(error.message ?: "backup failed")
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _state.value = BackupState.Idle
    }

    private suspend fun run(repository: DriveRepository, folder: String, deleteAfterBackup: Boolean) {
        _state.value = BackupState.Scanning(folder)
        val files = withContext(Dispatchers.IO) {
            File(folder)
                .walkTopDown()
                .onEnter { dir ->
                    // System app data is not backed up: it is huge and unreadable.
                    !(dir.parentFile?.name == "Android" && (dir.name == "data" || dir.name == "obb"))
                }
                .filter { it.isFile && it.length() > 0 }
                .toList()
        }
        val pending = files.filterNot { repository.isUploaded(folder, it) }
        if (pending.isEmpty() && repository.indexCount(folder) == 0 && !repository.hasLegacyUploads(folder)) {
            _state.value = BackupState.Finished(folder, uploaded = 0, skipped = files.size, failed = 0)
            return
        }
        val chatId = repository.ensureChannel(folder).getOrElse { error ->
            _state.value = BackupState.Failed(error.message ?: "channel unavailable")
            return
        }
        var uploaded = 0
        var failed = 0
        var firstError: String? = null
        val sizeLimit = repository.maxUploadSize()
        for (file in pending) {
            if (file.length() > sizeLimit) {
                failed++
                if (firstError == null) {
                    firstError = "File too large: ${file.name} (${file.length()} bytes) - limit is $sizeLimit bytes"
                }
                continue
            }
            val relative = file.relativeTo(File(folder)).path
            repository.uploadFile(chatId, file, relative) { uploadedBytes, total ->
                _state.value = BackupState.Uploading(
                    folder = folder,
                    fileName = file.name,
                    uploadedBytes = uploadedBytes,
                    fileSize = total,
                    doneFiles = uploaded,
                    totalFiles = pending.size,
                    failedFiles = failed,
                )
            }.onSuccess { uploadedFile ->
                repository.recordUpload(folder, file, chatId, uploadedFile)
                // Only after the upload succeeded and the index recorded it.
                if (deleteAfterBackup) file.delete()
                uploaded++
            }.onFailure { error ->
                failed++
                if (firstError == null) firstError = error.message ?: "upload failed"
            }
        }
        val manifest = repository.uploadManifest(folder, chatId)
        _state.value = when {
            // Nothing uploaded and every attempt failed: surface the real reason
            // instead of a silent "finished" state.
            uploaded == 0 && failed > 0 -> BackupState.Failed(firstError ?: "upload failed")
            manifest.isFailure -> BackupState.Failed(manifest.exceptionOrNull()?.message ?: "manifest upload failed")
            else -> BackupState.Finished(folder, uploaded, files.size - pending.size, failed)
        }
    }
}
