package dev.zvu.music.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

sealed class DownloadResult {
    data class Saved(val displayName: String) : DownloadResult()
    data class AlreadyExists(val displayName: String) : DownloadResult()
}

/**
 * Streams a track directly to `Music/zvu/` using Android's MediaStore API.
 * Uses a tiny 16 KB buffer so RAM usage stays flat regardless of track size.
 * Requires no storage permission on Android 10–16 (API 29+).
 */
object TrackDownloader {
    private const val BUFFER_BYTES = 16 * 1024
    private const val FOLDER_NAME = "zvu"

    suspend fun save(
        context: Context,
        track: Track,
        streamUrl: String,
        qualityLabel: String,
    ): Result<DownloadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = extensionFromQuality(qualityLabel)
            val mimeType = mimeFromExtension(ext)
            val baseName = sanitizeFileName("${track.artists} - ${track.title}")
            val displayName = "$baseName.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveWithMediaStore(context, track, streamUrl, displayName, mimeType)
            } else {
                saveLegacy(track, streamUrl, displayName)
            }
        }
    }

    private fun saveWithMediaStore(
        context: Context,
        track: Track,
        streamUrl: String,
        displayName: String,
        mimeType: String,
    ): DownloadResult {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_MUSIC}/$FOLDER_NAME/"

        if (existsInMediaStore(context, displayName, relativePath)) {
            return DownloadResult.AlreadyExists(displayName)
        }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.TITLE, track.title)
            put(MediaStore.Audio.Media.ARTIST, track.artists)
            if (track.album.isNotBlank()) {
                put(MediaStore.Audio.Media.ALBUM, track.album)
            }
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val uri: Uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create MediaStore entry")

        try {
            val req = Request.Builder().url(streamUrl).build()
            SharedHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Download failed (${resp.code})")
                }
                val body = resp.body ?: throw IOException("Empty response body")
                resolver.openOutputStream(uri)?.use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                        out.flush()
                    }
                } ?: throw IOException("Could not open output stream")
            }

            val finishValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(uri, finishValues, null, null)
            return DownloadResult.Saved(displayName)
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun existsInMediaStore(
        context: Context,
        displayName: String,
        relativePath: String,
    ): Boolean {
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection =
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?"
        val args = arrayOf(displayName, relativePath)
        return context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                uri != Uri.EMPTY
            } else {
                false
            }
        } ?: false
    }

    private fun saveLegacy(
        track: Track,
        streamUrl: String,
        displayName: String,
    ): DownloadResult {
        @Suppress("DEPRECATION")
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            FOLDER_NAME,
        )
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, displayName)
        if (file.exists() && file.length() > 0L) {
            return DownloadResult.AlreadyExists(displayName)
        }

        val tempFile = File(dir, "$displayName.part")
        try {
            val req = Request.Builder().url(streamUrl).build()
            SharedHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Download failed (${resp.code})")
                }
                val body = resp.body ?: throw IOException("Empty response body")
                FileOutputStream(tempFile).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                        out.flush()
                    }
                }
            }
            if (!tempFile.renameTo(file)) {
                tempFile.copyTo(file, overwrite = true)
                tempFile.delete()
            }
            return DownloadResult.Saved(displayName)
        } catch (e: Throwable) {
            runCatching { tempFile.delete() }
            throw e
        }
    }

    private fun extensionFromQuality(label: String): String {
        val lower = label.lowercase()
        return when {
            lower.contains("flac") -> "flac"
            lower.contains("aac") -> "m4a"
            else -> "mp3"
        }
    }

    private fun mimeFromExtension(ext: String): String = when (ext) {
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        else -> "audio/mpeg"
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
        return cleaned.take(120).ifBlank { "track" }
    }
}
