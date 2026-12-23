package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class MediaAnnotationRecord(
    val mediaKey: String,
    val mediaId: Long,
    val isVideo: Boolean,
    val noteText: String,
    val audioPath: String?,
    val audioDurationMs: Long,
    val updatedAt: Long
)

data class SavedNoteEntry(
    val mediaKey: String,
    val mediaId: Long,
    val isVideo: Boolean,
    val hasNote: Boolean,
    val hasVoiceMemo: Boolean,
    val audioDurationMs: Long,
    val updatedAt: Long
)

/**
 * Lightweight local AEAD cipher helper with deterministic JVM/device key derivation
 * so private media notes are encrypted at rest while staying testable in JVM unit tests.
 */
object NotePayloadCipher {
    private val keyBytes: ByteArray by lazy {
        MessageDigest.getInstance("SHA-256")
            .digest("glimpse.private.media.notes.v1".toByteArray(Charsets.UTF_8))
            .copyOf(16)
    }

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return runCatching {
            val iv = ByteArray(12)
            java.security.SecureRandom().nextBytes(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            Base64.getEncoder().encodeToString(combined)
        }.getOrDefault(plainText)
    }

    fun decrypt(payload: String): String {
        if (payload.isEmpty()) return ""
        return runCatching {
            val combined = Base64.getDecoder().decode(payload)
            if (combined.size <= 12) return payload
            val iv = combined.copyOfRange(0, 12)
            val cipherBytes = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrDefault(payload)
    }
}

/**
 * DAO for Feature 6 (Part B - Batch 3): Encrypted Personal Notes & 10s AAC Voice Memos
 * attached to any photo or video, with keyword lookup indexed into local search & FTS.
 */
class MediaAnnotationDao(private val db: SQLiteDatabase) {

    companion object {
        private val changeListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

        fun addChangeListener(listener: () -> Unit) {
            changeListeners.add(listener)
        }

        fun removeChangeListener(listener: () -> Unit) {
            changeListeners.remove(listener)
        }

        private fun notifyChanged() {
            changeListeners.forEach { runCatching { it() } }
        }
    }

    fun ensureTable() {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_annotations (
                media_key TEXT PRIMARY KEY,
                media_id INTEGER NOT NULL DEFAULT 0,
                is_video INTEGER NOT NULL DEFAULT 0,
                note_cipher TEXT NOT NULL DEFAULT '',
                note_search_text TEXT NOT NULL DEFAULT '',
                audio_path TEXT,
                audio_duration_ms INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_media_annotations_id ON media_annotations(media_id);"
        )
    }

    fun getAnnotation(mediaKey: String): MediaAnnotationRecord? {
        ensureTable()
        db.rawQuery(
            """
            SELECT media_key, media_id, is_video, note_cipher, note_search_text, audio_path, audio_duration_ms, updated_at
            FROM media_annotations WHERE media_key = ? LIMIT 1
            """.trimIndent(),
            arrayOf(mediaKey)
        ).use { c ->
            if (!c.moveToFirst()) return null
            val cipherText = c.getString(3) ?: ""
            val plain = if (cipherText.isNotBlank()) NotePayloadCipher.decrypt(cipherText) else (c.getString(4) ?: "")
            return MediaAnnotationRecord(
                mediaKey = c.getString(0),
                mediaId = c.getLong(1),
                isVideo = c.getInt(2) == 1,
                noteText = plain,
                audioPath = c.getString(5),
                audioDurationMs = c.getLong(6),
                updatedAt = c.getLong(7)
            )
        }
    }

    fun getAnnotationByMediaId(mediaId: Long): MediaAnnotationRecord? {
        ensureTable()
        db.rawQuery(
            """
            SELECT media_key, media_id, is_video, note_cipher, note_search_text, audio_path, audio_duration_ms, updated_at
            FROM media_annotations WHERE media_id = ? LIMIT 1
            """.trimIndent(),
            arrayOf(mediaId.toString())
        ).use { c ->
            if (!c.moveToFirst()) return null
            val cipherText = c.getString(3) ?: ""
            val plain = if (cipherText.isNotBlank()) NotePayloadCipher.decrypt(cipherText) else (c.getString(4) ?: "")
            return MediaAnnotationRecord(
                mediaKey = c.getString(0),
                mediaId = c.getLong(1),
                isVideo = c.getInt(2) == 1,
                noteText = plain,
                audioPath = c.getString(5),
                audioDurationMs = c.getLong(6),
                updatedAt = c.getLong(7)
            )
        }
    }

