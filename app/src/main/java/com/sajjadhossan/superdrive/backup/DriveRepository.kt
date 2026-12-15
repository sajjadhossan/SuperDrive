package com.sajjadhossan.superdrive.backup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.util.Base64
import com.sajjadhossan.superdrive.auth.TelegramAuth
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputDocument
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputMessageDocument
import dev.g000sha256.tdl.dto.InputThumbnail
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.Thumbnail
import dev.g000sha256.tdl.dto.UpdateFile
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

class DriveRepository(
    private val context: Context,
    private val auth: TelegramAuth,
) {
    private val prefs = context.getSharedPreferences("drive", Context.MODE_PRIVATE)
    private val index = BackupIndex(context)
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
        val relative = file.relativeTo(File(folderPath)).path
        if (index.isUploaded(folderPath, relative, file.length(), file.lastModified())) return true
        // Legacy 0.5.x dedup entries: kept read-only so old uploads are not repeated.
        val legacyKey = "$relative|${file.length()}|${file.lastModified()}"
        return prefs.getStringSet(uploadedKey(folderPath), emptySet()).orEmpty().contains(legacyKey)
    }

    fun indexCount(folderPath: String): Int = index.countInFolder(folderPath)

    fun recordUpload(folderPath: String, file: File, chatId: Long, uploaded: UploadedFile) {
        index.upsert(
            IndexedFile(
                folder = folderPath,
                relativePath = file.relativeTo(File(folderPath)).path,
                size = file.length(),
                modifiedAt = file.lastModified(),
                sha256 = uploaded.sha256,
                chatId = chatId,
                messageId = uploaded.messageId,
                fileId = uploaded.fileId,
                remoteUniqueId = uploaded.remoteUniqueId,
                uploadedAt = System.currentTimeMillis(),
                mime = uploaded.mime,
                thumbnail = uploaded.thumbnail,
            ),
        )
    }

    private fun uploadedKey(folderPath: String): String = "uploaded:$folderPath"

    private fun channelKey(folderPath: String): String = "channel:$folderPath"

    suspend fun ensureChannel(folderPath: String): Result<Long> {
        val stored = prefs.getString(channelKey(folderPath), null)?.toLongOrNull()
        if (stored != null) {
            val result = client.getChat(stored).toResult()
            val chat = result.getOrNull()
            val type = chat?.type
            if (chat != null && type is ChatTypeSupergroup && type.isChannel) return Result.success(stored)
            val gone = chat != null ||
                result.exceptionOrNull()?.message?.contains("not found", ignoreCase = true) == true
            if (!gone) {
                return Result.failure(result.exceptionOrNull() ?: IllegalStateException("channel check failed"))
            }
            // The stored channel is gone: forget it, its legacy dedup entries and its index.
            prefs.edit().remove(channelKey(folderPath)).remove(uploadedKey(folderPath)).apply()
            index.deleteInFolder(folderPath)
        }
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

    fun maxUploadSize(): Long =
        if (auth.isPremium.value) 4L * 1024 * 1024 * 1024 else 2L * 1024 * 1024 * 1024

    fun hasLegacyUploads(folderPath: String): Boolean =
        prefs.getStringSet(uploadedKey(folderPath), emptySet()).orEmpty().isNotEmpty()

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
    ): Result<UploadedFile> = coroutineScope {
        val hash = sha256(file)
        val mime = mimeTypeOf(file)
        val thumbnail = generateLocalThumbnail(file, mime)
        val caption = "SD1|$relativePath|$hash|${file.lastModified()}|${file.length()}"
        val thumbnailInput = thumbnail?.let {
            val temp = File(context.cacheDir, "thumb_${System.currentTimeMillis()}.jpg")
            temp.writeBytes(it)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(it, 0, it.size, bounds)
            InputFileLocal(temp.absolutePath) to Pair(bounds.outWidth, bounds.outHeight)
        }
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
                        thumbnail = thumbnailInput?.let { (file, size) ->
                            InputThumbnail(file, size.first.coerceAtLeast(1), size.second.coerceAtLeast(1))
                        },
                        disableContentTypeDetection = false,
                    ),
                    caption = FormattedText(caption, emptyArray()),
                ),
            ).toResult().let { result ->
                val message = result.getOrElse { return@let Result.failure(it) }
                val document = (message.content as? MessageDocument)?.document
                val remoteThumbnail = loadThumbnailBytes(document?.thumbnail)
                    ?: document?.minithumbnail?.data
                Result.success(
                    UploadedFile(
                        messageId = message.id,
                        fileId = document?.document?.id ?: 0,
                        remoteUniqueId = document?.document?.remote?.uniqueId.orEmpty(),
                        sha256 = hash,
                        mime = document?.mimeType.orEmpty(),
                        thumbnail = remoteThumbnail ?: thumbnail,
                    ),
                )
            }
        } finally {
            progressJob.cancel()
        }
    }

    suspend fun uploadManifest(folderPath: String, chatId: Long): Result<Unit> {
        val files = index.filesInFolder(folderPath)
        val generatedAt = System.currentTimeMillis()
        val json = JSONObject().apply {
            put("version", 2)
            put("folder", folderPath)
            put("generatedAt", generatedAt)
            put("files", JSONArray().apply {
                files.forEach { entry ->
                    put(JSONObject().apply {
                        put("path", entry.relativePath)
                        put("size", entry.size)
                        put("mtime", entry.modifiedAt)
                        put("sha256", entry.sha256)
                        put("messageId", entry.messageId)
                        put("fileId", entry.fileId)
                        put("uniqueId", entry.remoteUniqueId)
                        put("mime", entry.mime)
                        entry.thumbnail?.let { thumb ->
                            put("thumb", Base64.encodeToString(thumb, Base64.NO_WRAP))
                        }
                    })
                }
            })
        }
        val directory = File(context.cacheDir, "manifest").apply { mkdirs() }
        val manifest = File(directory, "manifest.json").apply { writeText(json.toString()) }
        return client.sendMessage(
            chatId = chatId,
            inputMessageContent = InputMessageDocument(
                document = InputDocument(
                    document = InputFileLocal(manifest.absolutePath),
                    thumbnail = null,
                    disableContentTypeDetection = false,
                ),
                caption = FormattedText("SD1MANIFEST|$generatedAt", emptyArray()),
            ),
        ).toResult().map { }
    }

    suspend fun findChannel(folderPath: String): Long? =
        prefs.getString(channelKey(folderPath), null)?.toLongOrNull()
            ?: findExistingChannel(channelTitle(folderPath))?.also { chatId ->
                prefs.edit().putString(channelKey(folderPath), chatId.toString()).apply()
            }

    suspend fun restoreIndex(folderPath: String): Result<Int> {
        val chatId = findChannel(folderPath)
            ?: return Result.failure(IllegalStateException("No Telegram channel found for this folder"))
        val history = client.getChatHistory(
            chatId = chatId,
            fromMessageId = 0,
            offset = 0,
            limit = 50,
            onlyLocal = false,
        ).toResult().getOrElse { return Result.failure(it) }
        val manifestMessage = history.messages.firstOrNull { message ->
            val document = message?.content as? MessageDocument
            document != null && document.caption.text.startsWith("SD1MANIFEST|")
        } ?: return Result.failure(IllegalStateException("No manifest found in channel"))
        val document = (manifestMessage.content as MessageDocument).document
        val file = client.downloadFile(
            fileId = document.document.id,
            priority = 32,
            offset = 0,
            limit = 0,
            synchronous = true,
        ).toResult().getOrElse { return Result.failure(it) }
        val path = file.local.path
        if (path.isEmpty() || !File(path).exists()) {
            return Result.failure(IllegalStateException("Manifest download failed"))
        }
        val json = JSONObject(File(path).readText())
        val files = json.optJSONArray("files") ?: JSONArray()
        for (position in 0 until files.length()) {
            val entry = files.getJSONObject(position)
            index.upsert(
                IndexedFile(
                    folder = folderPath,
                    relativePath = entry.getString("path"),
                    size = entry.getLong("size"),
                    modifiedAt = entry.getLong("mtime"),
                    sha256 = entry.optString("sha256"),
                    chatId = chatId,
                    messageId = entry.optLong("messageId"),
                    fileId = entry.optInt("fileId"),
                    remoteUniqueId = entry.optString("uniqueId"),
                    uploadedAt = System.currentTimeMillis(),
                    mime = entry.optString("mime"),
                    thumbnail = entry.optString("thumb").takeIf { it.isNotEmpty() }
                        ?.let { Base64.decode(it, Base64.NO_WRAP) },
                ),
            )
        }
        return Result.success(files.length())
    }

    /** Deletes the Telegram message, the local copy and the index row. */
    suspend fun deleteBackup(entry: IndexedFile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (entry.messageId != 0L) {
                client.deleteMessages(entry.chatId, longArrayOf(entry.messageId), revoke = true)
                    .toResult().getOrThrow()
            }
            File(entry.folder, entry.relativePath).delete()
            index.delete(entry.folder, entry.relativePath, entry.size, entry.modifiedAt)
        }
    }

    /** Renames the local file (when present) and its index row. */
    suspend fun renameBackup(entry: IndexedFile, newName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val parent = entry.relativePath.substringBeforeLast('/', "")
                val newRelativePath = if (parent.isEmpty()) newName else "$parent/$newName"
                require(newRelativePath != entry.relativePath) { "Same name" }
                val oldFile = File(entry.folder, entry.relativePath)
                val newFile = File(entry.folder, newRelativePath)
                require(!newFile.exists()) { "A file with that name already exists" }
                if (oldFile.exists() && !oldFile.renameTo(newFile)) {
                    error("Could not rename the file")
                }
                index.rename(
                    entry.folder,
                    entry.relativePath,
                    entry.size,
                    entry.modifiedAt,
                    newRelativePath,
                )
                newRelativePath
            }
        }

    fun indexedFiles(folderPath: String): List<IndexedFile> = index.filesInFolder(folderPath)

    fun allIndexedFiles(): List<IndexedFile> = index.allFiles()

    /** Deletes local copies of already backed-up files inside [folders]. */
    suspend fun deleteBackedUpFiles(folders: Set<String>): Int = withContext(Dispatchers.IO) {
        if (folders.isEmpty()) return@withContext 0
        var deleted = 0
        for (entry in index.allFiles()) {
            if (entry.folder !in folders) continue
            val file = File(entry.folder, entry.relativePath)
            if (file.isFile && file.delete()) deleted++
        }
        deleted
    }

    fun totalIndexedBytes(): Long = index.totalSize()

    /** Re-downloads real Telegram thumbnails for entries that still have none. */
    suspend fun repairThumbnails(): Int {
        var repaired = 0
        val missing = index.entriesMissingThumbnail()
        for (entry in missing) {
            val bytes = runCatching { thumbnailFor(entry) }.getOrNull() ?: continue
            index.updateThumbnail(
                entry.folder,
                entry.relativePath,
                entry.size,
                entry.modifiedAt,
                entry.mime.ifBlank { mimeTypeOf(File(entry.folder, entry.relativePath)) },
                bytes,
            )
            repaired++
        }
        return repaired
    }

    suspend fun downloadFile(
        folderPath: String,
        entry: IndexedFile,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): Result<String> = coroutineScope {
        val target = File(folderPath, entry.relativePath)
        if (target.exists() && target.length() == entry.size) {
            return@coroutineScope Result.success(target.absolutePath)
        }
        if (entry.fileId == 0) {
            return@coroutineScope Result.failure(IllegalStateException("File has no Telegram file id"))
        }
        val progressJob = launch {
            client.allUpdates.collect { update ->
                if (update is UpdateFile && update.file.id == entry.fileId) {
                    val file = update.file
                    if (file.local.isDownloadingActive) onProgress(file.local.downloadedSize, file.size)
                }
            }
        }
        try {
            val file = client.downloadFile(
                fileId = entry.fileId,
                priority = 32,
                offset = 0,
                limit = 0,
                synchronous = true,
            ).toResult().getOrElse { return@coroutineScope Result.failure(it) }
            val source = File(file.local.path)
            if (!source.exists()) {
                return@coroutineScope Result.failure(IllegalStateException("Download failed"))
            }
            target.parentFile?.mkdirs()
            source.copyTo(target, overwrite = true)
            Result.success(target.absolutePath)
        } finally {
            progressJob.cancel()
        }
    }

    suspend fun backfillThumbnails(folderPath: String): Int {
        var filled = 0
        for (entry in index.filesInFolder(folderPath)) {
            if (entry.thumbnail != null) continue
            val filledBytes = runCatching { thumbnailFor(entry) }.getOrNull()
            if (filledBytes == null) continue
            index.updateThumbnail(
                folder = entry.folder,
                relativePath = entry.relativePath,
                size = entry.size,
                modifiedAt = entry.modifiedAt,
                mime = entry.mime.ifBlank { mimeTypeOf(File(entry.folder, entry.relativePath)) },
                thumbnail = filledBytes,
            )
            filled++
        }
        return filled
    }

    /** Local file first (fast and always right), then the Telegram document thumbnail. */
    private suspend fun thumbnailFor(entry: IndexedFile): ByteArray? {
        val file = File(entry.folder, entry.relativePath)
        if (file.isFile) {
            generateLocalThumbnail(file, entry.mime)?.let { return it }
        }
        if (entry.messageId == 0L) return null
        val message = client.getMessage(entry.chatId, entry.messageId).toResult().getOrNull()
            ?: return null
        val document = (message.content as? MessageDocument)?.document
        return loadThumbnailBytes(document?.thumbnail) ?: document?.minithumbnail?.data
    }

    /**
     * Downloads a Telegram thumbnail file and returns its bytes.
     * The file is usually already cached locally; if not, it is fetched from the server.
     */
    private suspend fun loadThumbnailBytes(thumbnail: Thumbnail?): ByteArray? {
        val file = thumbnail?.file ?: return null
        val downloaded = if (file.local.isDownloadingCompleted) {
            file
        } else {
            client.downloadFile(
                fileId = file.id,
                priority = 1,
                offset = 0,
                limit = 0,
                synchronous = true,
            ).toResult().getOrNull() ?: return null
        }
        val path = downloaded.local.path
        if (path.isEmpty()) return null
        val local = File(path)
        if (!local.exists() || local.length() == 0L) return null
        return local.readBytes()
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

    private fun mimeTypeOf(file: File): String {
        val name = file.name.lowercase()
        return when {
            name.endsWith(".jpg") || name.endsWith(".jpeg") -> "image/jpeg"
            name.endsWith(".png") -> "image/png"
            name.endsWith(".webp") -> "image/webp"
            name.endsWith(".gif") -> "image/gif"
            name.endsWith(".mp4") || name.endsWith(".mkv") || name.endsWith(".webm") || name.endsWith(".3gp") || name.endsWith(".mov") || name.endsWith(".avi") -> "video/mp4"
            name.endsWith(".mp3") || name.endsWith(".m4a") || name.endsWith(".aac") || name.endsWith(".ogg") || name.endsWith(".opus") || name.endsWith(".wav") || name.endsWith(".flac") -> "audio/mpeg"
            name.endsWith(".pdf") -> "application/pdf"
            name.endsWith(".zip") -> "application/zip"
            name.endsWith(".apk") -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }

    /**
     * Generates a thumbnail locally from a file on the phone.
     * Images are downscaled; videos get a frame extracted at 1 second.
     * Returns JPEG-encoded bytes or null if generation fails.
     */
    private fun generateLocalThumbnail(file: File, mime: String): ByteArray? {
        val type = if (mime.contains('/')) mime else mimeTypeOf(file)
        return try {
            when {
                type.startsWith("image/") -> generateImageThumbnail(file)
                type.startsWith("video/") -> generateVideoThumbnail(file)
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun generateImageThumbnail(file: File): ByteArray? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        var sampleSize = 1
        while (options.outWidth / sampleSize > MAX_THUMBNAIL_SIZE ||
            options.outHeight / sampleSize > MAX_THUMBNAIL_SIZE
        ) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null
        return encodeThumbnail(bitmap)
    }

    private fun generateVideoThumbnail(file: File): ByteArray? {
        return MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(file.absolutePath)
            val frame = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
            encodeThumbnail(frame)
        }
    }

    /** Scales down to at most [MAX_THUMBNAIL_SIZE] px and JPEG-encodes, so Telegram accepts it. */
    private fun encodeThumbnail(bitmap: Bitmap): ByteArray {
        val largest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (largest > MAX_THUMBNAIL_SIZE) {
            val factor = MAX_THUMBNAIL_SIZE.toFloat() / largest
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * factor).toInt().coerceAtLeast(1),
                (bitmap.height * factor).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, output)
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        return output.toByteArray()
    }

    suspend fun ensureChannelForTitle(title: String): Long? {
        val key = "channel-title:$title"
        prefs.getString(key, null)?.toLongOrNull()?.let { return it }
        val chatId = findExistingChannel(title) ?: client.createNewSupergroupChat(
            title = title,
            isForum = false,
            isChannel = true,
            description = "SuperDrive backup",
            location = null,
            messageAutoDeleteTime = 0,
            forImport = false,
        ).toResult().getOrNull()?.id ?: return null
        prefs.edit().putString(key, chatId.toString()).apply()
        return chatId
    }

    suspend fun backupSecurityData(): Result<Int> {
        val chatId = ensureChannelForTitle(SECURITY_CHANNEL_TITLE)
            ?: return Result.failure(IllegalStateException("Telegram channel unavailable"))
        var uploaded = 0
        for (name in SECURITY_FILES) {
            val file = File(context.filesDir, name)
            if (!file.exists()) continue
            uploadFile(chatId, file, name) { _, _ -> }.onSuccess { uploaded++ }
        }
        return Result.success(uploaded)
    }

    suspend fun restoreSecurityData(): Result<Int> {
        val chatId = ensureChannelForTitle(SECURITY_CHANNEL_TITLE)
            ?: return Result.failure(IllegalStateException("Telegram channel unavailable"))
        val history = client.getChatHistory(
            chatId = chatId,
            fromMessageId = 0,
            offset = 0,
            limit = 100,
            onlyLocal = false,
        ).toResult().getOrElse { return Result.failure(it) }
        val restored = mutableSetOf<String>()
        for (message in history.messages) {
            val document = (message?.content as? MessageDocument) ?: continue
            val path = document.caption.text.split("|").getOrNull(1) ?: continue
            if (path !in SECURITY_FILES || path in restored) continue
            val file = client.downloadFile(
                fileId = document.document.document.id,
                priority = 32,
                offset = 0,
                limit = 0,
                synchronous = true,
            ).toResult().getOrElse { continue }
            val source = File(file.local.path)
            if (!source.exists()) continue
            source.copyTo(File(context.filesDir, path), overwrite = true)
            restored += path
        }
        return Result.success(restored.size)
    }

    private companion object {
        const val MAX_THUMBNAIL_SIZE = 320
        const val KEY_FOLDERS = "folders"
        const val SECURITY_CHANNEL_TITLE = "SuperDrive · Vault & Notes"
        val SECURITY_FILES = listOf("vault.dat", "notes.dat")
    }
}

data class UploadedFile(
    val messageId: Long,
    val fileId: Int,
    val remoteUniqueId: String,
    val sha256: String,
    val mime: String = "",
    val thumbnail: ByteArray? = null,
)
