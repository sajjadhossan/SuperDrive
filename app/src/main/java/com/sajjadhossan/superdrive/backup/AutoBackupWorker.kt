package com.sajjadhossan.superdrive.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.sajjadhossan.superdrive.auth.TelegramAuth
import com.sajjadhossan.superdrive.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A WorkManager worker that runs an automatic backup. The scheduling
 * constraints (Wi-Fi only / charging only) are declared on the periodic
 * work request; this worker also re-checks them at run time and refuses
 * to start if the phone no longer meets the conditions.
 */
class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val telegramAuth = TelegramAuth.getInstance(applicationContext)
        val repository = DriveRepository(applicationContext, telegramAuth)
        val settings = SettingsStore.newInstance(applicationContext)

        if (!ConnectivityConditions.canBackupNow(applicationContext)) {
            // Do not touch state; let WorkManager retry per its backoff policy.
            return Result.retry()
        }

        val configured = withContext(Dispatchers.IO) { repository.folders() }
        // Folders picked for automatic backup; none picked means every configured folder.
        val picked = settings.autoBackupFolders()
        val folders = if (picked.isEmpty()) configured else configured.filter { it in picked }
        if (folders.isEmpty()) return Result.success()

        if (BackupEngine.isRunning) {
            // One automatic backup at a time; skip if a backup is already active.
            return Result.success()
        }

        // Automatic backups upload each selected folder once, in order.
        for (folder in folders) {
            if (BackupEngine.isRunning) return Result.success()
            BackupEngine.start(repository, folder, folder in settings.deleteAfterBackupFolders())
            UploadService.start(applicationContext, folder)
            // Wait until this folder's backup finishes (idle) before the next.
            var idle = false
            while (!idle) {
                val state = BackupEngine.state.value
                val done = state is BackupState.Finished || state is BackupState.Failed
                val scanning = state is BackupState.Scanning
                val uploading = state is BackupState.Uploading
                idle = done || (!scanning && !uploading)
                if (idle) {
                    if (state is BackupState.Failed) return Result.retry()
                    break
                }
                kotlinx.coroutines.delay(1500)
            }
        }
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "superdrive_auto_backup"

        const val INTERVAL_HOURS_DEFAULT = 2L
        const val INTERVAL_HOURS_MIN = 1L
        const val INTERVAL_HOURS_MAX = 24L
    }
}
