package com.sajjadhossan.superdrive.backup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import com.sajjadhossan.superdrive.auth.TelegramAuth
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputDocument
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputMessageDocument
import dev.g000sha256.tdl.dto.UpdateFile
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest

class DriveRepository(
    private val context: Context,
    private val auth: TelegramAuth,
) {
    private val prefs = context.getSharedPreferences("drive", Context.MODE_PRIVATE)
    private val client: TdlClient get() = auth.client

    fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    fun presetFolders(): List<String> {
        val root = Environment.getExternalStorageDirectory().absolutePath
        return listOf(
            "$root/DCIM/Camera",
            "$root/Pictures",
            "$root/Download",
            "$root/Documents",
            "$root/Music",
            "$root/Movies",
            "$root/WhatsApp/Media",
        )
    }

    fun isPreset(path: String): Boolean = presetFolders().contains(path)

    fun folders(): List<String> {
        val custom = prefs.getStringSet(KEY_FOLDERS, emptySet()).orEmpty().sorted()
        val presets = presetFolders().filter { File(it).isDirectory }
        return (presets + custom).distinct()
    }

    fun addFolder(path: String) {
        val trimmed = path.trim().trimEnd('/')
        if (trimmed.isEmpty()) return
        val current = prefs.getStringSet(KEY_FOLDERS, emptySet()).orEmpty().toSet()
        prefs.edit().putStringSet(KEY_FOLDERS, current + trimmed).apply()
    }

    fun removeFolder(path: String) {
        val current = prefs.getStringSet(KEY_FOLDERS, emptySet()).orEmpty().toSet()
        prefs.edit().putStringSet(KEY_FOLDERS, current - path).apply()
    }

    fun isUploaded(folderPath: String, file: File): Boolean {
        val key = uploadKey(folderPath, file) ?: return false
        return prefs.getStringSet(uploadedKey(folderPath), emptySet()).orEmpty().contains(key)
    }

    fun markUploaded(folderPath: String, file: File) {
        val key = uploadKey(folderPath, file) ?: return
        val current = prefs.getStringSet(uploadedKey(folderPath), emptySet()).orEmpty().toSet()
        prefs.edit().putStringSet(uploadedKey(folderPath), current + key).apply()
    }

    private fun uploadKey(folderPath: String, file: File): String? {
        val relative = file.relativeTo(File(folderPath)).path
        return "$relative|${file.length()}|${file.lastModified()}"
    }

    private fun uploadedKey(folderPath: String): String = "uploaded:$folderPath"

    private fun channelKey(folderPath: String): String = "channel:$folderPath"

    suspend fun ensureChannel(folderPath: String): Result<Long> {
        prefs.getString(channelKey(folderPath), null)?.toLongOrNull()?.let { return Result.success(it) }
        val title = channelTitle(folderPath)
        findExistingChannel(title)?.let { chatId ->
            prefs.edit().putString(channelKey(folderPath), chatId.toString()).apply()
            return Result.success(chatId)
        }
        return client.createNewSupergroupChat(
            title = title,
            isForum = false,
            isChannel = true,
            description = "SuperDrive backup · ${File(folderPath).name}",
            location = null,
            messageAutoDeleteTime = 0,
            forImport = false,
        ).toResult().map { chat ->
            prefs.edit().putString(channelKey(folderPath), chat.id.toString()).apply()
            chat.id
        }
    }

    private fun channelTitle(folderPath: String): String = "SuperDrive · ${File(folderPath).name}"

    private suspend fun findExistingChannel(title: String): Long? {
        val chats = client.searchChats(title, limit = 20).toResult().getOrNull() ?: return null
        for (chatId in chats.chatIds) {
            val chat = client.getChat(chatId).toResult().getOrNull() ?: continue
            if (chat.title == title && chat.type is ChatTypeSupergroup) return chat.id
        }
        return null
    }

    suspend fun uploadFile(
        chatId: Long,
        file: File,
        relativePath: String,
        onProgress: (uploaded: Long, total: Long) -> Unit,
    ): Result<Long> = coroutineScope {
        val hash = sha256(file)
        val caption = "SD1|$relativePath|$hash|${file.lastModified()}|${file.length()}"
        val progressJob = launch {
            client.allUpdates.collect { update ->
                if (update is UpdateFile) {
                    val f = update.file
                    if (f.remote.isUploadingActive) onProgress(f.remote.uploadedSize, f.size)
                }
            }
        }
        try {
            client.sendMessage(
                chatId = chatId,
                inputMessageContent = InputMessageDocument(
                    document = InputDocument(
                        document = InputFileLocal(file.absolutePath),
                        thumbnail = null,
                        disableContentTypeDetection = false,
                    ),
                    caption = FormattedText(caption, emptyArray()),
                ),
            ).toResult().map { it.id }
        } finally {
            progressJob.cancel()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val KEY_FOLDERS = "folders"
    }
}
