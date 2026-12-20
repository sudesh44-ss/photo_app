package com.example.photo.engine.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.photo.engine.cloud.B2S3Signer
import com.example.photo.engine.cloud.B2VaultAccount
import com.example.photo.engine.cloud.B2VaultManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

data class RetainedBackupDescriptor(
    val key: String,
    val displayName: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long,
    val uri: Uri? = null,
    val file: File? = null
)

data class BackupPrunePlan(
    val kept: List<RetainedBackupDescriptor>,
    val toDelete: List<RetainedBackupDescriptor>,
    val retainedTotalBytes: Long,
    val reclaimedBytes: Long
)

data class BackupRetentionStatus(
    val retainedCount: Int = 0,
    val retainedTotalBytes: Long = 0L,
    val lastCleanedCount: Int = 0,
    val b2RetainedCount: Int = 0,
    val b2CleanedCount: Int = 0
)

/**
 * Pure, unit-testable Smart Backup Auto-Retention policy (`Keep Latest N`, default `3`, `0 = Keep All`)
 * plus S3 `ListObjectsV2` XML parser for `_app_backups/Glimpse_Backup_*.glimpsebackup`.
 */
object BackupRetentionPolicy {

    const val DEFAULT_RETENTION_LIMIT = 3
    val RETENTION_OPTIONS = listOf(2, 3, 5, 0)
    const val B2_APP_BACKUP_DIR_PREFIX = "_app_backups/"
    const val B2_APP_BACKUP_KEY_PREFIX = "_app_backups/Glimpse_Backup_"

    fun optionLabel(limit: Int): String = when (limit) {
        3 -> "3 (Recommended)"
        0 -> "All"
        else -> limit.toString()
    }

    fun isBackupArchiveFilename(name: String): Boolean {
        val clean = name.trim()
        return clean.startsWith("Glimpse_Backup_", ignoreCase = true) &&
            clean.endsWith(".glimpsebackup", ignoreCase = true)
    }

    fun buildB2BackupObjectKey(timestampMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        return "${B2_APP_BACKUP_KEY_PREFIX}$stamp.glimpsebackup"
    }

    fun computePrunePlan(
        entries: List<RetainedBackupDescriptor>,
        retentionLimit: Int,
        protectedKey: String? = null
    ): BackupPrunePlan {
        val sorted = entries.sortedWith(
            compareByDescending<RetainedBackupDescriptor> { it.lastModifiedMs }
                .thenByDescending { it.key }
        )
        if (retentionLimit <= 0 || sorted.size <= retentionLimit) {
            return BackupPrunePlan(
                kept = sorted,
                toDelete = emptyList(),
                retainedTotalBytes = sorted.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                reclaimedBytes = 0L
            )
        }

        val kept = ArrayList<RetainedBackupDescriptor>(retentionLimit)
        val deleteCandidates = ArrayList<RetainedBackupDescriptor>()
        val protectedEntry = protectedKey?.let { pk -> sorted.firstOrNull { it.key == pk } }

        if (protectedEntry != null) {
            kept += protectedEntry
        }
        for (entry in sorted) {
            if (entry.key == protectedEntry?.key) continue
            if (kept.size < retentionLimit) {
                kept += entry
            } else {
                deleteCandidates += entry
            }
        }
        val finalKept = kept.sortedWith(
            compareByDescending<RetainedBackupDescriptor> { it.lastModifiedMs }
                .thenByDescending { it.key }
        )
        return BackupPrunePlan(
            kept = finalKept,
            toDelete = deleteCandidates,
            retainedTotalBytes = finalKept.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            reclaimedBytes = deleteCandidates.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        )
    }

