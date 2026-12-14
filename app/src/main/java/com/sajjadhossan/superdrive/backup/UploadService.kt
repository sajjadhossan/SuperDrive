package com.sajjadhossan.superdrive.backup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.sajjadhossan.superdrive.MainActivity
import com.sajjadhossan.superdrive.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps a backup upload alive while the app is in the
 * background and mirrors its progress into an ongoing notification.
 */
class UploadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var collector: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            BackupEngine.cancel()
            stopSelf()
            return START_NOT_STICKY
        }
        val folder = intent?.getStringExtra(EXTRA_FOLDER).orEmpty()
        createChannel()
        startInForeground(folder)
        collector?.cancel()
        collector = scope.launch {
            BackupEngine.state.collect { state ->
                updateNotification(folder, state)
                if (state is BackupState.Finished || state is BackupState.Failed) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        collector?.cancel()
        scope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startInForeground(folder: String) {
        val notification = buildNotification(folder, BackupEngine.state.value)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    private fun updateNotification(folder: String, state: BackupState) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(folder, state))
    }

    private fun buildNotification(folder: String, state: BackupState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, UploadService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(getString(R.string.upload_notification_title))
            .setContentText(folder)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.backup_stop), stopIntent)
        when (state) {
            is BackupState.Scanning -> builder.setProgress(0, 0, true)
            is BackupState.Uploading -> {
                val fraction =
                    if (state.fileSize > 0) (state.uploadedBytes * 100 / state.fileSize).toInt() else 0
                builder.setContentText("${state.fileName} · $fraction%")
                builder.setProgress(100, fraction, false)
            }
            else -> Unit
        }
        return builder.build()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.upload_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.sajjadhossan.superdrive.action.START_UPLOAD"
        const val ACTION_STOP = "com.sajjadhossan.superdrive.action.STOP_UPLOAD"
        const val EXTRA_FOLDER = "folder"
        private const val CHANNEL_ID = "superdrive_upload"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context, folder: String) {
            val intent = Intent(context, UploadService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_FOLDER, folder)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UploadService::class.java))
        }
    }
}
