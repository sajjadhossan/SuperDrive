package com.sajjadhossan.superdrive.vault

import org.json.JSONObject
import java.util.UUID

data class VaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val username: String = "",
    val password: String = "",
    val totpSecret: String = "",
    val url: String = "",
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("username", username)
        put("password", password)
        put("totp", totpSecret)
        put("url", url)
        put("notes", notes)
        put("updatedAt", updatedAt)
    }

    companion object {
        fun fromJson(json: JSONObject): VaultEntry = VaultEntry(
            id = json.optString("id").ifEmpty { UUID.randomUUID().toString() },
            title = json.optString("title"),
            username = json.optString("username"),
            password = json.optString("password"),
            totpSecret = json.optString("totp"),
            url = json.optString("url"),
            notes = json.optString("notes"),
            updatedAt = json.optLong("updatedAt"),
        )
    }
}
