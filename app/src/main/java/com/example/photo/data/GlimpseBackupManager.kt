package com.example.photo.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.engine.db.dao.PersonDao
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PortableMediaKey(
    val imageId: Long,
    val filename: String,
    val sizeBytes: Long = 0L,
    val dateTakenMs: Long = 0L
)

data class BackedUpPersonRecord(
    val name: String? = null,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val isGenderManualOverride: Boolean = false,
    val customSortOrder: Int = Int.MAX_VALUE,
    val isHidden: Boolean = false,
    val hideFromMemories: Boolean = false,
    val memoryPreference: MemoryPreference = MemoryPreference.DEFAULT,
    val customFeatureMediaUri: String? = null,
    val createdAt: Long = 0L,
    val embedding: FloatArray = FloatArray(0),
    val mediaKeys: List<PortableMediaKey> = emptyList()
)

data class BackedUpCategoryRecord(
    val id: String,
    val name: String,
    val iconName: String = "folder",
    val colorHex: String? = null,
    val isHidden: Boolean = false,
    val isNew: Boolean = false,
    val isUserCreated: Boolean = false,
    val createdAt: Long = 0L
)

data class BackedUpCollectionRecord(
    val id: String,
    val name: String,
    val description: String = "",
    val isHidden: Boolean = false,
    val isPinned: Boolean = false,
    val isNew: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val mediaKeys: List<PortableMediaKey> = emptyList()
)

data class BackedUpItemMetadataRecord(
    val mediaKey: PortableMediaKey,
    val isFavorite: Boolean = false,
    val categoryId: String? = null,
    val tags: List<String> = emptyList()
)

data class BackedUpPreferencesRecord(
    val themeMode: String? = null,
    val gridColumns: Int? = null,
    val autoDetectScreenshots: Boolean? = null,
    val includeNonScreenshots: Boolean? = null,
    val autoIndexNotifications: Boolean? = null,
    val notifyOnNewCategories: Boolean? = null,
    val notifyOnNewScreenshots: Boolean? = null,
    val searchHistoryEnabled: Boolean? = null,
    val ocrSearchEnabled: Boolean? = null,
    val topicSearchEnabled: Boolean? = null,
    val analysisDepth: String? = null,
    val multiCategoryEnabled: Boolean? = null,
    val learnFromCorrections: Boolean? = null,
    val allowSimilarityLearning: Boolean? = null,
    val reviewUncertainClassifications: Boolean? = null,
    val batterySaverMode: Boolean? = null,
    val analyzeWhileChargingOnly: Boolean? = null,
    val pauseOnLowBattery: Boolean? = null,
    val hideAppInRecents: Boolean? = null,
    val shakeToArrangePeople: Boolean? = null,
    val peopleAvatarScaleFraction: Float? = null,
    val videoAutoplayEnabled: Boolean? = null,
    val pinnedCollectionItemsJson: String? = null
)

data class BackupSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val timestampMs: Long,
    val appVersion: String = "",
    val people: List<BackedUpPersonRecord> = emptyList(),
    val categories: List<BackedUpCategoryRecord> = emptyList(),
    val collections: List<BackedUpCollectionRecord> = emptyList(),
    val itemMetadata: List<BackedUpItemMetadataRecord> = emptyList(),
    val preferences: BackedUpPreferencesRecord? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

data class ExternalBackupSummary(
    val exists: Boolean,
    val displayPath: String = GlimpseBackupManager.EXTERNAL_BACKUP_DISPLAY_PATH,
    val sizeBytes: Long = 0L,
    val timestampMs: Long = 0L,
    val formattedDate: String = "",
    val sourceUriString: String? = null,
    val namedPeopleCount: Int = 0,
    val customCollectionsCount: Int = 0,
    val categoriesCount: Int = 0,
    val itemMetadataCount: Int = 0
) {
    val hasRestorableContent: Boolean
        get() = namedPeopleCount > 0 || customCollectionsCount > 0 || categoriesCount > 0 || itemMetadataCount > 0
}