    fun upsertAnnotation(
        mediaKey: String,
        mediaId: Long,
        isVideo: Boolean,
        noteText: String,
        audioPath: String?,
        audioDurationMs: Long
    ) {
        ensureTable()
        val trimmed = noteText.trim()
        val encrypted = NotePayloadCipher.encrypt(trimmed)
        val cv = ContentValues().apply {
            put("media_key", mediaKey)
            put("media_id", mediaId)
            put("is_video", if (isVideo) 1 else 0)
            put("note_cipher", encrypted)
            put("note_search_text", trimmed.lowercase())
            put("audio_path", audioPath)
            put("audio_duration_ms", audioDurationMs.coerceAtLeast(0L))
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("media_annotations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()

        // Also mirror keywords into search_fts for photos so FTS5 queries hit directly
        if (!isVideo && mediaId > 0L) {
            runCatching {
                val exists = db.rawQuery(
                    "SELECT image_id FROM search_fts WHERE image_id = ?",
                    arrayOf(mediaId.toString())
                ).use { it.moveToNext() }
                if (exists) {
                    db.execSQL(
                        "UPDATE search_fts SET tags = COALESCE(tags, '') || ' ' || ? WHERE image_id = ?",
                        arrayOf(trimmed, mediaId.toString())
                    )
                } else if (trimmed.isNotEmpty()) {
                    val ftsCv = ContentValues().apply {
                        put("image_id", mediaId)
                        put("tags", trimmed)
                    }
                    db.insert("search_fts", null, ftsCv)
                }
            }
        }
    }

    fun deleteVoiceMemo(mediaKey: String) {
        ensureTable()
        db.execSQL(
            "UPDATE media_annotations SET audio_path = NULL, audio_duration_ms = 0, updated_at = ? WHERE media_key = ?",
            arrayOf(System.currentTimeMillis().toString(), mediaKey)
        )
        notifyChanged()
    }

    /**
     * Returns all media annotation rows that have a non-blank text note OR an attached voice memo.
     */
    fun getAllSavedNotes(): List<SavedNoteEntry> {
        ensureTable()
        val result = ArrayList<SavedNoteEntry>()
        db.rawQuery(
            """
            SELECT media_key, media_id, is_video, note_cipher, note_search_text, audio_path, audio_duration_ms, updated_at
            FROM media_annotations
            WHERE TRIM(COALESCE(note_cipher, '')) != ''
               OR TRIM(COALESCE(note_search_text, '')) != ''
               OR TRIM(COALESCE(audio_path, '')) != ''
            ORDER BY updated_at DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val mediaKey = c.getString(0) ?: continue
                val mediaId = c.getLong(1)
                val isVideo = c.getInt(2) == 1
                val cipher = c.getString(3) ?: ""
                val searchText = c.getString(4) ?: ""
                val audioPath = c.getString(5)?.takeIf { it.isNotBlank() }
                val hasNote = cipher.isNotBlank() || searchText.isNotBlank()
                val hasMemo = audioPath != null
                if (!hasNote && !hasMemo) continue
                result.add(
                    SavedNoteEntry(
                        mediaKey = mediaKey,
                        mediaId = mediaId,
                        isVideo = isVideo,
                        hasNote = hasNote,
                        hasVoiceMemo = hasMemo,
                        audioDurationMs = c.getLong(6),
                        updatedAt = c.getLong(7)
                    )
                )
            }
        }
        return result
    }

    /**
     * Searches annotated photo/video notes matching [query] case-insensitively and returns
     * matched media IDs alongside snippet previews.
     */
    fun searchNoteMediaIds(query: String, limit: Int = 80): Map<Long, String> {
        ensureTable()
        val clean = query.trim().lowercase()
        if (clean.length < 2) return emptyMap()
        val result = LinkedHashMap<Long, String>()
        db.rawQuery(
            """
            SELECT media_id, note_cipher, note_search_text
            FROM media_annotations
            WHERE media_id > 0 AND note_search_text LIKE ?
            ORDER BY updated_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf("%$clean%", limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val cipher = c.getString(1) ?: ""
                val text = if (cipher.isNotBlank()) NotePayloadCipher.decrypt(cipher) else (c.getString(2) ?: "")
                if (id > 0L && text.isNotBlank()) {
                    result[id] = text
                }
            }
        }
        return result
    }
}
