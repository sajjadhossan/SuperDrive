package com.sajjadhossan.superdrive.notes

import org.json.JSONObject
import java.util.UUID

data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("body", body)
        put("updatedAt", updatedAt)
    }

    companion object {
        fun fromJson(json: JSONObject) = Note(
            id = json.getString("id"),
            title = json.getString("title"),
            body = json.optString("body"),
            updatedAt = json.optLong("updatedAt"),
        )
    }
}
