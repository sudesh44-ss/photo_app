package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.annotation.Keep

@Keep
data class ConnectedGoogleAccountEntity(
    val subId: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L
)

/**
 * Isolated multi-account Google profile DAO (`connected_google_accounts`).
 * Each Google account is uniquely keyed by `sub_id` and stores zero OAuth secrets in SQLite
 * (secrets reside exclusively inside `GoogleAccountTokenVault`).
 */
open class GoogleCloudAccountDao(private val db: SQLiteDatabase) {

    private val hasLiveDb: Boolean
        get() = try { db.isOpen } catch (_: Throwable) { false }

    open fun upsertAccount(account: ConnectedGoogleAccountEntity) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("sub_id", account.subId)
            put("email", account.email.trim())
            put("display_name", account.displayName.trim())
            if (!account.avatarUrl.isNullOrBlank()) put("avatar_url", account.avatarUrl) else putNull("avatar_url")
            put("added_at", account.addedAt)
            put("last_synced_at", account.lastSyncedAt)
        }
        db.insertWithOnConflict(
            "connected_google_accounts",
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    open fun getAllAccounts(): List<ConnectedGoogleAccountEntity> {
        if (!hasLiveDb) return emptyList()
        val list = mutableListOf<ConnectedGoogleAccountEntity>()
        val cursor = db.rawQuery(
            "SELECT sub_id, email, display_name, avatar_url, added_at, last_synced_at FROM connected_google_accounts ORDER BY added_at ASC;",
            null
        )
        cursor.use { c ->
            val subCol = c.getColumnIndexOrThrow("sub_id")
            val emailCol = c.getColumnIndexOrThrow("email")
            val nameCol = c.getColumnIndexOrThrow("display_name")
            val avatarCol = c.getColumnIndexOrThrow("avatar_url")
            val addedCol = c.getColumnIndexOrThrow("added_at")
            val syncCol = c.getColumnIndexOrThrow("last_synced_at")
            while (c.moveToNext()) {
                list += ConnectedGoogleAccountEntity(
                    subId = c.getString(subCol),
                    email = c.getString(emailCol),
                    displayName = c.getString(nameCol),
                    avatarUrl = if (!c.isNull(avatarCol)) c.getString(avatarCol) else null,
                    addedAt = c.getLong(addedCol),
                    lastSyncedAt = c.getLong(syncCol)
                )
            }
        }
        return list
    }

    open fun getAccount(subId: String): ConnectedGoogleAccountEntity? {
        if (!hasLiveDb) return null
        val cursor = db.rawQuery(
            "SELECT sub_id, email, display_name, avatar_url, added_at, last_synced_at FROM connected_google_accounts WHERE sub_id = ? LIMIT 1;",
            arrayOf(subId)
        )
        return cursor.use { c ->
            if (c.moveToFirst()) {
                ConnectedGoogleAccountEntity(
                    subId = c.getString(c.getColumnIndexOrThrow("sub_id")),
                    email = c.getString(c.getColumnIndexOrThrow("email")),
                    displayName = c.getString(c.getColumnIndexOrThrow("display_name")),
                    avatarUrl = c.getColumnIndex("avatar_url").takeIf { it >= 0 && !c.isNull(it) }?.let { c.getString(it) },
                    addedAt = c.getLong(c.getColumnIndexOrThrow("added_at")),
                    lastSyncedAt = c.getLong(c.getColumnIndexOrThrow("last_synced_at"))
                )
            } else {
                null
            }
        }
    }

    open fun updateLastSynced(subId: String, timestampMs: Long = System.currentTimeMillis()) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply { put("last_synced_at", timestampMs) }
        db.update("connected_google_accounts", cv, "sub_id = ?", arrayOf(subId))
    }

    open fun deleteAccount(subId: String) {
        if (!hasLiveDb) return
        db.delete("connected_google_accounts", "sub_id = ?", arrayOf(subId))
    }
}
