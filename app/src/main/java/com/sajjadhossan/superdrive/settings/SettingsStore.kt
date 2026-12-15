package com.sajjadhossan.superdrive.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists SuperDrive settings as typed SharedPreferences keys.
 */
class SettingsStore(private val prefs: SharedPreferences) {

    companion object {
        const val PREFS_NAME = "superdrive_settings"

        const val KEY_SHOW_HIDDEN_FILES = "show_hidden_files"
        const val KEY_BACKUP_WIFI_ONLY = "backup_wifi_only"
        const val KEY_BACKUP_CHARGING_ONLY = "backup_charging_only"
        const val KEY_AUTO_BACKUP_ENABLED = "auto_backup_enabled"
        const val KEY_AUTO_BACKUP_INTERVAL_MINUTES = "auto_backup_interval_minutes"
        const val KEY_AUTO_BACKUP_FOLDERS = "auto_backup_folders"
        const val KEY_DELETE_FOLDERS = "delete_after_backup_folders"
        const val KEY_UI_LANGUAGE = "ui_language"
        const val KEY_UI_THEME = "ui_theme"

        val DEFAULT_INTERVAL_MINUTES = 120 // 2 hours

        fun newInstance(context: Context): SettingsStore =
            SettingsStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    }

    fun showHiddenFiles(): Boolean = prefs.getBoolean(KEY_SHOW_HIDDEN_FILES, true)
    fun setShowHiddenFiles(value: Boolean) = prefs.edit().putBoolean(KEY_SHOW_HIDDEN_FILES, value).apply()

    fun backupWifiOnly(): Boolean = prefs.getBoolean(KEY_BACKUP_WIFI_ONLY, false)
    fun setBackupWifiOnly(value: Boolean) = prefs.edit().putBoolean(KEY_BACKUP_WIFI_ONLY, value).apply()

    fun backupChargingOnly(): Boolean = prefs.getBoolean(KEY_BACKUP_CHARGING_ONLY, false)
    fun setBackupChargingOnly(value: Boolean) = prefs.edit().putBoolean(KEY_BACKUP_CHARGING_ONLY, value).apply()

    fun autoBackupEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_BACKUP_ENABLED, false)
    fun setAutoBackupEnabled(value: Boolean) = prefs.edit().putBoolean(KEY_AUTO_BACKUP_ENABLED, value).apply()

    fun autoBackupIntervalMinutes(): Int = prefs.getInt(KEY_AUTO_BACKUP_INTERVAL_MINUTES, DEFAULT_INTERVAL_MINUTES)
    fun setAutoBackupIntervalMinutes(value: Int) = prefs.edit().putInt(KEY_AUTO_BACKUP_INTERVAL_MINUTES, value).apply()

    /** Folders picked for the automatic backup; empty means every configured folder. */
    fun autoBackupFolders(): Set<String> =
        prefs.getStringSet(KEY_AUTO_BACKUP_FOLDERS, emptySet()).orEmpty().toSet()
    fun setAutoBackupFolders(value: Set<String>) =
        prefs.edit().putStringSet(KEY_AUTO_BACKUP_FOLDERS, value).apply()

    /** Folders whose local files are deleted once they are backed up. */
    fun deleteAfterBackupFolders(): Set<String> =
        prefs.getStringSet(KEY_DELETE_FOLDERS, emptySet()).orEmpty().toSet()
    fun setDeleteAfterBackupFolders(value: Set<String>) =
        prefs.edit().putStringSet(KEY_DELETE_FOLDERS, value).apply()

    fun uiLanguage(): String = prefs.getString(KEY_UI_LANGUAGE, "bn").orEmpty()
    fun setUiLanguage(value: String) = prefs.edit().putString(KEY_UI_LANGUAGE, value).apply()

    fun uiTheme(): String = prefs.getString(KEY_UI_THEME, "system").orEmpty()
    fun setUiTheme(value: String) = prefs.edit().putString(KEY_UI_THEME, value).apply()
}