    fun parseListObjectsV2Xml(xmlText: String): List<RetainedBackupDescriptor> {
        if (xmlText.isBlank()) return emptyList()
        val list = ArrayList<RetainedBackupDescriptor>()
        return runCatching {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = false
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlText.toByteArray(Charsets.UTF_8)))
            val contentsNodes = doc.getElementsByTagName("Contents")
            for (i in 0 until contentsNodes.length) {
                val el = contentsNodes.item(i) as? Element ?: continue
                val key = el.getElementsByTagName("Key").item(0)?.textContent?.trim().orEmpty()
                if (!key.startsWith(B2_APP_BACKUP_KEY_PREFIX, ignoreCase = true) ||
                    !key.endsWith(".glimpsebackup", ignoreCase = true)
                ) continue
                val sizeStr = el.getElementsByTagName("Size").item(0)?.textContent?.trim().orEmpty()
                val modStr = el.getElementsByTagName("LastModified").item(0)?.textContent?.trim().orEmpty()
                val name = key.substringAfterLast('/')
                list += RetainedBackupDescriptor(
                    key = key,
                    displayName = name,
                    lastModifiedMs = parseIsoUtcMillis(modStr),
                    sizeBytes = sizeStr.toLongOrNull() ?: 0L
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun parseIsoUtcMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        val normalized = raw.replace(Regex("\\.\\d+Z$"), "Z")
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ssXXX")
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(normalized)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }
}

data class B2RetentionUploadResult(
    val uploaded: Boolean,
    val verifiedViaHead: Boolean,
    val objectKey: String,
    val retainedCount: Int = 0,
    val prunedCount: Int = 0,
    val message: String
)

/**
 * Executes verified local (MediaStore.Downloads / SAF Tree / app mirror) and Backblaze B2 S3
 * retention pruning so only the newest `N` `.glimpsebackup` archives remain after verified exports.
 */
object BackupRetentionCleaner {

    fun verifyLocalBackupIntegrity(context: Context, uri: Uri, expectedMinBytes: Long): Boolean {
        if (expectedMinBytes <= ArchiveContainerCodec.MAGIC.size + 2L) return false
        return runCatching {
            (context.applicationContext ?: context).contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size < ArchiveContainerCodec.MAGIC.size + 2) return@use false
                val headerOk = bytes.copyOfRange(0, ArchiveContainerCodec.MAGIC.size)
                    .contentEquals(ArchiveContainerCodec.MAGIC)
                if (!headerOk) return@use false
                val flag = bytes[ArchiveContainerCodec.MAGIC.size]
                if (flag == ArchiveContainerCodec.FLAG_GZIP_PLAIN) {
                    // Verify GZIP stream decompresses cleanly
                    ArchiveContainerCodec.unpackContainer(bytes, null).first.isNotEmpty()
                } else {
                    ArchiveContainerCodec.isEncryptedContainer(bytes) &&
                        bytes.size > ArchiveContainerCodec.MAGIC.size + 1 + 16 + 24 + 16
                }
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun inspectLocalRetainedBackups(context: Context): List<RetainedBackupDescriptor> =
        withContext(Dispatchers.IO) {
            queryAllLocalBackupDescriptors(context.applicationContext ?: context)
        }

    suspend fun enforceLocalRetention(
        context: Context,
        newestUri: Uri,
        newestSizeBytes: Long,
        retentionLimit: Int
    ): BackupRetentionStatus = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext ?: context
        if (!verifyLocalBackupIntegrity(appCtx, newestUri, newestSizeBytes)) {
            val current = queryAllLocalBackupDescriptors(appCtx)
            return@withContext BackupRetentionStatus(
                retainedCount = current.size,
                retainedTotalBytes = current.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                lastCleanedCount = 0
            )
        }

        val allBackups = queryAllLocalBackupDescriptors(appCtx)
        val plan = BackupRetentionPolicy.computePrunePlan(
            entries = allBackups,
            retentionLimit = retentionLimit,
            protectedKey = newestUri.toString()
        )

        var deletedCount = 0
        for (target in plan.toDelete) {
            val deleted = deleteLocalDescriptor(appCtx, target)
            if (deleted) deletedCount++
        }

        val surviving = if (deletedCount == plan.toDelete.size) {
            plan.kept
        } else {
            queryAllLocalBackupDescriptors(appCtx)
        }
        BackupRetentionStatus(
            retainedCount = surviving.size,
            retainedTotalBytes = surviving.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            lastCleanedCount = deletedCount
        )
    }

