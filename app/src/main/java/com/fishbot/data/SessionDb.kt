package com.fishbot.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlin.math.roundToInt

/** Status akhir satu sesi bot. */
enum class SessionStatus(val label: String) {
    SELESAI("Selesai"),
    DIHENTIKAN("Dihentikan"),
    ERROR("Error"),
    ;

    companion object {
        fun fromLabel(label: String?): SessionStatus =
            entries.firstOrNull { it.label == label } ?: DIHENTIKAN
    }
}

/**
 * Satu baris tabel `sessions`: sesi bot dari dinyalakan sampai dimatikan.
 * Semua angka berasal dari event runtime, bukan data contoh.
 */
data class SessionRecord(
    val id: Long = 0L,
    val startedAt: Long,
    val endedAt: Long,
    val durationSec: Long,
    val fish: Int,
    val minigameAttempts: Int,
    val minigameWins: Int,
    val bigBite: Int,
    val status: SessionStatus,
    val cause: String?,
    val mode: String,
    val tapMethod: String,
) {
    val minigameRate: Float
        get() = if (minigameAttempts <= 0) {
            0f
        } else {
            (minigameWins.toFloat() / minigameAttempts).coerceIn(0f, 1f)
        }

    val fishPerHour: Int
        get() = if (durationSec <= 0) 0 else (fish * 3600f / durationSec).roundToInt()
}

/** SQLite lokal untuk riwayat sesi. Tanpa dependency baru. */
class SessionDb(context: Context) {

    private val helper = Helper(context.applicationContext)

    fun insert(record: SessionRecord): Long {
        val values = ContentValues().apply {
            put(COL_STARTED, record.startedAt)
            put(COL_ENDED, record.endedAt)
            put(COL_DURATION, record.durationSec)
            put(COL_FISH, record.fish)
            put(COL_ATTEMPTS, record.minigameAttempts)
            put(COL_WINS, record.minigameWins)
            put(COL_BIG, record.bigBite)
            put(COL_STATUS, record.status.label)
            put(COL_CAUSE, record.cause)
            put(COL_MODE, record.mode)
            put(COL_TAP, record.tapMethod)
        }
        return helper.writableDatabase.insert(TABLE, null, values)
    }

    fun all(limit: Int = 200): List<SessionRecord> {
        val out = ArrayList<SessionRecord>()
        helper.readableDatabase.query(
            TABLE,
            null,
            null,
            null,
            null,
            null,
            "$COL_STARTED DESC",
            limit.toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += SessionRecord(
                    id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)),
                    startedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_STARTED)),
                    endedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ENDED)),
                    durationSec = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DURATION)),
                    fish = cursor.getInt(cursor.getColumnIndexOrThrow(COL_FISH)),
                    minigameAttempts = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ATTEMPTS)),
                    minigameWins = cursor.getInt(cursor.getColumnIndexOrThrow(COL_WINS)),
                    bigBite = cursor.getInt(cursor.getColumnIndexOrThrow(COL_BIG)),
                    status = SessionStatus.fromLabel(
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS)),
                    ),
                    cause = cursor.getString(cursor.getColumnIndexOrThrow(COL_CAUSE)),
                    mode = cursor.getString(cursor.getColumnIndexOrThrow(COL_MODE)).orEmpty(),
                    tapMethod = cursor.getString(cursor.getColumnIndexOrThrow(COL_TAP)).orEmpty(),
                )
            }
        }
        return out
    }

    fun clear() {
        helper.writableDatabase.delete(TABLE, null, null)
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE $TABLE (
                    $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                    $COL_STARTED INTEGER NOT NULL,
                    $COL_ENDED INTEGER NOT NULL,
                    $COL_DURATION INTEGER NOT NULL,
                    $COL_FISH INTEGER NOT NULL,
                    $COL_ATTEMPTS INTEGER NOT NULL,
                    $COL_WINS INTEGER NOT NULL,
                    $COL_BIG INTEGER NOT NULL,
                    $COL_STATUS TEXT NOT NULL,
                    $COL_CAUSE TEXT,
                    $COL_MODE TEXT NOT NULL,
                    $COL_TAP TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_sessions_started ON $TABLE($COL_STARTED)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE")
            onCreate(db)
        }
    }

    private companion object {
        const val NAME = "fishbot_sessions.db"
        const val VERSION = 1
        const val TABLE = "sessions"
        const val COL_ID = "id"
        const val COL_STARTED = "started_at"
        const val COL_ENDED = "ended_at"
        const val COL_DURATION = "duration_sec"
        const val COL_FISH = "fish"
        const val COL_ATTEMPTS = "mini_attempts"
        const val COL_WINS = "mini_wins"
        const val COL_BIG = "big_bite"
        const val COL_STATUS = "status"
        const val COL_CAUSE = "cause"
        const val COL_MODE = "mode"
        const val COL_TAP = "tap_method"
    }
}
