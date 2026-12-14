package com.sajjadhossan.superdrive.auth

import android.content.Context
import com.sajjadhossan.superdrive.BuildConfig

data class ApiCredentials(val apiId: Int, val apiHash: String)

class ApiCredentialsStore(context: Context) {

    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): ApiCredentials? {
        val embeddedApiId = BuildConfig.TG_API_ID
        val embeddedApiHash = BuildConfig.TG_API_HASH
        if (embeddedApiId > 0 && isValidApiHash(embeddedApiHash)) {
            return ApiCredentials(apiId = embeddedApiId, apiHash = embeddedApiHash)
        }
        val apiId = preferences.getInt(KEY_API_ID, 0)
        val apiHash = preferences.getString(KEY_API_HASH, null) ?: return null
        if (apiId <= 0 || !isValidApiHash(apiHash)) {
            return null
        }
        return ApiCredentials(apiId = apiId, apiHash = apiHash)
    }

    fun save(apiId: Int, apiHash: String) {
        preferences.edit()
            .putInt(KEY_API_ID, apiId)
            .putString(KEY_API_HASH, apiHash.trim())
            .apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "api_credentials"
        private const val KEY_API_ID = "api_id"
        private const val KEY_API_HASH = "api_hash"

        fun isValidApiId(value: String): Boolean =
            value.toIntOrNull()?.let { it in 1..999_999_999 } == true

        fun isValidApiHash(value: String): Boolean =
            value.trim().matches(Regex("[0-9a-fA-F]{32}"))
    }
}
