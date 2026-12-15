package com.sajjadhossan.superdrive.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/** How a file can be shown inside the app when no other app can open it. */
enum class InlineViewer { Text, Html, Pdf }

/** Opens device files with any installed app, with an in-app fallback for common formats. */
object FileOpener {

    fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
        // Images
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic", "heif" -> "image/heic"
        // Video
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "3gp" -> "video/3gpp"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        "ts" -> "video/mp2t"
        "flv" -> "video/x-flv"
        "wmv" -> "video/x-ms-wmv"
        // Audio
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "amr" -> "audio/amr"
        "mid", "midi" -> "audio/midi"
        // Documents
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
        "txt", "log" -> "text/plain"
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        "tsv" -> "text/tab-separated-values"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "rtf" -> "application/rtf"
        "epub" -> "application/epub+zip"
        // Archives and packages
        "zip" -> "application/zip"
        "rar" -> "application/vnd.rar"
        "7z" -> "application/x-7z-compressed"
        "tar" -> "application/x-tar"
        "gz" -> "application/gzip"
        "apk" -> "application/vnd.android.package-archive"
        else -> "application/octet-stream"
    }

    /** The in-app viewer for this file name, or null when the app cannot show it. */
    fun inlineViewer(name: String): InlineViewer? {
        val extension = name.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = mimeOf(name)
        return when {
            extension == "pdf" -> InlineViewer.Pdf
            mime == "text/html" -> InlineViewer.Html
            mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" ->
                InlineViewer.Text
            else -> null
        }
    }

    /** Starts a chooser for [file]; returns false when no installed app can open it. */
    fun launch(context: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val resolved = context.contentResolver.getType(uri)
        val mime = resolved?.takeUnless { it == "application/octet-stream" } ?: mimeOf(file.name)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context.packageManager.queryIntentActivities(intent, 0).isEmpty()) {
            return false
        }
        context.startActivity(Intent.createChooser(intent, null))
        true
    }.getOrDefault(false)
}