data class ExternalBackupWriteResult(
    val success: Boolean,
    val displayPath: String = GlimpseBackupManager.EXTERNAL_BACKUP_DISPLAY_PATH,
    val uriString: String? = null,
    val sizeBytes: Long = 0L,
    val timestampMs: Long = 0L,
    val formattedDate: String = "",
    val internalMirrorFile: File? = null
)

/**
 * Manages uninstall-surviving external backup snapshots (`Documents/Glimpse_Backup/glimpse_backup.json`),
 * internal mirror backups, portable media-key rebinding, and fresh-reinstall detection/restoration.
 */
object GlimpseBackupManager {

    const val EXTERNAL_BACKUP_FILENAME = "glimpse_backup.json"
    const val EXTERNAL_BACKUP_FOLDER = "Glimpse_Backup"
    const val EXTERNAL_BACKUP_DISPLAY_PATH = "Documents/Glimpse_Backup/glimpse_backup.json"

    fun shouldShowReinstallRestorePrompt(
        hasAnyNamedPeople: Boolean,
        isDismissed: Boolean,
        externalSummary: ExternalBackupSummary?
    ): Boolean {
        if (hasAnyNamedPeople || isDismissed) return false
        if (externalSummary == null || !externalSummary.exists) return false
        return externalSummary.hasRestorableContent
    }

    fun formatBackupTimestamp(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Never"
        val sdf = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
        return sdf.format(Date(timestampMs))
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024L
        return if (kb < 1024L) {
            "${kb.coerceAtLeast(1L)} KB"
        } else {
            String.format(Locale.US, "%.2f MB", bytes / (1024f * 1024f))
        }
    }

    fun serializeSnapshotJson(snapshot: BackupSnapshot): String {
        val root = JSONObject().apply {
            put("version", snapshot.schemaVersion)
            put("schemaVersion", snapshot.schemaVersion)
            put("timestamp", snapshot.timestampMs)
            put("appVersion", snapshot.appVersion)

            put("people", JSONArray().apply {
                for (p in snapshot.people) {
                    put(JSONObject().apply {
                        if (!p.name.isNullOrBlank()) put("name", p.name.trim())
                        put("gender", p.gender.name)
                        put("isGenderManualOverride", p.isGenderManualOverride)
                        put("customSortOrder", p.customSortOrder)
                        put("isHidden", p.isHidden)
                        put("hideFromMemories", p.hideFromMemories)
                        put("memoryPreference", p.memoryPreference.name)
                        if (!p.customFeatureMediaUri.isNullOrBlank()) {
                            put("customFeatureMediaUri", p.customFeatureMediaUri)
                        }
                        put("createdAt", p.createdAt)
                        if (p.embedding.isNotEmpty()) {
                            put("embeddingBase64", encodeFloatArrayBase64(p.embedding))
                        }
                        put("mediaKeys", encodeMediaKeysJson(p.mediaKeys))
                    })
                }
            })

            put("categories", JSONArray().apply {
                for (c in snapshot.categories) {
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("iconName", c.iconName)
                        if (!c.colorHex.isNullOrBlank()) put("colorHex", c.colorHex)
                        put("isHidden", c.isHidden)
                        put("isNew", c.isNew)
                        put("isUserCreated", c.isUserCreated)
                        put("createdAt", c.createdAt)
                    })
                }
            })

            put("collections", JSONArray().apply {
                for (col in snapshot.collections) {
                    put(JSONObject().apply {
                        put("id", col.id)
                        put("name", col.name)
                        put("description", col.description)
                        put("isHidden", col.isHidden)
                        put("isPinned", col.isPinned)
                        put("isNew", col.isNew)
                        put("createdAt", col.createdAt)
                        put("updatedAt", col.updatedAt)
                        put("mediaKeys", encodeMediaKeysJson(col.mediaKeys))
                    })
                }
            })

