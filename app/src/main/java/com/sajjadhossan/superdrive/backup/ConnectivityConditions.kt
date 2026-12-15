package com.sajjadhossan.superdrive.backup

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.sajjadhossan.superdrive.settings.SettingsStore

/**
 * Decides whether a backup may run right now, honouring the user's
 * "Wi-Fi only" and "charging only" settings. Used by both the manual
 * and the automatic backup paths so they behave identically.
 */
object ConnectivityConditions {

    fun isWifiConnected(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isCharging(context: Context): Boolean {
        val status = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    /** True when a backup may start under the current settings and phone state. */
    fun canBackupNow(context: Context): Boolean {
        val settings = SettingsStore.newInstance(context)
        if (!isOnline(context)) return false
        if (settings.backupWifiOnly() && !isWifiConnected(context)) return false
        if (settings.backupChargingOnly() && !isCharging(context)) return false
        return true
    }

    /** One-line reason for a blocked backup, or null when allowed. */
    fun blockedReason(context: Context): String? {
        val settings = SettingsStore.newInstance(context)
        if (!isOnline(context)) return "offline"
        if (settings.backupWifiOnly() && !isWifiConnected(context)) return "wifi"
        if (settings.backupChargingOnly() && !isCharging(context)) return "charging"
        return null
    }
}
