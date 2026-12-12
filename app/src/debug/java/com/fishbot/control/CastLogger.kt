package com.fishbot.control

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File

/**
 * One CSV row per cast in Download/FishBot/casts.csv via MediaStore, rotated
 * at 2 MB. Falls back to the app-specific folder if MediaStore refuses.
 */
class CastLogger(context: Context) : CastSink {

    private val appContext = context.applicationContext
    private val fallbackDir = File(context.getExternalFilesDir(null), "logs").apply { mkdirs() }
    private val fallbackFile = File(fallbackDir, "casts.csv")
    private var uri: Uri? = null

    /** Creates the file (with header) early so it is visible before the first cast. */
    override fun ensure() {
        runCatching { resolve() }
            .onFailure { runCatching { fallbackFile.appendText(if (fallbackFile.length() == 0L) HEADER + "\n" else "") } }
    }

    @Synchronized
    override fun log(row: String) {
        runCatching { appendPublic(row) }.onFailure {
            runCatching { appendFallback(row) }
                .onFailure { error -> Log.w(TAG, "csv gagal: ${error.message}") }
        }
    }

    private fun appendPublic(row: String) {
        var target = uri ?: resolve() ?: throw IllegalStateException("MediaStore tidak tersedia")
        val existing = read(target)
        if (existing.length + row.length > LOG_MAX_BYTES) {
            rotate(target)
            target = resolve() ?: throw IllegalStateException("MediaStore tidak tersedia")
        }
        val body = if (existing.isEmpty()) HEADER + "\n" + row + "\n" else existing + row + "\n"
        appContext.contentResolver.openOutputStream(target, "wt")?.use {
            it.write(body.toByteArray())
        } ?: throw IllegalStateException("stream csv null")
    }

    private fun resolve(): Uri? {
        uri?.let { if (appContext.contentResolver.openInputStream(it) != null) return it }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val selection =
            "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?"
        val args = arrayOf(FILE_NAME, RELATIVE_PATH)
        appContext.contentResolver.query(
            collection,
            arrayOf(MediaStore.Downloads._ID),
            selection,
            args,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                return Uri.withAppendedPath(collection, cursor.getLong(0).toString())
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, FILE_NAME)
            put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_PATH)
        }
        val created = appContext.contentResolver.insert(collection, values)
        uri = created
        return created
    }

    private fun read(target: Uri): String =
        appContext.contentResolver.openInputStream(target)?.bufferedReader()?.use { it.readText() }.orEmpty()

    private fun rotate(target: Uri) {
        appContext.contentResolver.delete(target, null, null)
        uri = null
    }

    private fun appendFallback(row: String) {
        if (!fallbackFile.exists() || fallbackFile.length() == 0L) {
            fallbackFile.appendText(HEADER + "\n")
        }
        fallbackFile.appendText(row + "\n")
    }

    companion object {
        private const val TAG = "FishBot"
        private const val FILE_NAME = "casts.csv"
        private const val LOG_MAX_BYTES = 2 * 1024 * 1024
        private val RELATIVE_PATH = "${Environment.DIRECTORY_DOWNLOADS}/FishBot/"
        const val HEADER =
            "cast_id,wall_time,t_start_ms,D_used,L_used,offset,hold_setting_ms,t_send_ms," +
                "t_gone_ms,L_real,ratio_at_release,reached_full,hold_ms,D_obs,mode," +
                "fps_median,barisPenuh,catatan"
    }
}