            put("itemMetadata", JSONArray().apply {
                for (item in snapshot.itemMetadata) {
                    put(JSONObject().apply {
                        put("filename", item.mediaKey.filename)
                        put("imageId", item.mediaKey.imageId)
                        put("sizeBytes", item.mediaKey.sizeBytes)
                        put("dateTakenMs", item.mediaKey.dateTakenMs)
                        put("isFavorite", item.isFavorite)
                        if (!item.categoryId.isNullOrBlank()) put("categoryId", item.categoryId)
                        put("tags", JSONArray(item.tags))
                    })
                }
            })

            snapshot.preferences?.let { prefs ->
                put("preferences", JSONObject().apply {
                    prefs.themeMode?.let { put("themeMode", it) }
                    prefs.gridColumns?.let { put("gridColumns", it) }
                    prefs.autoDetectScreenshots?.let { put("autoDetectScreenshots", it) }
                    prefs.includeNonScreenshots?.let { put("includeNonScreenshots", it) }
                    prefs.autoIndexNotifications?.let { put("autoIndexNotifications", it) }
                    prefs.notifyOnNewCategories?.let { put("notifyOnNewCategories", it) }
                    prefs.notifyOnNewScreenshots?.let { put("notifyOnNewScreenshots", it) }
                    prefs.searchHistoryEnabled?.let { put("searchHistoryEnabled", it) }
                    prefs.ocrSearchEnabled?.let { put("ocrSearchEnabled", it) }
                    prefs.topicSearchEnabled?.let { put("topicSearchEnabled", it) }
                    prefs.analysisDepth?.let { put("analysisDepth", it) }
                    prefs.multiCategoryEnabled?.let { put("multiCategoryEnabled", it) }
                    prefs.learnFromCorrections?.let { put("learnFromCorrections", it) }
                    prefs.allowSimilarityLearning?.let { put("allowSimilarityLearning", it) }
                    prefs.reviewUncertainClassifications?.let { put("reviewUncertainClassifications", it) }
                    prefs.batterySaverMode?.let { put("batterySaverMode", it) }
                    prefs.analyzeWhileChargingOnly?.let { put("analyzeWhileChargingOnly", it) }
                    prefs.pauseOnLowBattery?.let { put("pauseOnLowBattery", it) }
                    prefs.hideAppInRecents?.let { put("hideAppInRecents", it) }
                    prefs.shakeToArrangePeople?.let { put("shakeToArrangePeople", it) }
                    prefs.peopleAvatarScaleFraction?.let { put("peopleAvatarScaleFraction", it.toDouble()) }
                    prefs.videoAutoplayEnabled?.let { put("videoAutoplayEnabled", it) }
                    prefs.pinnedCollectionItemsJson?.let { put("pinnedCollectionItemsJson", it) }
                })
            }
        }
        return root.toString(2)
    }

    fun parseSnapshotJson(jsonStr: String): BackupSnapshot? {
        if (jsonStr.isBlank()) return null
        return try {
            val root = JSONObject(jsonStr)
            if (!root.has("version") && !root.has("schemaVersion")) return null
            val schemaVersion = root.optInt("schemaVersion", root.optInt("version", 1))
            val timestamp = root.optLong("timestamp", 0L)
            val appVersion = root.optString("appVersion", "")

            val peopleList = mutableListOf<BackedUpPersonRecord>()
            root.optJSONArray("people")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val legacyHide = obj.optBoolean("hideFromMemories", false)
                    val emb = if (obj.has("embeddingBase64") && !obj.isNull("embeddingBase64")) {
                        decodeFloatArrayBase64(obj.optString("embeddingBase64"))
                    } else {
                        FloatArray(0)
                    }
                    peopleList += BackedUpPersonRecord(
                        name = obj.optString("name", "").trim().takeIf { it.isNotEmpty() },
                        gender = FaceGender.fromRaw(obj.optString("gender", "")),
                        isGenderManualOverride = obj.optBoolean("isGenderManualOverride", false),
                        customSortOrder = obj.optInt("customSortOrder", Int.MAX_VALUE),
                        isHidden = obj.optBoolean("isHidden", false),
                        hideFromMemories = legacyHide,
                        memoryPreference = MemoryPreference.fromRaw(
                            raw = obj.optString("memoryPreference", ""),
                            legacyHidden = legacyHide
                        ),
                        customFeatureMediaUri = obj.optString("customFeatureMediaUri", "").takeIf { it.isNotBlank() },
                        createdAt = obj.optLong("createdAt", 0L),
                        embedding = emb,
                        mediaKeys = decodeMediaKeysJson(obj.optJSONArray("mediaKeys"))
                    )
                }
            }

            val categoriesList = mutableListOf<BackedUpCategoryRecord>()
            root.optJSONArray("categories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    categoriesList += BackedUpCategoryRecord(
                        id = id,
                        name = name,
                        iconName = obj.optString("iconName", "folder"),
                        colorHex = obj.optString("colorHex", "").takeIf { it.isNotBlank() },
                        isHidden = obj.optBoolean("isHidden", false),
                        isNew = obj.optBoolean("isNew", false),
                        isUserCreated = obj.optBoolean("isUserCreated", id.startsWith("cat_user_")),
                        createdAt = obj.optLong("createdAt", 0L)
                    )
                }
            }

            val collectionsList = mutableListOf<BackedUpCollectionRecord>()
            root.optJSONArray("collections")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    collectionsList += BackedUpCollectionRecord(
                        id = id,
                        name = name,
                        description = obj.optString("description", ""),
                        isHidden = obj.optBoolean("isHidden", false),
                        isPinned = obj.optBoolean("isPinned", false),
                        isNew = obj.optBoolean("isNew", false),
                        createdAt = obj.optLong("createdAt", 0L),
                        updatedAt = obj.optLong("updatedAt", 0L),
                        mediaKeys = decodeMediaKeysJson(obj.optJSONArray("mediaKeys"))
                    )
                }
            }

            val itemMetaList = mutableListOf<BackedUpItemMetadataRecord>()
            root.optJSONArray("itemMetadata")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val fname = obj.optString("filename").takeIf { it.isNotBlank() } ?: continue
                    val tags = mutableListOf<String>()
                    obj.optJSONArray("tags")?.let { tArr ->
                        for (j in 0 until tArr.length()) {
                            val tag = tArr.optString(j).trim()
                            if (tag.isNotEmpty()) tags += tag
                        }
                    }
                    itemMetaList += BackedUpItemMetadataRecord(
                        mediaKey = PortableMediaKey(
                            imageId = obj.optLong("imageId", -1L),
                            filename = fname,
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            dateTakenMs = obj.optLong("dateTakenMs", 0L)
                        ),
                        isFavorite = obj.optBoolean("isFavorite", false),
                        categoryId = obj.optString("categoryId", "").takeIf { it.isNotBlank() },
                        tags = tags
                    )
                }
            }

            val prefsObj = root.optJSONObject("preferences")
            val prefs = if (prefsObj != null) {
                BackedUpPreferencesRecord(
                    themeMode = prefsObj.optString("themeMode", "").takeIf { it.isNotBlank() },
                    gridColumns = if (prefsObj.has("gridColumns")) prefsObj.optInt("gridColumns") else null,
                    autoDetectScreenshots = if (prefsObj.has("autoDetectScreenshots")) prefsObj.optBoolean("autoDetectScreenshots") else null,
                    includeNonScreenshots = if (prefsObj.has("includeNonScreenshots")) prefsObj.optBoolean("includeNonScreenshots") else null,
                    autoIndexNotifications = if (prefsObj.has("autoIndexNotifications")) prefsObj.optBoolean("autoIndexNotifications") else null,
                    notifyOnNewCategories = if (prefsObj.has("notifyOnNewCategories")) prefsObj.optBoolean("notifyOnNewCategories") else null,
                    notifyOnNewScreenshots = if (prefsObj.has("notifyOnNewScreenshots")) prefsObj.optBoolean("notifyOnNewScreenshots") else null,
                    searchHistoryEnabled = if (prefsObj.has("searchHistoryEnabled")) prefsObj.optBoolean("searchHistoryEnabled") else null,
                    ocrSearchEnabled = if (prefsObj.has("ocrSearchEnabled")) prefsObj.optBoolean("ocrSearchEnabled") else null,
                    topicSearchEnabled = if (prefsObj.has("topicSearchEnabled")) prefsObj.optBoolean("topicSearchEnabled") else null,
                    analysisDepth = prefsObj.optString("analysisDepth", "").takeIf { it.isNotBlank() },
                    multiCategoryEnabled = if (prefsObj.has("multiCategoryEnabled")) prefsObj.optBoolean("multiCategoryEnabled") else null,
                    learnFromCorrections = if (prefsObj.has("learnFromCorrections")) prefsObj.optBoolean("learnFromCorrections") else null,
                    allowSimilarityLearning = if (prefsObj.has("allowSimilarityLearning")) prefsObj.optBoolean("allowSimilarityLearning") else null,
                    reviewUncertainClassifications = if (prefsObj.has("reviewUncertainClassifications")) prefsObj.optBoolean("reviewUncertainClassifications") else null,
                    batterySaverMode = if (prefsObj.has("batterySaverMode")) prefsObj.optBoolean("batterySaverMode") else null,
                    analyzeWhileChargingOnly = if (prefsObj.has("analyzeWhileChargingOnly")) prefsObj.optBoolean("analyzeWhileChargingOnly") else null,
                    pauseOnLowBattery = if (prefsObj.has("pauseOnLowBattery")) prefsObj.optBoolean("pauseOnLowBattery") else null,
                    hideAppInRecents = if (prefsObj.has("hideAppInRecents")) prefsObj.optBoolean("hideAppInRecents") else null,
                    shakeToArrangePeople = if (prefsObj.has("shakeToArrangePeople")) prefsObj.optBoolean("shakeToArrangePeople") else null,
                    peopleAvatarScaleFraction = if (prefsObj.has("peopleAvatarScaleFraction")) prefsObj.optDouble("peopleAvatarScaleFraction").toFloat() else null,
                    videoAutoplayEnabled = if (prefsObj.has("videoAutoplayEnabled")) prefsObj.optBoolean("videoAutoplayEnabled") else null,
                    pinnedCollectionItemsJson = prefsObj.optString("pinnedCollectionItemsJson", "").takeIf { it.isNotBlank() }
                )
            } else null

            BackupSnapshot(
                schemaVersion = schemaVersion,
                timestampMs = timestamp,
                appVersion = appVersion,
                people = peopleList,
                categories = categoriesList,
                collections = collectionsList,
                itemMetadata = itemMetaList,
                preferences = prefs
            )
        } catch (_: Exception) {
            null
        }
    }

    class MediaLookupIndex(items: List<ScreenshotItem>) {
        private val byId = items.associateBy { it.id }
        private val byNameAndSize = items.associateBy { it.filename.lowercase(Locale.ROOT) to it.sizeBytes }
        private val byUniqueName = buildMap<String, ScreenshotItem> {
            val grouped = items.groupBy { it.filename.lowercase(Locale.ROOT) }
            for ((name, matches) in grouped) {
                if (matches.size == 1) put(name, matches.first())
            }
        }

        fun resolve(key: PortableMediaKey): ScreenshotItem? {
            if (key.imageId > 0L) {
                byId[key.imageId]?.let { return it }
            }
            val lower = key.filename.lowercase(Locale.ROOT)
            if (lower.isNotBlank() && key.sizeBytes > 0L) {
                byNameAndSize[lower to key.sizeBytes]?.let { return it }
            }
            if (lower.isNotBlank()) {
                byUniqueName[lower]?.let { return it }
            }
            return null
        }
    }

    fun buildPortableKey(item: ScreenshotItem): PortableMediaKey {
        return PortableMediaKey(
            imageId = item.id,
            filename = item.filename,
            sizeBytes = item.sizeBytes,
            dateTakenMs = item.originalDateTaken ?: item.dateAdded
        )
    }

    private fun encodeMediaKeysJson(keys: List<PortableMediaKey>): JSONArray {
        return JSONArray().apply {
            for (k in keys) {
                put(JSONObject().apply {
                    put("imageId", k.imageId)
                    put("filename", k.filename)
                    if (k.sizeBytes > 0L) put("sizeBytes", k.sizeBytes)
                    if (k.dateTakenMs > 0L) put("dateTakenMs", k.dateTakenMs)
                })
            }
        }
    }

    private fun decodeMediaKeysJson(arr: JSONArray?): List<PortableMediaKey> {
        if (arr == null) return emptyList()
        val list = ArrayList<PortableMediaKey>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val imageId = obj.optLong("imageId", -1L)
            val filename = obj.optString("filename", "")
            if (imageId <= 0L && filename.isBlank()) continue
            list += PortableMediaKey(
                imageId = imageId,
                filename = filename,
                sizeBytes = obj.optLong("sizeBytes", 0L),
                dateTakenMs = obj.optLong("dateTakenMs", 0L)
            )
        }
        return list
    }

    private fun encodeFloatArrayBase64(values: FloatArray): String {
        val raw = PersonDao.floatArrayToBytes(values)
        val androidEncoded = runCatching { Base64.encodeToString(raw, Base64.NO_WRAP) }.getOrNull()
        return if (!androidEncoded.isNullOrBlank()) {
            androidEncoded
        } else {
            java.util.Base64.getEncoder().encodeToString(raw)
        }
    }

    private fun decodeFloatArrayBase64(encoded: String): FloatArray {
        if (encoded.isBlank()) return FloatArray(0)
        val androidDecoded = runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull()
        val raw = if (androidDecoded != null && androidDecoded.isNotEmpty()) {
            androidDecoded
        } else {
            runCatching { java.util.Base64.getDecoder().decode(encoded) }.getOrNull()
        } ?: return FloatArray(0)
        return PersonDao.bytesToFloatArray(raw)
    }

    fun writeExternalBackupJson(
        context: Context,
        jsonText: String,
        timestampMs: Long,
        writeTimestampedInternalCopy: Boolean = false
    ): ExternalBackupWriteResult {
        val bytes = jsonText.toByteArray(Charsets.UTF_8)
        val internalDir = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
        val internalPrimaryFile = File(internalDir, EXTERNAL_BACKUP_FILENAME)
        runCatching {
            FileOutputStream(internalPrimaryFile).use { it.write(bytes) }
        }
        val mirrorFile = if (writeTimestampedInternalCopy) {
            val f = File(internalDir, "screenshot_metadata_backup_$timestampMs.json")
            runCatching { FileOutputStream(f).use { it.write(bytes) } }
            f
        } else {
            internalPrimaryFile
        }

        var externalUriString: String? = null
        var externalWritten = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val filesCollection = MediaStore.Files.getContentUri("external")
            val relativeFolder = "${Environment.DIRECTORY_DOCUMENTS}/$EXTERNAL_BACKUP_FOLDER/"
            val existingUri = findOwnedMediaStoreBackupUri(context)
            if (existingUri != null) {
                externalWritten = runCatching {
                    resolver.openOutputStream(existingUri, "wt")?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } != null
                }.getOrDefault(false)
                if (externalWritten) {
                    externalUriString = existingUri.toString()
                }
            }
            if (!externalWritten) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, EXTERNAL_BACKUP_FILENAME)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeFolder)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val insertedUri = runCatching { resolver.insert(filesCollection, values) }.getOrNull()
                if (insertedUri != null) {
                    val ok = runCatching {
                        resolver.openOutputStream(insertedUri, "w")?.use { out ->
                            out.write(bytes)
                            out.flush()
                        } != null
                    }.getOrDefault(false)
                    val clearPending = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    runCatching { resolver.update(insertedUri, clearPending, null, null) }
                    if (ok) {
                        externalWritten = true
                        externalUriString = insertedUri.toString()
                    } else {
                        runCatching { resolver.delete(insertedUri, null, null) }
                    }
                }
            }
        } else {
            val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val extDir = File(docsDir, EXTERNAL_BACKUP_FOLDER).apply { if (!exists()) mkdirs() }
            val extFile = File(extDir, EXTERNAL_BACKUP_FILENAME)
            externalWritten = runCatching {
                FileOutputStream(extFile).use { it.write(bytes) }
                true
            }.getOrDefault(false)
            if (externalWritten) {
                externalUriString = Uri.fromFile(extFile).toString()
            }
        }

        val finalSize = bytes.size.toLong()
        return ExternalBackupWriteResult(
            success = externalWritten || internalPrimaryFile.exists(),
            displayPath = if (externalWritten) EXTERNAL_BACKUP_DISPLAY_PATH else internalPrimaryFile.absolutePath,
            uriString = externalUriString,
            sizeBytes = finalSize,
            timestampMs = timestampMs,
            formattedDate = formatBackupTimestamp(timestampMs),
            internalMirrorFile = mirrorFile
        )
    }

    private fun findOwnedMediaStoreBackupUri(context: Context): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.OWNER_PACKAGE_NAME
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$EXTERNAL_BACKUP_FOLDER%", "glimpse_backup%.json")
        return runCatching {
            context.contentResolver.query(
                filesUri,
                projection,
                selection,
                args,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val ownerCol = c.getColumnIndex(MediaStore.MediaColumns.OWNER_PACKAGE_NAME)
                val pkg = context.packageName
                var fallbackUri: Uri? = null
                while (c.moveToNext()) {
                    val uri = ContentUris.withAppendedId(filesUri, c.getLong(idCol))
                    val owner = if (ownerCol != -1 && !c.isNull(ownerCol)) c.getString(ownerCol) else null
                    if (owner == pkg) return@use uri
                    if (fallbackUri == null) fallbackUri = uri
                }
                fallbackUri
            }
        }.getOrNull()
    }

    fun readBackupJsonText(
        context: Context,
        overrideUriString: String? = null,
        appPreferences: AppPreferences
    ): Triple<String, String?, Long>? {
        val candidateUris = buildList {
            if (!overrideUriString.isNullOrBlank()) add(overrideUriString)
            appPreferences.getExternalBackupDocumentUri()?.let { add(it) }
            findOwnedMediaStoreBackupUri(context)?.let { add(it.toString()) }
        }.distinct()

        for (uriStr in candidateUris) {
            val parsedUri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val text = runCatching {
                context.contentResolver.openInputStream(parsedUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (!text.isNullOrBlank()) {
                val parsed = parseSnapshotJson(text)
                if (parsed != null) {
                    return Triple(text, uriStr, parsed.timestampMs)
                }
            }
        }

        // Direct public Documents fallback (Android <= 9 or OEM accessible external path)
        val legacyExtFile = File(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), EXTERNAL_BACKUP_FOLDER),
            EXTERNAL_BACKUP_FILENAME
        )
        if (legacyExtFile.exists() && legacyExtFile.isFile) {
            val text = runCatching { legacyExtFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) {
                val parsed = parseSnapshotJson(text)
                if (parsed != null) {
                    return Triple(text, Uri.fromFile(legacyExtFile).toString(), parsed.timestampMs)
                }
            }
        }

        // Internal mirror fallback (survives uninstall when user checked Android "Keep app data")
        val internalDir = File(context.filesDir, "backups")
        val latestInternal = internalDir.listFiles { _, name -> name.endsWith(".json") }
            ?.maxByOrNull { it.lastModified() }
        if (latestInternal != null && latestInternal.exists()) {
            val text = runCatching { latestInternal.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) {
                val parsed = parseSnapshotJson(text)
                if (parsed != null) {
                    return Triple(text, null, parsed.timestampMs.takeIf { it > 0L } ?: latestInternal.lastModified())
                }
            }
        }
        return null
    }

    fun inspectExternalBackupStatus(
        context: Context,
        appPreferences: AppPreferences
    ): ExternalBackupSummary {
        val loaded = readBackupJsonText(context = context, appPreferences = appPreferences)
        if (loaded != null) {
            val (jsonText, uriStr, tsMs) = loaded
            val parsed = parseSnapshotJson(jsonText)
            if (parsed != null) {
                val effectiveTs = tsMs.takeIf { it > 0L } ?: parsed.timestampMs
                return ExternalBackupSummary(
                    exists = true,
                    displayPath = EXTERNAL_BACKUP_DISPLAY_PATH,
                    sizeBytes = jsonText.toByteArray(Charsets.UTF_8).size.toLong(),
                    timestampMs = effectiveTs,
                    formattedDate = formatBackupTimestamp(effectiveTs),
                    sourceUriString = uriStr,
                    namedPeopleCount = parsed.people.count { !it.name.isNullOrBlank() },
                    customCollectionsCount = parsed.collections.size,
                    categoriesCount = parsed.categories.count { it.isUserCreated },
                    itemMetadataCount = parsed.itemMetadata.size
                )
            }
        }

        // Fallback to recorded metadata if external file was created by this install
        val lastTs = appPreferences.getLastExternalBackupTimestamp()
        val lastSize = appPreferences.getLastExternalBackupSizeBytes()
        if (lastTs > 0L && lastSize > 0L) {
            return ExternalBackupSummary(
                exists = true,
                displayPath = EXTERNAL_BACKUP_DISPLAY_PATH,
                sizeBytes = lastSize,
                timestampMs = lastTs,
                formattedDate = formatBackupTimestamp(lastTs),
                sourceUriString = appPreferences.getExternalBackupDocumentUri()
            )
        }
        return ExternalBackupSummary(exists = false)
    }

    fun applyPreferencesSnapshot(
        appPreferences: AppPreferences,
        prefs: BackedUpPreferencesRecord
    ) {
        prefs.themeMode?.let { modeStr ->
            runCatching { ThemeMode.valueOf(modeStr) }.getOrNull()?.let { appPreferences.setThemeMode(it) }
        }
        prefs.gridColumns?.let { appPreferences.setGridColumns(it) }
        prefs.autoDetectScreenshots?.let { appPreferences.setAutoDetectScreenshots(it) }
        prefs.includeNonScreenshots?.let { appPreferences.setIncludeNonScreenshots(it) }
        prefs.autoIndexNotifications?.let { appPreferences.setAutoIndexNotifications(it) }
        prefs.notifyOnNewCategories?.let { appPreferences.setNotifyOnNewCategories(it) }
        prefs.notifyOnNewScreenshots?.let { appPreferences.setNotifyOnNewScreenshots(it) }
        prefs.searchHistoryEnabled?.let { appPreferences.setSearchHistoryEnabled(it) }
        prefs.ocrSearchEnabled?.let { appPreferences.setOcrSearchEnabled(it) }
        prefs.topicSearchEnabled?.let { appPreferences.setTopicSearchEnabled(it) }
        prefs.analysisDepth?.let { appPreferences.setAnalysisDepth(it) }
        prefs.multiCategoryEnabled?.let { appPreferences.setMultiCategoryEnabled(it) }
        prefs.learnFromCorrections?.let { appPreferences.setLearnFromCorrections(it) }
        prefs.allowSimilarityLearning?.let { appPreferences.setAllowSimilarityLearning(it) }
        prefs.reviewUncertainClassifications?.let { appPreferences.setReviewUncertainClassifications(it) }
        prefs.batterySaverMode?.let { appPreferences.setBatterySaverMode(it) }
        prefs.analyzeWhileChargingOnly?.let { appPreferences.setAnalyzeWhileChargingOnly(it) }
        prefs.pauseOnLowBattery?.let { appPreferences.setPauseOnLowBattery(it) }
        prefs.hideAppInRecents?.let { appPreferences.setHideAppInRecents(it) }
    }
}
