package com.sajjadhossan.superdrive.settings

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.sajjadhossan.superdrive.backup.AutoBackupWorker
import java.util.concurrent.TimeUnit

/**
 * Schedules the automatic backup with WorkManager according to the user's
 * settings: Wi-Fi only and charging only become work constraints, and the
 * interval comes from the settings screen.
 */
object AutoBackupScheduler {

    fun apply(context: Context) {
        val settings = SettingsStore.newInstance(context)
        val appContext = context.applicationContext
        if (!settings.autoBackupEnabled()) {
            WorkManager.getInstance(appContext)
                .cancelUniqueWork(AutoBackupWorker.WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (settings.backupWifiOnly()) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .setRequiresCharging(settings.backupChargingOnly())
            .build()

        val intervalMinutes = settings.autoBackupIntervalMinutes()
            .coerceIn(
                (AutoBackupWorker.INTERVAL_HOURS_MIN * 60).toInt(),
                (AutoBackupWorker.INTERVAL_HOURS_MAX * 60).toInt(),
            )

        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
            intervalMinutes.toLong(),
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            AutoBackupWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