    suspend fun uploadVerifiedAndPruneB2(
        b2VaultManager: B2VaultManager,
        bucket: B2VaultAccount,
        archiveBytes: ByteArray,
        retentionLimit: Int,
        timestampMs: Long = System.currentTimeMillis()
    ): B2RetentionUploadResult = withContext(Dispatchers.IO) {
        val objectKey = BackupRetentionPolicy.buildB2BackupObjectKey(timestampMs)
        val sha256 = B2S3Signer.sha256Hex(archiveBytes)
        val putBuilder = b2VaultManager.buildSignedS3Request(
            bucket = bucket,
            method = "PUT",
            objectKey = objectKey,
            payloadSha256 = sha256
        ) ?: return@withContext B2RetentionUploadResult(
            uploaded = false,
            verifiedViaHead = false,
            objectKey = objectKey,
            message = "Missing Backblaze B2 secret key — saved local .glimpsebackup only."
        )

        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        var uploadedEtag = ""
        val putOk = try {
            val req = putBuilder
                .put(archiveBytes.toRequestBody("application/octet-stream".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    uploadedEtag = resp.header("ETag").orEmpty().trim('"')
                    true
                } else {
                    false
                }
            }
        } catch (_: Throwable) {
            false
        }
        if (!putOk) {
            return@withContext B2RetentionUploadResult(
                uploaded = false,
                verifiedViaHead = false,
                objectKey = objectKey,
                message = "B2 upload failed — saved local backup safely (older B2 backups untouched)."
            )
        }

        // Strict Safety Guarantee: verify upload via HeadObject + ETag/size match BEFORE pruning older backups
        val headBuilder = b2VaultManager.buildSignedS3Request(
            bucket = bucket,
            method = "HEAD",
            objectKey = objectKey
        )
        val headVerified = if (headBuilder != null) {
            try {
                client.newCall(headBuilder.head().build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val headEtag = resp.header("ETag").orEmpty().trim('"')
                    val headLen = resp.header("Content-Length")?.toLongOrNull() ?: archiveBytes.size.toLong()
                    val etagOk = uploadedEtag.isBlank() || headEtag.isBlank() || headEtag == uploadedEtag
                    etagOk && headLen == archiveBytes.size.toLong()
                }
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }

        if (!headVerified) {
            return@withContext B2RetentionUploadResult(
                uploaded = true,
                verifiedViaHead = false,
                objectKey = objectKey,
                message = "Uploaded to ${bucket.label}; skipped B2 cleanup because HEAD verification failed."
            )
        }

        if (retentionLimit <= 0) {
            return@withContext B2RetentionUploadResult(
                uploaded = true,
                verifiedViaHead = true,
                objectKey = objectKey,
                message = "Uploaded & verified copy in ${bucket.label} (Keep All)"
            )
        }

        val listQuery = "list-type=2&prefix=_app_backups%2FGlimpse_Backup_"
        val listBuilder = b2VaultManager.buildSignedS3Request(
            bucket = bucket,
            method = "GET",
            objectKey = "",
            query = listQuery
        )
        val listedXml = if (listBuilder != null) {
            try {
                client.newCall(listBuilder.get().build()).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            } catch (_: Throwable) {
                ""
            }
        } else {
            ""
        }

        val b2Backups = BackupRetentionPolicy.parseListObjectsV2Xml(listedXml)
        val plan = BackupRetentionPolicy.computePrunePlan(
            entries = b2Backups,
            retentionLimit = retentionLimit,
            protectedKey = objectKey
        )
        var b2Pruned = 0
        for (oldObj in plan.toDelete) {
            val delBuilder = b2VaultManager.buildSignedS3Request(
                bucket = bucket,
                method = "DELETE",
                objectKey = oldObj.key
            ) ?: continue
            val ok = try {
                client.newCall(delBuilder.delete().build()).execute().use { it.isSuccessful }
            } catch (_: Throwable) {
                false
            }
            if (ok) b2Pruned++
        }

        val cleanMsg = if (b2Pruned > 0) " · pruned $b2Pruned older B2 archive(s)" else ""
        B2RetentionUploadResult(
            uploaded = true,
            verifiedViaHead = true,
            objectKey = objectKey,
            retainedCount = plan.kept.size.coerceAtLeast(1),
            prunedCount = b2Pruned,
            message = "Uploaded & verified in ${bucket.label}$cleanMsg"
        )
    }

    private fun queryAllLocalBackupDescriptors(context: Context): List<RetainedBackupDescriptor> {
        val results = LinkedHashMap<String, RetainedBackupDescriptor>()

        // 1. Query MediaStore.Downloads (API 29+) for Glimpse-created Glimpse_Backup_*.glimpsebackup files
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cols = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.DATE_MODIFIED,
                MediaStore.Downloads.SIZE
            )
            runCatching {
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    cols,
                    "${MediaStore.Downloads.DISPLAY_NAME} LIKE ? AND ${MediaStore.Downloads.IS_TRASHED} = 0",
                    arrayOf("Glimpse_Backup_%.glimpsebackup"),
                    "${MediaStore.Downloads.DATE_MODIFIED} DESC"
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val name = c.getString(1).orEmpty()
                        if (!BackupRetentionPolicy.isBackupArchiveFilename(name)) continue
                        val modSec = c.getLong(2)
                        val size = c.getLong(3)
                        val uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                        results[uri.toString()] = RetainedBackupDescriptor(
                            key = uri.toString(),
                            displayName = name,
                            lastModifiedMs = modSec * 1000L,
                            sizeBytes = size,
                            uri = uri
                        )
                    }
                }
            }
        }

        // 2. Query any persisted SAF folder tree URIs held by Glimpse
        runCatching {
            val persisted = context.contentResolver.persistedUriPermissions
            for (perm in persisted) {
                if (!perm.isWritePermission) continue
                val treeUri = perm.uri
                if (!DocumentsContract.isTreeUri(treeUri)) continue
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                context.contentResolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                        DocumentsContract.Document.COLUMN_SIZE
                    ),
                    null,
                    null,
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val childId = c.getString(0).orEmpty()
                        val name = c.getString(1).orEmpty()
                        if (!BackupRetentionPolicy.isBackupArchiveFilename(name)) continue
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        results[childUri.toString()] = RetainedBackupDescriptor(
                            key = childUri.toString(),
                            displayName = name,
                            lastModifiedMs = c.getLong(2),
                            sizeBytes = c.getLong(3),
                            uri = childUri
                        )
                    }
                }
            }
        }

        // 3. Query internal app-owned archive directory if present
        val internalDir = File(context.filesDir, "app_backups")
        if (internalDir.exists()) {
            internalDir.listFiles { _, name -> BackupRetentionPolicy.isBackupArchiveFilename(name) }
                ?.forEach { f ->
                    results[f.absolutePath] = RetainedBackupDescriptor(
                        key = f.absolutePath,
                        displayName = f.name,
                        lastModifiedMs = f.lastModified(),
                        sizeBytes = f.length(),
                        file = f
                    )
                }
        }

        return results.values.sortedWith(
            compareByDescending<RetainedBackupDescriptor> { it.lastModifiedMs }
                .thenByDescending { it.key }
        )
    }

    private fun deleteLocalDescriptor(context: Context, entry: RetainedBackupDescriptor): Boolean {
        entry.file?.let { f ->
            return runCatching { f.delete() }.getOrDefault(false)
        }
        val uri = entry.uri ?: return false
        val deletedDoc = runCatching {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else {
                false
            }
        }.getOrDefault(false)
        if (deletedDoc) return true
        return runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
    }
}
