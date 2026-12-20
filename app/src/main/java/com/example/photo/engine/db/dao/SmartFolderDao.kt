package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.photo.engine.intelligence.DocumentClassifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SmartFolderSortOption(val label: String) {
    CUSTOM_ORDER("Custom Order"),
    ITEM_COUNT_DESC("Most Items"),
    NAME_ASC("Name (A–Z)"),
    RECENTLY_UPDATED("Recently Updated")
}

enum class SmartFolderFilterOption(val label: String) {
    ALL("All Folders"),
    SYSTEM_ONLY("System Folders"),
    CUSTOM_ONLY("My Custom Folders"),
    NON_EMPTY("Has Items (> 0)")
}

enum class SmartFolderLayoutMode(val label: String) {
    GRID_2_COL("2-Column Grid"),
    LIST_1_COL("1-Column List")
}

/**
 * Persistent Smart Document Folder definition stored in `smart_folders` table.
 */
data class SmartFolderEntity(
    val id: String,
    val name: String,
    val subtitle: String,
    val iconKey: String = "folder",
    val accentKey: String = "mint",
    val isSystemFolder: Boolean = false,
    val isAutoDetectEnabled: Boolean = true,
    val matchLabels: List<String> = emptyList(),
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * SQLite DAO managing built-in system Document folders (`isSystemFolder = true`) and
 * user-created Smart/Manual Folders (`isSystemFolder = false`), item memberships, and drag-reorder sort order.
 */
open class SmartFolderDao(private val db: SQLiteDatabase) {

    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _foldersFlow = MutableStateFlow<List<SmartFolderEntity>>(emptyList())
    val foldersFlow: StateFlow<List<SmartFolderEntity>> = _foldersFlow.asStateFlow()

    private val _folderItemIdsFlow = MutableStateFlow<Map<String, Set<Long>>>(emptyMap())
    val folderItemIdsFlow: StateFlow<Map<String, Set<Long>>> = _folderItemIdsFlow.asStateFlow()

    private val _manualItemIdsFlow = MutableStateFlow<Map<String, Set<Long>>>(emptyMap())
    val manualItemIdsFlow: StateFlow<Map<String, Set<Long>>> = _manualItemIdsFlow.asStateFlow()

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    init {
        ioScope.launch {
            reloadFromDbSync()
        }
    }

    fun reloadFromDbSync() {
        if (!hasLiveDatabase) return
        val folders = mutableListOf<SmartFolderEntity>()
        val allMembers = LinkedHashMap<String, MutableSet<Long>>()
        val manualMembers = LinkedHashMap<String, MutableSet<Long>>()
        try {
            db.query(
                "smart_folders",
                arrayOf(
                    "id", "name", "subtitle", "icon_key", "accent_key",
                    "is_system_folder", "is_auto_detect", "match_labels_csv",
                    "sort_order", "created_at", "updated_at"
                ),
                null,
                null,
                null,
                null,
                "sort_order ASC, created_at ASC"
            ).use { c ->
                while (c.moveToNext()) {
                    val labelsCsv = c.getString(7).orEmpty()
                    val labels = if (labelsCsv.isBlank()) {
                        emptyList()
                    } else {
                        labelsCsv.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                    }
                    folders += SmartFolderEntity(
                        id = c.getString(0),
                        name = c.getString(1),
                        subtitle = c.getString(2).orEmpty(),
                        iconKey = c.getString(3).orEmpty().ifBlank { "folder" },
                        accentKey = c.getString(4).orEmpty().ifBlank { "mint" },
                        isSystemFolder = c.getInt(5) == 1,
                        isAutoDetectEnabled = c.getInt(6) == 1,
                        matchLabels = labels,
                        sortOrder = c.getInt(8),
                        createdAt = c.getLong(9),
                        updatedAt = c.getLong(10)
                    )
                }
            }

            db.query(
                "smart_folder_items",
                arrayOf("folder_id", "image_id", "is_manual"),
                null,
                null,
                null,
                null,
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val folderId = c.getString(0) ?: continue
                    val imageId = c.getLong(1)
                    val isManual = c.getInt(2) == 1
                    allMembers.getOrPut(folderId) { LinkedHashSet() }.add(imageId)
                    if (isManual) {
                        manualMembers.getOrPut(folderId) { LinkedHashSet() }.add(imageId)
                    }
                }
            }
        } catch (_: Exception) {}

        synchronized(lock) {
            _foldersFlow.value = folders
            _folderItemIdsFlow.value = allMembers.mapValues { it.value.toSet() }
            _manualItemIdsFlow.value = manualMembers.mapValues { it.value.toSet() }
        }
    }

    fun getFoldersSnapshot(): List<SmartFolderEntity> = _foldersFlow.value

    fun getItemIdsSnapshot(folderId: String): Set<Long> = _folderItemIdsFlow.value[folderId].orEmpty()

    fun createCustomFolder(entity: SmartFolderEntity, initialAutoItemIds: Set<Long>): SmartFolderEntity {
        val sanitized = entity.copy(
            isSystemFolder = false,
            sortOrder = nextSortOrderLocked()
        )
        if (!hasLiveDatabase) return sanitized
        db.beginTransaction()
        try {
            val cv = toContentValues(sanitized)
            db.insertWithOnConflict("smart_folders", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            val now = System.currentTimeMillis()
            for (imgId in initialAutoItemIds) {
                val itemCv = ContentValues().apply {
                    put("folder_id", sanitized.id)
                    put("image_id", imgId)
                    put("is_manual", 0)
                    put("added_at", now)
                }
                db.insertWithOnConflict("smart_folder_items", null, itemCv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            try {
                db.endTransaction()
            } catch (_: Exception) {}
        }
        reloadFromDbSync()
        return sanitized
    }

    fun updateCustomFolder(entity: SmartFolderEntity, updatedAutoItemIds: Set<Long>? = null): Boolean {
        if (entity.isSystemFolder) return false
        val existing = _foldersFlow.value.find { it.id == entity.id } ?: return false
        if (existing.isSystemFolder) return false

        val now = System.currentTimeMillis()
        val updated = entity.copy(
            isSystemFolder = false,
            sortOrder = existing.sortOrder,
            createdAt = existing.createdAt,
            updatedAt = now
        )
        if (!hasLiveDatabase) return false
        db.beginTransaction()
        try {
            db.update("smart_folders", toContentValues(updated), "id = ? AND is_system_folder = 0", arrayOf(updated.id))
            if (updatedAutoItemIds != null) {
                db.delete("smart_folder_items", "folder_id = ? AND is_manual = 0", arrayOf(updated.id))
                for (imgId in updatedAutoItemIds) {
                    val itemCv = ContentValues().apply {
                        put("folder_id", updated.id)
                        put("image_id", imgId)
                        put("is_manual", 0)
                        put("added_at", now)
                    }
                    db.insertWithOnConflict("smart_folder_items", null, itemCv, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
            return false
        } finally {
            try {
                db.endTransaction()
            } catch (_: Exception) {}
        }
        reloadFromDbSync()
        return true
    }

    /**
     * Deletes a user-created Smart Folder (`isSystemFolder = false`).
     * System folders (`Receipts & UPI`, `IDs & Cards`, `Bills & Invoices`, `Notes & Text`,
     * `Tickets & Passes`) are strictly protected and always return `false`.
     */
    fun deleteCustomFolder(folderId: String): Boolean {
        if (folderId in SYSTEM_FOLDER_IDS) return false
        val target = _foldersFlow.value.find { it.id == folderId }
        if (target?.isSystemFolder == true) return false
        if (!hasLiveDatabase) return false
        val deleted = try {
            db.delete("smart_folders", "id = ? AND is_system_folder = 0", arrayOf(folderId))
        } catch (_: Exception) {
            0
        }
        if (deleted > 0) {
            reloadFromDbSync()
            return true
        }
        return false
    }

    fun updateSortOrders(orderedIds: List<String>) {
        if (orderedIds.isEmpty() || !hasLiveDatabase) return
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            orderedIds.forEachIndexed { idx, id ->
                val cv = ContentValues().apply {
                    put("sort_order", idx)
                    put("updated_at", now)
                }
                db.update("smart_folders", cv, "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            try {
                db.endTransaction()
            } catch (_: Exception) {}
        }
        reloadFromDbSync()
    }

    fun replaceAutoMemberships(folderId: String, autoMatchedImageIds: Set<Long>) {
        if (!hasLiveDatabase) return
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete("smart_folder_items", "folder_id = ? AND is_manual = 0", arrayOf(folderId))
            for (imgId in autoMatchedImageIds) {
                val cv = ContentValues().apply {
                    put("folder_id", folderId)
                    put("image_id", imgId)
                    put("is_manual", 0)
                    put("added_at", now)
                }
                db.insertWithOnConflict("smart_folder_items", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            val folderCv = ContentValues().apply { put("updated_at", now) }
            db.update("smart_folders", folderCv, "id = ?", arrayOf(folderId))
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            try {
                db.endTransaction()
            } catch (_: Exception) {}
        }
        reloadFromDbSync()
    }

    fun addManualItems(folderId: String, imageIds: Set<Long>) {
        if (imageIds.isEmpty() || !hasLiveDatabase) return
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (imgId in imageIds) {
                val cv = ContentValues().apply {
                    put("folder_id", folderId)
                    put("image_id", imgId)
                    put("is_manual", 1)
                    put("added_at", now)
                }
                db.insertWithOnConflict("smart_folder_items", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val folderCv = ContentValues().apply { put("updated_at", now) }
            db.update("smart_folders", folderCv, "id = ?", arrayOf(folderId))
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            try {
                db.endTransaction()
            } catch (_: Exception) {}
        }
        reloadFromDbSync()
    }

    fun removeItemsFromFolder(folderId: String, imageIds: Set<Long>) {
        if (imageIds.isEmpty() || !hasLiveDatabase) return
        db.beginTransaction()
        try {
            for (imgId in imageIds) {
                db.delete("smart_folder_items", "folder_id = ? AND image_id = ?", arrayOf(folderId, imgId.toString()))
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            try {
                db.endTransaction()
            } catch (_: Exception) {}
        }
        reloadFromDbSync()
    }

    private fun nextSortOrderLocked(): Int {
        val maxSort = _foldersFlow.value.maxOfOrNull { it.sortOrder } ?: 4
        return maxSort + 1
    }

    private fun toContentValues(entity: SmartFolderEntity): ContentValues = ContentValues().apply {
        put("id", entity.id)
        put("name", entity.name)
        put("subtitle", entity.subtitle)
        put("icon_key", entity.iconKey)
        put("accent_key", entity.accentKey)
        put("is_system_folder", if (entity.isSystemFolder) 1 else 0)
        put("is_auto_detect", if (entity.isAutoDetectEnabled) 1 else 0)
        put("match_labels_csv", entity.matchLabels.joinToString("|"))
        put("sort_order", entity.sortOrder)
        put("created_at", entity.createdAt)
        put("updated_at", entity.updatedAt)
    }

    companion object {
        val SYSTEM_FOLDER_IDS = setOf(
            DocumentClassifier.DOC_RECEIPTS_ID,
            DocumentClassifier.DOC_IDS_ID,
            DocumentClassifier.DOC_BILLS_ID,
            DocumentClassifier.DOC_NOTES_ID,
            DocumentClassifier.DOC_TICKETS_ID
        )
    }
}
