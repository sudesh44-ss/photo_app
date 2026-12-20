package com.example.photo.engine.backup

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.photo.BuildConfig
import com.example.photo.data.AppPreferences
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.engine.cloud.B2S3Signer
import com.example.photo.engine.cloud.B2VaultAccount
import com.example.photo.engine.cloud.B2VaultManager
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.vault.XChaCha20Poly1305Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class GlimpseBackupSelection(
    val includeSettings: Boolean = true,
    val includePeopleAndFaces: Boolean = true,
    val includeAiAndPlacesIndex: Boolean = true,
    val includeCloudAndTakeoutLinks: Boolean = true
) {
    val hasAnySelected: Boolean
        get() = includeSettings || includePeopleAndFaces || includeAiAndPlacesIndex || includeCloudAndTakeoutLinks
}

data class BackupCategoryStats(
    val settingsKeysCount: Int = 0,
    val peopleCount: Int = 0,
    val faceLinksCount: Int = 0,
    val analyzedMediaCount: Int = 0,
    val ocrCount: Int = 0,
    val placesCount: Int = 0,
    val duplicatesCount: Int = 0,
    val collectionsCount: Int = 0,
    val cloudLinksCount: Int = 0,
    val settingsEstimatedBytes: Long = 15L * 1024L,
    val peopleEstimatedBytes: Long = 0L,
    val aiEstimatedBytes: Long = 0L,
    val cloudEstimatedBytes: Long = 0L
) {
    fun totalEstimatedBytes(selection: GlimpseBackupSelection): Long {
        var total = 1024L // archive header & container overhead
        if (selection.includeSettings) total += settingsEstimatedBytes
        if (selection.includePeopleAndFaces) total += peopleEstimatedBytes
        if (selection.includeAiAndPlacesIndex) total += aiEstimatedBytes
        if (selection.includeCloudAndTakeoutLinks) total += cloudEstimatedBytes
        return total
    }
}

data class GlimpseBackupPreview(
    val uriString: String? = null,
    val requiresPassword: Boolean = false,
    val isEncryptedArchive: Boolean = false,
    val wrongPassword: Boolean = false,
    val corrupted: Boolean = false,
    val errorMessage: String? = null,
    val createdAtMs: Long = 0L,
    val appVersion: String = "",
    val hasSettings: Boolean = false,
    val settingsCount: Int = 0,
    val hasPeopleAndFaces: Boolean = false,
    val peopleCount: Int = 0,
    val faceLinksCount: Int = 0,
    val hasAiAndPlacesIndex: Boolean = false,
    val aiMediaCount: Int = 0,
    val ocrCount: Int = 0,
    val placesCount: Int = 0,
    val duplicatesCount: Int = 0,
    val collectionsCount: Int = 0,
    val hasCloudAndTakeoutLinks: Boolean = false,
    val cloudLinksCount: Int = 0,
    val archiveBytesSize: Long = 0L
) {
    val canInspectSummary: Boolean
        get() = !corrupted && !wrongPassword && (!requiresPassword || hasSettings || hasPeopleAndFaces || hasAiAndPlacesIndex || hasCloudAndTakeoutLinks)
}

data class GlimpsePortableBackupExportResult(
    val success: Boolean,
    val archiveSizeBytes: Long = 0L,
    val encrypted: Boolean = false,
    val b2Uploaded: Boolean = false,
    val b2UploadMessage: String? = null,
    val errorMessage: String? = null,
    val localRetainedCount: Int = 0,
    val localRetainedTotalBytes: Long = 0L,
    val localCleanedCount: Int = 0,
    val b2PrunedCount: Int = 0,
    val fileName: String = "",
    val displayLocation: String = "",
    val shareUri: Uri? = null
)

data class BackupShareIntentSpec(
    val action: String,
    val mimeType: String,
    val shareUri: Uri,
    val fileName: String,
    val flags: Int
)

object BackupShareHelper {
    const val BACKUP_MIME_TYPE = "application/octet-stream"

    fun buildShareBackupIntentSpec(shareUri: Uri, fileName: String): BackupShareIntentSpec {
        return BackupShareIntentSpec(
            action = Intent.ACTION_SEND,
            mimeType = BACKUP_MIME_TYPE,
            shareUri = shareUri,
            fileName = fileName,
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    }

    fun buildShareBackupSendIntent(shareUri: Uri, fileName: String): Intent {
        val spec = buildShareBackupIntentSpec(shareUri, fileName)
        return Intent(spec.action).apply {
            type = spec.mimeType
            putExtra(Intent.EXTRA_STREAM, spec.shareUri)
            putExtra(Intent.EXTRA_SUBJECT, spec.fileName)
            putExtra(Intent.EXTRA_TITLE, spec.fileName)
            clipData = ClipData.newRawUri(spec.fileName, spec.shareUri)
            addFlags(spec.flags)
        }
    }

    fun launchShareToCloudChooser(context: Context, shareUri: Uri, fileName: String): Boolean {
        return runCatching {
            val sendIntent = buildShareBackupSendIntent(shareUri, fileName)
            val chooser = Intent.createChooser(sendIntent, "Save Backup to Cloud").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}

data class GlimpsePortableRestoreResult(
    val success: Boolean,
    val errorMessage: String? = null,
    val restoredSettingsCount: Int = 0,
    val restoredPeopleCount: Int = 0,
    val relinkedMediaCount: Int = 0,
    val ocrRestoredCount: Int = 0,
    val placesRestoredCount: Int = 0,
    val duplicatesRestoredCount: Int = 0,
    val cloudAccountsRestoredCount: Int = 0
)

data class MediaSignatureCandidate(
    val id: Long,
    val relativePath: String,
    val displayName: String,
    val filePath: String,
    val sizeBytes: Long,
    val dateTakenMs: Long,
    val sha256Hash: String? = null,
    val partialHash: String? = null
)

class ArchivePasswordRequiredException : Exception("Passphrase required to unlock encrypted .glimpsebackup archive")
class ArchiveInvalidPasswordException : Exception("Incorrect passphrase or tampered .glimpsebackup archive")
class ArchiveCorruptedException(message: String) : Exception(message)

/**
 * Pure binary `.glimpsebackup` container codec supporting compressed plaintext GZIP JSON (`0x00`)
 * or GZIP + RFC 8439 **XChaCha20-Poly1305** AEAD (`0x01`) with `PBKDF2WithHmacSHA256` (`120,000` iter).
 */
object ArchiveContainerCodec {
    val MAGIC = "GLIMPSEBKUP1".toByteArray(Charsets.US_ASCII) // 12 bytes
    const val FLAG_GZIP_PLAIN: Byte = 0x00
    const val FLAG_GZIP_XCHACHA20: Byte = 0x01

    fun defaultBackupFilename(nowMs: Long = System.currentTimeMillis()): String {
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
        return "Glimpse_Backup_$dateStr.glimpsebackup"
    }

    fun isEncryptedContainer(containerBytes: ByteArray): Boolean {
        if (containerBytes.size <= MAGIC.size) return false
        val magic = containerBytes.copyOfRange(0, MAGIC.size)
        return magic.contentEquals(MAGIC) && containerBytes[MAGIC.size] == FLAG_GZIP_XCHACHA20
    }

    fun packContainer(
        jsonUtf8Bytes: ByteArray,
        password: CharArray? = null,
        random: SecureRandom = SecureRandom()
    ): ByteArray {
        val compressed = gzipCompress(jsonUtf8Bytes)
        val useEncryption = password != null && password.isNotEmpty()
        val flag = if (useEncryption) FLAG_GZIP_XCHACHA20 else FLAG_GZIP_PLAIN
        val aad = MAGIC + byteArrayOf(flag)

        if (!useEncryption) {
            return ByteArrayOutputStream(aad.size + compressed.size).apply {
                write(aad)
                write(compressed)
            }.toByteArray()
        }

        val salt = ByteArray(XChaCha20Poly1305Cipher.SALT_SIZE_BYTES).also { random.nextBytes(it) }
        val nonce = ByteArray(XChaCha20Poly1305Cipher.NONCE_SIZE_BYTES).also { random.nextBytes(it) }
        val key = XChaCha20Poly1305Cipher.deriveKey256(password!!, salt)
        val cipherAndTag = try {
            XChaCha20Poly1305Cipher.encrypt(
                key32 = key,
                nonce24 = nonce,
                plaintext = compressed,
                aad = aad
            )
        } finally {
            key.fill(0)
        }

        return ByteArrayOutputStream(aad.size + salt.size + nonce.size + cipherAndTag.size).apply {
            write(aad)
            write(salt)
            write(nonce)
            write(cipherAndTag)
        }.toByteArray()
    }

    fun unpackContainer(
        containerBytes: ByteArray,
        password: CharArray? = null
    ): Pair<ByteArray, Boolean> {
        if (containerBytes.size <= MAGIC.size + 1) {
            throw ArchiveCorruptedException("Archive file is too small or empty")
        }
        val magic = containerBytes.copyOfRange(0, MAGIC.size)
        if (!magic.contentEquals(MAGIC)) {
            throw ArchiveCorruptedException("Unrecognized .glimpsebackup file header")
        }
        val flag = containerBytes[MAGIC.size]
        val aad = MAGIC + byteArrayOf(flag)
        return when (flag) {
            FLAG_GZIP_PLAIN -> {
                val compressed = containerBytes.copyOfRange(MAGIC.size + 1, containerBytes.size)
                try {
                    gzipDecompress(compressed) to false
                } catch (t: Throwable) {
                    throw ArchiveCorruptedException("Corrupted archive compression stream: ${t.message}")
                }
            }
            FLAG_GZIP_XCHACHA20 -> {
                if (password == null || password.isEmpty()) {
                    throw ArchivePasswordRequiredException()
                }
                val minLen = aad.size + XChaCha20Poly1305Cipher.SALT_SIZE_BYTES +
                    XChaCha20Poly1305Cipher.NONCE_SIZE_BYTES + XChaCha20Poly1305Cipher.TAG_SIZE_BYTES
                if (containerBytes.size <= minLen) {
                    throw ArchiveCorruptedException("Truncated encrypted .glimpsebackup archive")
                }
                var pos = aad.size
                val salt = containerBytes.copyOfRange(pos, pos + XChaCha20Poly1305Cipher.SALT_SIZE_BYTES)
                pos += XChaCha20Poly1305Cipher.SALT_SIZE_BYTES
                val nonce = containerBytes.copyOfRange(pos, pos + XChaCha20Poly1305Cipher.NONCE_SIZE_BYTES)
                pos += XChaCha20Poly1305Cipher.NONCE_SIZE_BYTES
                val cipherAndTag = containerBytes.copyOfRange(pos, containerBytes.size)

                val key = XChaCha20Poly1305Cipher.deriveKey256(password, salt)
                val decrypted = try {
                    XChaCha20Poly1305Cipher.decrypt(
                        key32 = key,
                        nonce24 = nonce,
                        ciphertextAndTag = cipherAndTag,
                        aad = aad
                    )
                } catch (_: SecurityException) {
                    throw ArchiveInvalidPasswordException()
                } finally {
                    key.fill(0)
                }
                try {
                    gzipDecompress(decrypted) to true
                } catch (t: Throwable) {
                    throw ArchiveCorruptedException("Corrupted decrypted archive stream: ${t.message}")
                }
            }
            else -> throw ArchiveCorruptedException("Unsupported archive flag: $flag")
        }
    }

    private fun gzipCompress(raw: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream(raw.size / 2 + 64)
        GZIPOutputStream(bos).use { it.write(raw) }
        return bos.toByteArray()
    }

    private fun gzipDecompress(compressed: ByteArray): ByteArray {
        return GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
    }
}

/**
 * Pure zero-reprocess content-signature matcher re-linking backed-up AI annotations, faces,
 * OCR text, and GPS Places onto live device MediaStore records using
 * `(RELATIVE_PATH + DISPLAY_NAME + SIZE + DATE_TAKEN)` + partial file-hash fallback.
 */
class SmartMediaSignatureMatcher(
    candidates: List<MediaSignatureCandidate>
) {
    private val byFullComposite = HashMap<String, MediaSignatureCandidate>(candidates.size * 2)
    private val byNameSizeDate = HashMap<String, MediaSignatureCandidate>(candidates.size * 2)
    private val bySha256 = HashMap<String, MediaSignatureCandidate>(candidates.size)
    private val byPartialHash = HashMap<String, MediaSignatureCandidate>(candidates.size)
    private val byUniqueNameSize = HashMap<String, MediaSignatureCandidate?>()

    init {
        for (c in candidates) {
            val cleanName = c.displayName.trim().lowercase(Locale.ROOT)
            val cleanRel = normalizeRelativePath(c.relativePath)
            if (cleanRel.isNotBlank() && cleanName.isNotBlank()) {
                byFullComposite["$cleanRel|$cleanName|${c.sizeBytes}|${c.dateTakenMs}"] = c
            }
            if (cleanName.isNotBlank() && c.sizeBytes > 0L) {
                byNameSizeDate["$cleanName|${c.sizeBytes}|${c.dateTakenMs}"] = c
                val nameSizeKey = "$cleanName|${c.sizeBytes}"
                if (nameSizeKey !in byUniqueNameSize) {
                    byUniqueNameSize[nameSizeKey] = c
                } else {
                    byUniqueNameSize[nameSizeKey] = null
                }
            }
            c.sha256Hash?.takeIf { it.isNotBlank() }?.let { hash ->
                bySha256[hash.lowercase(Locale.ROOT)] = c
            }
            val pHash = c.partialHash ?: computePartialFileSignature(c.filePath)
            pHash?.takeIf { it.isNotBlank() }?.let { byPartialHash[it] = c }
        }
    }

    fun resolve(
        relativePath: String,
        displayName: String,
        sizeBytes: Long,
        dateTakenMs: Long,
        sha256Hash: String? = null,
        partialHash: String? = null
    ): MediaSignatureCandidate? {
        val cleanName = displayName.trim().lowercase(Locale.ROOT)
        val cleanRel = normalizeRelativePath(relativePath)
        if (cleanRel.isNotBlank() && cleanName.isNotBlank()) {
            byFullComposite["$cleanRel|$cleanName|$sizeBytes|$dateTakenMs"]?.let { return it }
        }
        if (cleanName.isNotBlank() && sizeBytes > 0L) {
            byNameSizeDate["$cleanName|$sizeBytes|$dateTakenMs"]?.let { return it }
        }
        sha256Hash?.takeIf { it.isNotBlank() }?.let { h ->
            bySha256[h.lowercase(Locale.ROOT)]?.let { return it }
        }
        partialHash?.takeIf { it.isNotBlank() }?.let { ph ->
            byPartialHash[ph]?.let { return it }
        }
        if (cleanName.isNotBlank() && sizeBytes > 0L) {
            byUniqueNameSize["$cleanName|$sizeBytes"]?.let { return it }
        }
        return null
    }

    companion object {
        fun normalizeRelativePath(path: String?): String {
            return path.orEmpty()
                .replace('\\', '/')
                .trim()
                .trim('/')
                .lowercase(Locale.ROOT)
        }

        /**
         * Fast 4 KB head + 4 KB tail + byte-length SHA-256 partial fingerprint for moved files.
         */
        fun computePartialFileSignature(filePath: String?): String? {
            val clean = filePath?.takeIf { it.isNotBlank() } ?: return null
            val f = File(clean)
            if (!f.exists() || !f.isFile || !f.canRead()) return null
            val len = f.length()
            if (len <= 0L) return null
            return runCatching {
                val md = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(4096)
                RandomAccessFile(f, "r").use { raf ->
                    val headRead = raf.read(buf).coerceAtLeast(0)
                    if (headRead > 0) md.update(buf, 0, headRead)
                    if (len > 4096L) {
                        raf.seek((len - 4096L).coerceAtLeast(0L))
                        val tailRead = raf.read(buf).coerceAtLeast(0)
                        if (tailRead > 0) md.update(buf, 0, tailRead)
                    }
                }
                md.update(len.toString().toByteArray(Charsets.US_ASCII))
                md.digest().joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }
    }
}

/**
 * Orchestrates live size estimation, WAL checkpointed JSON serialization, XChaCha20-Poly1305 encryption,
 * preview inspection, optional Backblaze B2 upload, and atomic Zero-Reprocess SQLite + DataStore restore.
 */
object GlimpsePortableBackupEngine {

    const val BACKUP_SCHEMA_VERSION = 3
    private const val B2_APP_BACKUP_OBJECT_KEY = "_glimpse_app_backup.glimpsebackup"

    suspend fun computeCategoryStats(
        context: Context,
        userPreferencesRepository: UserPreferencesRepository,
        appPreferences: AppPreferences
    ): BackupCategoryStats = withContext(Dispatchers.IO) {
        val db = PhotoDatabaseHelper.getInstance(context.applicationContext).readableDatabase
        val dsArr = runCatching { userPreferencesRepository.exportAllDataStoreJson() }.getOrDefault(JSONArray())
        val spArr = runCatching { appPreferences.exportAllSharedPreferencesJson() }.getOrDefault(JSONArray())
        val settingsCount = dsArr.length() + spArr.length()

        val peopleCount = queryScalarInt(db, "SELECT COUNT(*) FROM people;")
        val faceLinksCount = queryScalarInt(db, "SELECT COUNT(*) FROM image_people;") +
            queryScalarInt(db, "SELECT COUNT(*) FROM face_exemplars;")
        val analyzedCount = queryScalarInt(db, "SELECT COUNT(*) FROM images WHERE status = 'COMPLETED';")
        val ocrCount = queryScalarInt(db, "SELECT COUNT(*) FROM ocr_data;")
        val placesCount = queryScalarInt(db, "SELECT COUNT(*) FROM media_locations;")
        val duplicatesCount = queryScalarInt(db, "SELECT COUNT(*) FROM duplicate_clusters;")
        val collectionsCount = queryScalarInt(db, "SELECT COUNT(*) FROM collections WHERE is_auto = 0;")
        val cloudLinksCount = queryScalarInt(db, "SELECT COUNT(*) FROM connected_google_accounts;") +
            queryScalarInt(db, "SELECT COUNT(*) FROM b2_vault_accounts;") +
            queryScalarInt(db, "SELECT COUNT(*) FROM cloud_media WHERE source_type != 'GOOGLE_PICKER' OR is_favorite = 1;")

        val settingsBytes = maxOf(4L * 1024L, (dsArr.toString().length + spArr.toString().length).toLong() / 2L + 2048L)
        val peopleBytes = if (peopleCount == 0 && faceLinksCount == 0) 0L else (peopleCount * 950L + faceLinksCount * 140L).coerceAtLeast(16L * 1024L)
        val aiBytes = if (analyzedCount == 0 && ocrCount == 0 && placesCount == 0) 0L else (analyzedCount * 220L + ocrCount * 260L + placesCount * 90L + duplicatesCount * 70L + collectionsCount * 180L).coerceAtLeast(24L * 1024L)
        val cloudBytes = if (cloudLinksCount == 0) 0L else (cloudLinksCount * 180L + 4096L)

        BackupCategoryStats(
            settingsKeysCount = settingsCount,
            peopleCount = peopleCount,
            faceLinksCount = faceLinksCount,
            analyzedMediaCount = analyzedCount,
            ocrCount = ocrCount,
            placesCount = placesCount,
            duplicatesCount = duplicatesCount,
            collectionsCount = collectionsCount,
            cloudLinksCount = cloudLinksCount,
            settingsEstimatedBytes = settingsBytes,
            peopleEstimatedBytes = peopleBytes,
            aiEstimatedBytes = aiBytes,
            cloudEstimatedBytes = cloudBytes
        )
    }

    suspend fun loadRetentionStatus(context: Context): BackupRetentionStatus = withContext(Dispatchers.IO) {
        val local = BackupRetentionCleaner.inspectLocalRetainedBackups(context)
        BackupRetentionStatus(
            retainedCount = local.size,
            retainedTotalBytes = local.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            lastCleanedCount = 0
        )
    }

    suspend fun exportPortableArchive(
        context: Context,
        destinationUri: Uri,
        selection: GlimpseBackupSelection,
        userPreferencesRepository: UserPreferencesRepository,
        appPreferences: AppPreferences,
        b2VaultManager: B2VaultManager? = null,
        password: String? = null,
        alsoUploadToB2: Boolean = false,
        retentionLimit: Int = BackupRetentionPolicy.DEFAULT_RETENTION_LIMIT
    ): GlimpsePortableBackupExportResult = withContext(Dispatchers.IO) {
        if (!selection.hasAnySelected) {
            return@withContext GlimpsePortableBackupExportResult(
                success = false,
                errorMessage = "Select at least one backup category."
            )
        }
        val cleanPassword = password?.takeIf { it.isNotEmpty() }
        if (cleanPassword != null && cleanPassword.length < 4) {
            return@withContext GlimpsePortableBackupExportResult(
                success = false,
                errorMessage = "Password must be at least 4 characters."
            )
        }

        val appCtx = context.applicationContext ?: context
        val db = PhotoDatabaseHelper.getInstance(appCtx).writableDatabase
        // Checkpoint Room/SQLite WAL so every recent transaction is flushed cleanly before reading
        runCatching {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE);", null).close()
        }

        val root = JSONObject().apply {
            put("schema_version", BACKUP_SCHEMA_VERSION)
            put("created_at_ms", System.currentTimeMillis())
            put("app_version", BuildConfig.VERSION_NAME)
        }

        if (selection.includeSettings) {
            root.put(
                "settings",
                JSONObject().apply {
                    put("datastore", userPreferencesRepository.exportAllDataStoreJson())
                    put("shared_prefs", appPreferences.exportAllSharedPreferencesJson())
                }
            )
        }

        if (selection.includePeopleAndFaces) {
            root.put("people_and_faces", exportPeopleAndFacesJson(db))
        }

        if (selection.includeAiAndPlacesIndex) {
            root.put("ai_and_places", exportAiAndPlacesJson(db))
        }

        if (selection.includeCloudAndTakeoutLinks) {
            root.put("cloud_and_takeout", exportCloudAndTakeoutJson(db))
        }

        val passwordChars = cleanPassword?.toCharArray()
        val archiveBytes = try {
            ArchiveContainerCodec.packContainer(
                jsonUtf8Bytes = root.toString().toByteArray(Charsets.UTF_8),
                password = passwordChars
            )
        } finally {
            passwordChars?.fill('\u0000')
        }

        val wrote = runCatching {
            appCtx.contentResolver.openOutputStream(destinationUri, "w")?.use { out ->
                out.write(archiveBytes)
                out.flush()
            } ?: error("Cannot open output stream for $destinationUri")
        }
        if (wrote.isFailure) {
            return@withContext GlimpsePortableBackupExportResult(
                success = false,
                errorMessage = wrote.exceptionOrNull()?.localizedMessage ?: "Failed to write .glimpsebackup file"
            )
        }

        val localRetention = BackupRetentionCleaner.enforceLocalRetention(
            context = appCtx,
            newestUri = destinationUri,
            newestSizeBytes = archiveBytes.size.toLong(),
            retentionLimit = retentionLimit
        )

        val resolvedName = resolveDisplayName(appCtx, destinationUri)
            ?: ArchiveContainerCodec.defaultBackupFilename()
        val displayLocation = resolveDisplayLocation(destinationUri, resolvedName)
        val fileProviderShareUri = stageFileProviderBackupCopy(appCtx, resolvedName, archiveBytes) ?: destinationUri

        var b2Uploaded = false
        var b2Msg: String? = null
        var b2PrunedCount = 0
        if (alsoUploadToB2 && b2VaultManager != null) {
            val activeBucket = b2VaultManager.getActiveBucket()
            if (activeBucket != null) {
                val b2Res = BackupRetentionCleaner.uploadVerifiedAndPruneB2(
                    b2VaultManager = b2VaultManager,
                    bucket = activeBucket,
                    archiveBytes = archiveBytes,
                    retentionLimit = retentionLimit
                )
                b2Uploaded = b2Res.uploaded
                b2Msg = b2Res.message
                b2PrunedCount = b2Res.prunedCount
            } else {
                b2Msg = "No active Backblaze B2 vault connected."
            }
        }

        GlimpsePortableBackupExportResult(
            success = true,
            archiveSizeBytes = archiveBytes.size.toLong(),
            encrypted = cleanPassword != null,
            b2Uploaded = b2Uploaded,
            b2UploadMessage = b2Msg,
            localRetainedCount = localRetention.retainedCount,
            localRetainedTotalBytes = localRetention.retainedTotalBytes,
            localCleanedCount = localRetention.lastCleanedCount,
            b2PrunedCount = b2PrunedCount,
            fileName = resolvedName,
            displayLocation = displayLocation,
            shareUri = fileProviderShareUri
        )
    }

    suspend fun inspectPortableArchive(
        context: Context,
        sourceUri: Uri,
        password: String? = null
    ): GlimpseBackupPreview = withContext(Dispatchers.IO) {
        val rawBytes = runCatching {
            (context.applicationContext ?: context).contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext GlimpseBackupPreview(
            uriString = sourceUri.toString(),
            corrupted = true,
            errorMessage = "Unable to read selected backup file."
        )

        val encrypted = ArchiveContainerCodec.isEncryptedContainer(rawBytes)
        val passChars = password?.takeIf { it.isNotEmpty() }?.toCharArray()
        val decodedJson = try {
            val (jsonBytes, _) = ArchiveContainerCodec.unpackContainer(rawBytes, passChars)
            JSONObject(String(jsonBytes, Charsets.UTF_8))
        } catch (_: ArchivePasswordRequiredException) {
            return@withContext GlimpseBackupPreview(
                uriString = sourceUri.toString(),
                requiresPassword = true,
                isEncryptedArchive = true,
                archiveBytesSize = rawBytes.size.toLong()
            )
        } catch (_: ArchiveInvalidPasswordException) {
            return@withContext GlimpseBackupPreview(
                uriString = sourceUri.toString(),
                requiresPassword = true,
                isEncryptedArchive = true,
                wrongPassword = true,
                errorMessage = "Incorrect password.",
                archiveBytesSize = rawBytes.size.toLong()
            )
        } catch (t: Throwable) {
            return@withContext GlimpseBackupPreview(
                uriString = sourceUri.toString(),
                corrupted = true,
                errorMessage = t.localizedMessage ?: "Invalid .glimpsebackup archive.",
                archiveBytesSize = rawBytes.size.toLong()
            )
        } finally {
            passChars?.fill('\u0000')
        }

        val settingsObj = decodedJson.optJSONObject("settings")
        val settingsCount = (settingsObj?.optJSONArray("datastore")?.length() ?: 0) +
            (settingsObj?.optJSONArray("shared_prefs")?.length() ?: 0)
        val peopleObj = decodedJson.optJSONObject("people_and_faces")
        val peopleCount = peopleObj?.optJSONArray("people")?.length() ?: 0
        val faceLinksCount = (peopleObj?.optJSONArray("image_people")?.length() ?: 0) +
            (peopleObj?.optJSONArray("face_exemplars")?.length() ?: 0)
        val aiObj = decodedJson.optJSONObject("ai_and_places")
        val aiMediaArr = aiObj?.optJSONArray("media_items")
        val aiMediaCount = aiMediaArr?.length() ?: 0
        var ocrCount = 0
        var placesCount = 0
        if (aiMediaArr != null) {
            for (i in 0 until aiMediaArr.length()) {
                val m = aiMediaArr.optJSONObject(i) ?: continue
                if (m.has("ocr")) ocrCount++
                if (m.has("location")) placesCount++
            }
        }
        val dupCount = aiObj?.optJSONArray("duplicate_clusters")?.length() ?: 0
        val colsCount = aiObj?.optJSONArray("collections")?.length() ?: 0

        val cloudObj = decodedJson.optJSONObject("cloud_and_takeout")
        val cloudCount = (cloudObj?.optJSONArray("google_accounts")?.length() ?: 0) +
            (cloudObj?.optJSONArray("b2_buckets")?.length() ?: 0) +
            (cloudObj?.optJSONArray("cloud_media")?.length() ?: 0)

        GlimpseBackupPreview(
            uriString = sourceUri.toString(),
            requiresPassword = false,
            isEncryptedArchive = encrypted,
            createdAtMs = decodedJson.optLong("created_at_ms", 0L),
            appVersion = decodedJson.optString("app_version", ""),
            hasSettings = settingsObj != null,
            settingsCount = settingsCount,
            hasPeopleAndFaces = peopleObj != null,
            peopleCount = peopleCount,
            faceLinksCount = faceLinksCount,
            hasAiAndPlacesIndex = aiObj != null,
            aiMediaCount = aiMediaCount,
            ocrCount = ocrCount,
            placesCount = placesCount,
            duplicatesCount = dupCount,
            collectionsCount = colsCount,
            hasCloudAndTakeoutLinks = cloudObj != null,
            cloudLinksCount = cloudCount,
            archiveBytesSize = rawBytes.size.toLong()
        )
    }

    suspend fun restorePortableArchive(
        context: Context,
        sourceUri: Uri,
        selection: GlimpseBackupSelection,
        userPreferencesRepository: UserPreferencesRepository,
        appPreferences: AppPreferences,
        password: String? = null
    ): GlimpsePortableRestoreResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext ?: context
        val rawBytes = runCatching {
            appCtx.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext GlimpsePortableRestoreResult(
            success = false,
            errorMessage = "Could not open .glimpsebackup file."
        )

        val passChars = password?.takeIf { it.isNotEmpty() }?.toCharArray()
        val root = try {
            val (jsonBytes, _) = ArchiveContainerCodec.unpackContainer(rawBytes, passChars)
            JSONObject(String(jsonBytes, Charsets.UTF_8))
        } catch (t: Throwable) {
            return@withContext GlimpsePortableRestoreResult(
                success = false,
                errorMessage = t.localizedMessage ?: "Failed to decrypt or parse backup archive."
            )
        } finally {
            passChars?.fill('\u0000')
        }

        // Atomic validation passed — now apply requested categories
        var restoredSettings = 0
        if (selection.includeSettings) {
            root.optJSONObject("settings")?.let { s ->
                s.optJSONArray("datastore")?.let { dsArr ->
                    restoredSettings += userPreferencesRepository.restoreAllDataStoreJson(dsArr)
                }
                s.optJSONArray("shared_prefs")?.let { spArr ->
                    restoredSettings += appPreferences.restoreAllSharedPreferencesJson(spArr)
                }
            }
        }

        val db = PhotoDatabaseHelper.getInstance(appCtx).writableDatabase
        val matcher = if (selection.includePeopleAndFaces || selection.includeAiAndPlacesIndex) {
            buildLiveMediaMatcher(db)
        } else {
            SmartMediaSignatureMatcher(emptyList())
        }

        var restoredPeople = 0
        var relinkedMedia = 0
        var ocrRestored = 0
        var placesRestored = 0
        var duplicatesRestored = 0
        var cloudRestored = 0

        db.beginTransaction()
        try {
            if (selection.includeAiAndPlacesIndex) {
                root.optJSONObject("ai_and_places")?.let { aiObj ->
                    val aiStats = restoreAiAndPlacesInTransaction(db, aiObj, matcher)
                    relinkedMedia += aiStats.relinkedCount
                    ocrRestored += aiStats.ocrCount
                    placesRestored += aiStats.placesCount
                    duplicatesRestored += aiStats.duplicatesCount
                }
            }

            if (selection.includePeopleAndFaces) {
                root.optJSONObject("people_and_faces")?.let { peopleObj ->
                    restoredPeople += restorePeopleAndFacesInTransaction(db, peopleObj, matcher)
                }
            }

            if (selection.includeCloudAndTakeoutLinks) {
                root.optJSONObject("cloud_and_takeout")?.let { cloudObj ->
                    cloudRestored += restoreCloudAndTakeoutInTransaction(db, cloudObj)
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        GlimpsePortableRestoreResult(
            success = true,
            restoredSettingsCount = restoredSettings,
            restoredPeopleCount = restoredPeople,
            relinkedMediaCount = relinkedMedia,
            ocrRestoredCount = ocrRestored,
            placesRestoredCount = placesRestored,
            duplicatesRestoredCount = duplicatesRestored,
            cloudAccountsRestoredCount = cloudRestored
        )
    }

    private fun buildLiveMediaMatcher(db: SQLiteDatabase): SmartMediaSignatureMatcher {
        val candidates = ArrayList<MediaSignatureCandidate>(512)
        db.rawQuery(
            """
            SELECT id, COALESCE(original_relative_path, ''), COALESCE(original_display_name, filename),
                   file_path, size_bytes, COALESCE(original_date_taken, date_modified), sha256_hash
            FROM images;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                candidates += MediaSignatureCandidate(
                    id = c.getLong(0),
                    relativePath = c.getString(1).orEmpty(),
                    displayName = c.getString(2).orEmpty(),
                    filePath = c.getString(3).orEmpty(),
                    sizeBytes = c.getLong(4),
                    dateTakenMs = c.getLong(5),
                    sha256Hash = c.getString(6)
                )
            }
        }
        return SmartMediaSignatureMatcher(candidates)
    }

    private fun queryImageSignaturesMap(db: SQLiteDatabase): Map<Long, JSONObject> {
        val map = HashMap<Long, JSONObject>(512)
        db.rawQuery(
            """
            SELECT id, COALESCE(original_relative_path, ''), COALESCE(original_display_name, filename),
                   file_path, size_bytes, COALESCE(original_date_taken, date_modified), sha256_hash
            FROM images;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val filePath = c.getString(3).orEmpty()
                val obj = JSONObject().apply {
                    put("rel", c.getString(1).orEmpty())
                    put("name", c.getString(2).orEmpty())
                    put("size", c.getLong(4))
                    put("dt", c.getLong(5))
                    c.getString(6)?.takeIf { it.isNotBlank() }?.let { put("sha", it) }
                    SmartMediaSignatureMatcher.computePartialFileSignature(filePath)?.let { put("ph", it) }
                }
                map[id] = obj
            }
        }
        return map
    }

    private fun exportPeopleAndFacesJson(db: SQLiteDatabase): JSONObject {
        val sigMap = queryImageSignaturesMap(db)
        val peopleArr = JSONArray()
        db.rawQuery(
            """
            SELECT person_id, name, avatar_path, embedding_blob, avatar_score, is_hidden,
                   custom_sort_order, custom_feature_media_uri, hide_from_memories, memory_preference,
                   gender, male_votes, female_votes, gender_manual_override, is_current_user,
                   created_at, updated_at
            FROM people;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val embBytes = c.getBlob(3) ?: ByteArray(0)
                peopleArr.put(
                    JSONObject().apply {
                        put("pid", c.getLong(0))
                        put("name", c.getString(1) ?: JSONObject.NULL)
                        put("avatar_path", c.getString(2).orEmpty())
                        put("emb_b64", Base64.encodeToString(embBytes, Base64.NO_WRAP))
                        put("avatar_score", c.getDouble(4))
                        put("is_hidden", c.getInt(5) == 1)
                        put("sort_order", c.getInt(6))
                        put("feature_uri", c.getString(7) ?: JSONObject.NULL)
                        put("hide_mem", c.getInt(8) == 1)
                        put("mem_pref", c.getString(9) ?: "DEFAULT")
                        put("gender", c.getString(10) ?: "UNKNOWN")
                        put("m_votes", c.getInt(11))
                        put("f_votes", c.getInt(12))
                        put("g_manual", c.getInt(13) == 1)
                        put("is_me", c.getInt(14) == 1)
                        put("created_at", c.getLong(15))
                        put("updated_at", c.getLong(16))
                    }
                )
            }
        }

        val imagePeopleArr = JSONArray()
        db.rawQuery(
            """
            SELECT image_id, person_id, face_bounds, confidence_percent, runner_up_cluster_id,
                   runner_up_confidence_percent, is_user_verified, calibration_breakdown,
                   nudge_dismissed, quality_score, yaw_angle, is_anchor
            FROM image_people;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val sig = sigMap[c.getLong(0)] ?: continue
                imagePeopleArr.put(
                    JSONObject().apply {
                        put("sig", sig)
                        put("pid", c.getLong(1))
                        put("bounds", c.getString(2).orEmpty())
                        put("conf", c.getInt(3))
                        if (!c.isNull(4)) put("runner_id", c.getLong(4))
                        put("runner_conf", c.getInt(5))
                        put("verified", c.getInt(6) == 1)
                        put("cal", c.getString(7).orEmpty())
                        put("nudge_off", c.getInt(8) == 1)
                        put("q", c.getDouble(9))
                        put("yaw", c.getDouble(10))
                        put("anchor", c.getInt(11) == 1)
                    }
                )
            }
        }

        val exemplarsArr = JSONArray()
        db.rawQuery(
            """
            SELECT person_id, image_id, embedding_blob, quality_score, pose_bucket, yaw_deg, created_at
            FROM face_exemplars;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val sig = sigMap[c.getLong(1)] ?: continue
                exemplarsArr.put(
                    JSONObject().apply {
                        put("pid", c.getLong(0))
                        put("sig", sig)
                        put("emb_b64", Base64.encodeToString(c.getBlob(2) ?: ByteArray(0), Base64.NO_WRAP))
                        put("q", c.getDouble(3))
                        put("pose", c.getString(4) ?: "FRONT")
                        put("yaw", c.getDouble(5))
                        put("ts", c.getLong(6))
                    }
                )
            }
        }

        return JSONObject().apply {
            put("people", peopleArr)
            put("image_people", imagePeopleArr)
            put("face_exemplars", exemplarsArr)
        }
    }

    private fun exportAiAndPlacesJson(db: SQLiteDatabase): JSONObject {
        val catsArr = JSONArray()
        db.rawQuery(
            "SELECT id, name, icon_name, color_hex, is_hidden, is_user_created, is_new, created_at, updated_at FROM categories;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                catsArr.put(
                    JSONObject().apply {
                        put("id", c.getString(0))
                        put("name", c.getString(1))
                        put("icon", c.getString(2))
                        if (!c.isNull(3)) put("color", c.getString(3))
                        put("hidden", c.getInt(4) == 1)
                        put("user", c.getInt(5) == 1)
                        put("is_new", c.getInt(6) == 1)
                        put("created_at", c.getLong(7))
                        put("updated_at", c.getLong(8))
                    }
                )
            }
        }

        val colsArr = JSONArray()
        val colMembersByColId = HashMap<String, MutableList<JSONObject>>()
        val sigMap = queryImageSignaturesMap(db)
        db.rawQuery("SELECT image_id, collection_id, added_at FROM image_collections;", null).use { c ->
            while (c.moveToNext()) {
                val sig = sigMap[c.getLong(0)] ?: continue
                val colId = c.getString(1)
                colMembersByColId.getOrPut(colId) { mutableListOf() }.add(
                    JSONObject().put("sig", sig).put("added_at", c.getLong(2))
                )
            }
        }
        db.rawQuery(
            "SELECT id, name, description, is_auto, is_favorite, is_hidden, is_new, is_pinned, created_at, updated_at FROM collections;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val colId = c.getString(0)
                val members = JSONArray()
                colMembersByColId[colId].orEmpty().forEach { members.put(it) }
                colsArr.put(
                    JSONObject().apply {
                        put("id", colId)
                        put("name", c.getString(1))
                        put("desc", c.getString(2).orEmpty())
                        put("auto", c.getInt(3) == 1)
                        put("fav", c.getInt(4) == 1)
                        put("hidden", c.getInt(5) == 1)
                        put("is_new", c.getInt(6) == 1)
                        put("pinned", c.getInt(7) == 1)
                        put("created_at", c.getLong(8))
                        put("updated_at", c.getLong(9))
                        put("members", members)
                    }
                )
            }
        }

        val placeCacheArr = JSONArray()
        db.rawQuery(
            "SELECT place_bucket_key, latitude, longitude, primary_title, subtitle, resolved_at FROM place_cache;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                placeCacheArr.put(
                    JSONObject().apply {
                        put("key", c.getString(0))
                        put("lat", c.getDouble(1))
                        put("lon", c.getDouble(2))
                        put("title", c.getString(3))
                        put("sub", c.getString(4).orEmpty())
                        put("ts", c.getLong(5))
                    }
                )
            }
        }

        val ocrByImageId = HashMap<Long, JSONObject>()
        db.rawQuery(
            "SELECT image_id, raw_text, normalized_text, blocks_json, detected_language, confidence, ocr_quality, extracted_at FROM ocr_data;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                ocrByImageId[c.getLong(0)] = JSONObject().apply {
                    put("raw", c.getString(1).orEmpty())
                    put("norm", c.getString(2).orEmpty())
                    if (!c.isNull(3)) put("blocks", c.getString(3))
                    if (!c.isNull(4)) put("lang", c.getString(4))
                    if (!c.isNull(5)) put("conf", c.getDouble(5))
                    if (!c.isNull(6)) put("q", c.getDouble(6))
                    put("ts", c.getLong(7))
                }
            }
        }

        val analysisByImageId = HashMap<Long, JSONObject>()
        db.rawQuery(
            """
            SELECT image_id, ai_title, ai_description, topic, subtopic, content_type, purpose,
                   source_platform, tags_csv, concepts_csv, confidence, confidence_level,
                   model_version, analyzed_at, understanding_json
            FROM analysis_metadata;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                analysisByImageId[c.getLong(0)] = JSONObject().apply {
                    if (!c.isNull(1)) put("title", c.getString(1))
                    if (!c.isNull(2)) put("desc", c.getString(2))
                    if (!c.isNull(3)) put("topic", c.getString(3))
                    if (!c.isNull(4)) put("subtopic", c.getString(4))
                    if (!c.isNull(5)) put("ctype", c.getString(5))
                    if (!c.isNull(6)) put("purpose", c.getString(6))
                    if (!c.isNull(7)) put("platform", c.getString(7))
                    if (!c.isNull(8)) put("tags", c.getString(8))
                    if (!c.isNull(9)) put("concepts", c.getString(9))
                    if (!c.isNull(10)) put("conf", c.getDouble(10))
                    if (!c.isNull(11)) put("conf_lvl", c.getString(11))
                    if (!c.isNull(12)) put("ver", c.getString(12))
                    put("ts", c.getLong(13))
                    if (!c.isNull(14)) put("u_json", c.getString(14))
                }
            }
        }

        val imgCatsByImageId = HashMap<Long, JSONArray>()
        db.rawQuery(
            "SELECT image_id, category_id, is_primary, confidence, provenance, assigned_at FROM image_categories;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val arr = imgCatsByImageId.getOrPut(c.getLong(0)) { JSONArray() }
                arr.put(
                    JSONObject().apply {
                        put("cid", c.getString(1))
                        put("primary", c.getInt(2) == 1)
                        put("conf", c.getDouble(3))
                        put("prov", c.getString(4) ?: "AI_GENERATED")
                        put("ts", c.getLong(5))
                    }
                )
            }
        }

        val locByMediaId = HashMap<Long, JSONObject>()
        db.rawQuery(
            "SELECT media_id, media_type, latitude, longitude, place_bucket_key, place_name, place_subtitle, updated_at FROM media_locations;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                locByMediaId[c.getLong(0)] = JSONObject().apply {
                    put("type", c.getString(1) ?: "IMAGE")
                    put("lat", c.getDouble(2))
                    put("lon", c.getDouble(3))
                    put("bucket", c.getString(4))
                    if (!c.isNull(5)) put("name", c.getString(5))
                    if (!c.isNull(6)) put("sub", c.getString(6))
                    put("ts", c.getLong(7))
                }
            }
        }

        val mediaItemsArr = JSONArray()
        db.rawQuery(
            """
            SELECT id, sha256_hash, dhash, phash, is_screenshot, is_favorite, is_duplicate,
                   status, analysis_version, analysis_timestamp
            FROM images
            WHERE status = 'COMPLETED' OR is_favorite = 1 OR sha256_hash IS NOT NULL OR dhash IS NOT NULL;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val sig = sigMap[id] ?: continue
                mediaItemsArr.put(
                    JSONObject().apply {
                        put("sig", sig)
                        if (!c.isNull(1)) put("sha256", c.getString(1))
                        if (!c.isNull(2)) put("dhash", c.getString(2))
                        if (!c.isNull(3)) put("phash", c.getString(3))
                        put("scr", c.getInt(4) == 1)
                        put("fav", c.getInt(5) == 1)
                        put("dup", c.getInt(6) == 1)
                        put("status", c.getString(7) ?: "COMPLETED")
                        if (!c.isNull(8)) put("a_ver", c.getString(8))
                        if (!c.isNull(9)) put("a_ts", c.getLong(9))
                        ocrByImageId[id]?.let { put("ocr", it) }
                        analysisByImageId[id]?.let { put("analysis", it) }
                        imgCatsByImageId[id]?.let { put("cats", it) }
                        locByMediaId[id]?.let { put("location", it) }
                    }
                )
            }
        }

        val dupsArr = JSONArray()
        db.rawQuery(
            "SELECT cluster_id, canonical_image_id, member_image_id, similarity_score, duplicate_type, created_at FROM duplicate_clusters;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val canSig = sigMap[c.getLong(1)] ?: continue
                val memSig = sigMap[c.getLong(2)] ?: continue
                dupsArr.put(
                    JSONObject().apply {
                        put("cid", c.getString(0))
                        put("can", canSig)
                        put("mem", memSig)
                        put("sim", c.getDouble(3))
                        put("dtype", c.getString(4))
                        put("ts", c.getLong(5))
                    }
                )
            }
        }

        return JSONObject().apply {
            put("categories", catsArr)
            put("collections", colsArr)
            put("place_cache", placeCacheArr)
            put("media_items", mediaItemsArr)
            put("duplicate_clusters", dupsArr)
        }
    }

    private fun exportCloudAndTakeoutJson(db: SQLiteDatabase): JSONObject {
        val gAccounts = JSONArray()
        db.rawQuery(
            "SELECT sub_id, email, display_name, avatar_url, added_at, last_synced_at FROM connected_google_accounts;",
            null
        ).use { c ->
            while (c.moveToNext()) {
                gAccounts.put(
                    JSONObject().apply {
                        put("sub_id", c.getString(0))
                        put("email", c.getString(1))
                        put("name", c.getString(2))
                        if (!c.isNull(3)) put("avatar", c.getString(3))
                        put("added_at", c.getLong(4))
                        put("synced_at", c.getLong(5))
                    }
                )
            }
        }

        val b2Accounts = JSONArray()
        db.rawQuery(
            """
            SELECT bucket_id, label, key_id, bucket_name, s3_endpoint, region,
                   storage_used_bytes, quota_bytes, is_active, encryption_enabled, last_synced_at,
                   catalog_etag, connected_at
            FROM b2_vault_accounts;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                b2Accounts.put(
                    JSONObject().apply {
                        put("bid", c.getString(0))
                        put("label", c.getString(1))
                        put("key_id", c.getString(2))
                        put("bucket", c.getString(3))
                        put("endpoint", c.getString(4))
                        put("region", c.getString(5))
                        put("used", c.getLong(6))
                        put("quota", c.getLong(7))
                        put("active", c.getInt(8) == 1)
                        put("enc", c.getInt(9) == 1)
                        put("synced_at", c.getLong(10))
                        put("etag", c.getString(11))
                        put("connected_at", c.getLong(12))
                    }
                )
            }
        }

        val cloudMedia = JSONArray()
        db.rawQuery(
            """
            SELECT owner_sub_id, media_item_id, mime_type, filename, create_time_ms, width, height,
                   duration_ms, cached_base_url, base_url_fetched_at, album_name, is_screenshot,
                   is_favorite, source_type, b2_object_key, thumb_object_key, sha256_hash, is_encrypted, size_bytes
            FROM cloud_media
            WHERE is_recycled = 0;
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                cloudMedia.put(
                    JSONObject().apply {
                        put("owner", c.getString(0))
                        put("item_id", c.getString(1))
                        put("mime", c.getString(2))
                        put("name", c.getString(3))
                        put("ctime", c.getLong(4))
                        put("w", c.getInt(5))
                        put("h", c.getInt(6))
                        put("dur", c.getLong(7))
                        put("url", c.getString(8))
                        put("url_at", c.getLong(9))
                        if (!c.isNull(10)) put("album", c.getString(10))
                        put("scr", c.getInt(11) == 1)
                        put("fav", c.getInt(12) == 1)
                        put("src", c.getString(13))
                        put("b2_key", c.getString(14))
                        put("t_key", c.getString(15))
                        put("sha", c.getString(16))
                        put("enc", c.getInt(17) == 1)
                        put("size", c.getLong(18))
                    }
                )
            }
        }

        return JSONObject().apply {
            put("google_accounts", gAccounts)
            put("b2_buckets", b2Accounts)
            put("cloud_media", cloudMedia)
        }
    }

    private data class AiRestoreCounter(
        val relinkedCount: Int,
        val ocrCount: Int,
        val placesCount: Int,
        val duplicatesCount: Int
    )

    private fun resolveSig(matcher: SmartMediaSignatureMatcher, sig: JSONObject?): MediaSignatureCandidate? {
        if (sig == null) return null
        return matcher.resolve(
            relativePath = sig.optString("rel", ""),
            displayName = sig.optString("name", ""),
            sizeBytes = sig.optLong("size", 0L),
            dateTakenMs = sig.optLong("dt", 0L),
            sha256Hash = sig.optString("sha").takeIf { it.isNotBlank() },
            partialHash = sig.optString("ph").takeIf { it.isNotBlank() }
        )
    }

    private fun restoreAiAndPlacesInTransaction(
        db: SQLiteDatabase,
        aiObj: JSONObject,
        matcher: SmartMediaSignatureMatcher
    ): AiRestoreCounter {
        aiObj.optJSONArray("categories")?.let { cats ->
            for (i in 0 until cats.length()) {
                val c = cats.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("id", c.optString("id"))
                    put("name", c.optString("name"))
                    put("icon_name", c.optString("icon", "folder"))
                    if (c.has("color")) put("color_hex", c.optString("color"))
                    put("is_hidden", if (c.optBoolean("hidden", false)) 1 else 0)
                    put("is_user_created", if (c.optBoolean("user", false)) 1 else 0)
                    put("is_new", if (c.optBoolean("is_new", false)) 1 else 0)
                    put("created_at", c.optLong("created_at", System.currentTimeMillis()))
                    put("updated_at", c.optLong("updated_at", System.currentTimeMillis()))
                }
                db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }

        aiObj.optJSONArray("collections")?.let { cols ->
            for (i in 0 until cols.length()) {
                val c = cols.optJSONObject(i) ?: continue
                val colId = c.optString("id")
                val cv = ContentValues().apply {
                    put("id", colId)
                    put("name", c.optString("name"))
                    put("description", c.optString("desc", ""))
                    put("is_auto", if (c.optBoolean("auto", false)) 1 else 0)
                    put("is_favorite", if (c.optBoolean("fav", false)) 1 else 0)
                    put("is_hidden", if (c.optBoolean("hidden", false)) 1 else 0)
                    put("is_new", if (c.optBoolean("is_new", false)) 1 else 0)
                    put("is_pinned", if (c.optBoolean("pinned", false)) 1 else 0)
                    put("created_at", c.optLong("created_at", System.currentTimeMillis()))
                    put("updated_at", c.optLong("updated_at", System.currentTimeMillis()))
                }
                db.insertWithOnConflict("collections", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

                c.optJSONArray("members")?.let { members ->
                    for (mIdx in 0 until members.length()) {
                        val m = members.optJSONObject(mIdx) ?: continue
                        val resolved = resolveSig(matcher, m.optJSONObject("sig")) ?: continue
                        val icv = ContentValues().apply {
                            put("image_id", resolved.id)
                            put("collection_id", colId)
                            put("added_at", m.optLong("added_at", System.currentTimeMillis()))
                        }
                        db.insertWithOnConflict("image_collections", null, icv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                }
            }
        }

        aiObj.optJSONArray("place_cache")?.let { pCache ->
            for (i in 0 until pCache.length()) {
                val p = pCache.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("place_bucket_key", p.optString("key"))
                    put("latitude", p.optDouble("lat"))
                    put("longitude", p.optDouble("lon"))
                    put("primary_title", p.optString("title"))
                    put("subtitle", p.optString("sub", ""))
                    put("resolved_at", p.optLong("ts", System.currentTimeMillis()))
                }
                db.insertWithOnConflict("place_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }

        var relinkedCount = 0
        var ocrCount = 0
        var placesCount = 0

        aiObj.optJSONArray("media_items")?.let { mediaItems ->
            for (i in 0 until mediaItems.length()) {
                val m = mediaItems.optJSONObject(i) ?: continue
                val resolved = resolveSig(matcher, m.optJSONObject("sig")) ?: continue
                relinkedCount++

                val imgCv = ContentValues().apply {
                    put("status", m.optString("status", "COMPLETED"))
                    put("is_screenshot", if (m.optBoolean("scr", true)) 1 else 0)
                    if (m.optBoolean("fav", false)) put("is_favorite", 1)
                    if (m.optBoolean("dup", false)) put("is_duplicate", 1)
                    if (m.has("sha256")) put("sha256_hash", m.optString("sha256"))
                    if (m.has("dhash")) put("dhash", m.optString("dhash"))
                    if (m.has("phash")) put("phash", m.optString("phash"))
                    if (m.has("a_ver")) put("analysis_version", m.optString("a_ver"))
                    put("analysis_timestamp", m.optLong("a_ts", System.currentTimeMillis()))
                }
                db.update("images", imgCv, "id = ?", arrayOf(resolved.id.toString()))

                m.optJSONObject("ocr")?.let { ocr ->
                    ocrCount++
                    val ocv = ContentValues().apply {
                        put("image_id", resolved.id)
                        put("raw_text", ocr.optString("raw", ""))
                        put("normalized_text", ocr.optString("norm", ""))
                        if (ocr.has("blocks")) put("blocks_json", ocr.optString("blocks"))
                        if (ocr.has("lang")) put("detected_language", ocr.optString("lang"))
                        if (ocr.has("conf")) put("confidence", ocr.optDouble("conf"))
                        if (ocr.has("q")) put("ocr_quality", ocr.optDouble("q"))
                        put("extracted_at", ocr.optLong("ts", System.currentTimeMillis()))
                    }
                    db.insertWithOnConflict("ocr_data", null, ocv, SQLiteDatabase.CONFLICT_REPLACE)
                }

                val analysisObj = m.optJSONObject("analysis")
                analysisObj?.let { a ->
                    val acv = ContentValues().apply {
                        put("image_id", resolved.id)
                        if (a.has("title")) put("ai_title", a.optString("title"))
                        if (a.has("desc")) put("ai_description", a.optString("desc"))
                        if (a.has("topic")) put("topic", a.optString("topic"))
                        if (a.has("subtopic")) put("subtopic", a.optString("subtopic"))
                        if (a.has("ctype")) put("content_type", a.optString("ctype"))
                        if (a.has("purpose")) put("purpose", a.optString("purpose"))
                        if (a.has("platform")) put("source_platform", a.optString("platform"))
                        if (a.has("tags")) put("tags_csv", a.optString("tags"))
                        if (a.has("concepts")) put("concepts_csv", a.optString("concepts"))
                        if (a.has("conf")) put("confidence", a.optDouble("conf"))
                        if (a.has("conf_lvl")) put("confidence_level", a.optString("conf_lvl"))
                        if (a.has("ver")) put("model_version", a.optString("ver"))
                        put("analyzed_at", a.optLong("ts", System.currentTimeMillis()))
                        if (a.has("u_json")) put("understanding_json", a.optString("u_json"))
                    }
                    db.insertWithOnConflict("analysis_metadata", null, acv, SQLiteDatabase.CONFLICT_REPLACE)
                }

                // Populate FTS index for instant search without re-scan
                val rawOcr = m.optJSONObject("ocr")?.optString("raw", "").orEmpty()
                val aiTitle = analysisObj?.optString("title", "").orEmpty()
                val tagsCsv = analysisObj?.optString("tags", "").orEmpty()
                val topicStr = analysisObj?.optString("topic", "").orEmpty()
                val conceptsCsv = analysisObj?.optString("concepts", "").orEmpty()
                if (rawOcr.isNotBlank() || aiTitle.isNotBlank() || tagsCsv.isNotBlank() || conceptsCsv.isNotBlank()) {
                    runCatching {
                        db.delete("search_fts", "image_id = ?", arrayOf(resolved.id.toString()))
                        db.execSQL(
                            "INSERT INTO search_fts (image_id, title, content, tags, topics, concepts) VALUES (?, ?, ?, ?, ?, ?);",
                            arrayOf(resolved.id.toString(), aiTitle, rawOcr, tagsCsv, topicStr, conceptsCsv)
                        )
                    }
                }

                m.optJSONArray("cats")?.let { imgCats ->
                    for (cIdx in 0 until imgCats.length()) {
                        val ic = imgCats.optJSONObject(cIdx) ?: continue
                        val icCv = ContentValues().apply {
                            put("image_id", resolved.id)
                            put("category_id", ic.optString("cid"))
                            put("is_primary", if (ic.optBoolean("primary", false)) 1 else 0)
                            put("confidence", ic.optDouble("conf", 1.0))
                            put("provenance", ic.optString("prov", "AI_GENERATED"))
                            put("assigned_at", ic.optLong("ts", System.currentTimeMillis()))
                        }
                        db.insertWithOnConflict("image_categories", null, icCv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                }

                m.optJSONObject("location")?.let { loc ->
                    placesCount++
                    val lcv = ContentValues().apply {
                        put("media_id", resolved.id)
                        put("media_type", loc.optString("type", "IMAGE"))
                        put("latitude", loc.optDouble("lat"))
                        put("longitude", loc.optDouble("lon"))
                        put("place_bucket_key", loc.optString("bucket"))
                        if (loc.has("name")) put("place_name", loc.optString("name"))
                        if (loc.has("sub")) put("place_subtitle", loc.optString("sub"))
                        put("updated_at", loc.optLong("ts", System.currentTimeMillis()))
                    }
                    db.insertWithOnConflict("media_locations", null, lcv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
        }

        var dupsCount = 0
        aiObj.optJSONArray("duplicate_clusters")?.let { dups ->
            for (i in 0 until dups.length()) {
                val d = dups.optJSONObject(i) ?: continue
                val can = resolveSig(matcher, d.optJSONObject("can")) ?: continue
                val mem = resolveSig(matcher, d.optJSONObject("mem")) ?: continue
                dupsCount++
                val dcv = ContentValues().apply {
                    put("cluster_id", d.optString("cid"))
                    put("canonical_image_id", can.id)
                    put("member_image_id", mem.id)
                    put("similarity_score", d.optDouble("sim", 0.98))
                    put("duplicate_type", d.optString("dtype", "EXACT"))
                    put("created_at", d.optLong("ts", System.currentTimeMillis()))
                }
                db.insertWithOnConflict("duplicate_clusters", null, dcv, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }

        return AiRestoreCounter(relinkedCount, ocrCount, placesCount, dupsCount)
    }

    private fun restorePeopleAndFacesInTransaction(
        db: SQLiteDatabase,
        peopleObj: JSONObject,
        matcher: SmartMediaSignatureMatcher
    ): Int {
        val peopleArr = peopleObj.optJSONArray("people") ?: return 0
        val oldToNewPersonId = HashMap<Long, Long>(peopleArr.length())
        var restoredPeopleCount = 0

        for (i in 0 until peopleArr.length()) {
            val p = peopleArr.optJSONObject(i) ?: continue
            val oldPid = p.optLong("pid", -1L)
            val emb = Base64.decode(p.optString("emb_b64", ""), Base64.NO_WRAP)
            val pName = if (p.isNull("name")) null else p.optString("name").takeIf { it.isNotBlank() }

            // Check if named person already exists to avoid duplicate people clusters on merge
            val existingPid: Long? = pName?.let { nm ->
                db.rawQuery("SELECT person_id FROM people WHERE LOWER(name) = LOWER(?) LIMIT 1;", arrayOf(nm)).use { c ->
                    if (c.moveToFirst()) c.getLong(0) else null
                }
            }

            val cv = ContentValues().apply {
                if (pName != null) put("name", pName) else putNull("name")
                put("avatar_path", p.optString("avatar_path", ""))
                put("embedding_blob", emb)
                put("avatar_score", p.optDouble("avatar_score", 0.0))
                put("is_hidden", if (p.optBoolean("is_hidden", false)) 1 else 0)
                put("custom_sort_order", p.optInt("sort_order", Int.MAX_VALUE))
                if (!p.isNull("feature_uri")) put("custom_feature_media_uri", p.optString("feature_uri"))
                put("hide_from_memories", if (p.optBoolean("hide_mem", false)) 1 else 0)
                put("memory_preference", p.optString("mem_pref", "DEFAULT"))
                put("gender", p.optString("gender", "UNKNOWN"))
                put("male_votes", p.optInt("m_votes", 0))
                put("female_votes", p.optInt("f_votes", 0))
                put("gender_manual_override", if (p.optBoolean("g_manual", false)) 1 else 0)
                put("is_current_user", if (p.optBoolean("is_me", false)) 1 else 0)
                put("created_at", p.optLong("created_at", System.currentTimeMillis()))
                put("updated_at", System.currentTimeMillis())
            }

            val finalPid = if (existingPid != null) {
                db.update("people", cv, "person_id = ?", arrayOf(existingPid.toString()))
                existingPid
            } else {
                db.insert("people", null, cv)
            }
            if (oldPid > 0L && finalPid > 0L) {
                oldToNewPersonId[oldPid] = finalPid
                restoredPeopleCount++
            }
        }

        peopleObj.optJSONArray("image_people")?.let { imgPeople ->
            for (i in 0 until imgPeople.length()) {
                val ip = imgPeople.optJSONObject(i) ?: continue
                val newPid = oldToNewPersonId[ip.optLong("pid", -1L)] ?: continue
                val resolved = resolveSig(matcher, ip.optJSONObject("sig")) ?: continue
                val cv = ContentValues().apply {
                    put("image_id", resolved.id)
                    put("person_id", newPid)
                    put("face_bounds", ip.optString("bounds", ""))
                    put("confidence_percent", ip.optInt("conf", 90))
                    ip.optLong("runner_id", -1L).takeIf { it > 0L }?.let { rid ->
                        oldToNewPersonId[rid]?.let { mapped -> put("runner_up_cluster_id", mapped) }
                    }
                    put("runner_up_confidence_percent", ip.optInt("runner_conf", 0))
                    put("is_user_verified", if (ip.optBoolean("verified", false)) 1 else 0)
                    put("calibration_breakdown", ip.optString("cal", ""))
                    put("nudge_dismissed", if (ip.optBoolean("nudge_off", false)) 1 else 0)
                    put("quality_score", ip.optDouble("q", 0.0))
                    put("yaw_angle", ip.optDouble("yaw", 0.0))
                    put("is_anchor", if (ip.optBoolean("anchor", false)) 1 else 0)
                }
                db.insertWithOnConflict("image_people", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                // Mark face scan done so pipeline never re-scans this photo
                val fsh = ContentValues().apply {
                    put("image_id", resolved.id)
                    put("scanned_at", System.currentTimeMillis())
                    put("scan_version", 7)
                }
                db.insertWithOnConflict("face_scan_history", null, fsh, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }

        peopleObj.optJSONArray("face_exemplars")?.let { exArr ->
            for (i in 0 until exArr.length()) {
                val ex = exArr.optJSONObject(i) ?: continue
                val newPid = oldToNewPersonId[ex.optLong("pid", -1L)] ?: continue
                val resolved = resolveSig(matcher, ex.optJSONObject("sig")) ?: continue
                val cv = ContentValues().apply {
                    put("person_id", newPid)
                    put("image_id", resolved.id)
                    put("embedding_blob", Base64.decode(ex.optString("emb_b64", ""), Base64.NO_WRAP))
                    put("quality_score", ex.optDouble("q", 0.0))
                    put("pose_bucket", ex.optString("pose", "FRONT"))
                    put("yaw_deg", ex.optDouble("yaw", 0.0))
                    put("created_at", ex.optLong("ts", System.currentTimeMillis()))
                }
                db.insertWithOnConflict("face_exemplars", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        return restoredPeopleCount
    }

    private fun restoreCloudAndTakeoutInTransaction(db: SQLiteDatabase, cloudObj: JSONObject): Int {
        var count = 0
        cloudObj.optJSONArray("google_accounts")?.let { gArr ->
            for (i in 0 until gArr.length()) {
                val g = gArr.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("sub_id", g.optString("sub_id"))
                    put("email", g.optString("email"))
                    put("display_name", g.optString("name"))
                    if (g.has("avatar")) put("avatar_url", g.optString("avatar"))
                    put("added_at", g.optLong("added_at", System.currentTimeMillis()))
                    put("last_synced_at", g.optLong("synced_at", 0L))
                }
                db.insertWithOnConflict("connected_google_accounts", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                count++
            }
        }

        cloudObj.optJSONArray("b2_buckets")?.let { bArr ->
            for (i in 0 until bArr.length()) {
                val b = bArr.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("bucket_id", b.optString("bid"))
                    put("label", b.optString("label"))
                    put("key_id", b.optString("key_id"))
                    put("bucket_name", b.optString("bucket"))
                    put("s3_endpoint", b.optString("endpoint"))
                    put("region", b.optString("region"))
                    put("storage_used_bytes", b.optLong("used", 0L))
                    put("quota_bytes", b.optLong("quota", 10737418240L))
                    put("is_active", if (b.optBoolean("active", false)) 1 else 0)
                    put("encryption_enabled", if (b.optBoolean("enc", false)) 1 else 0)
                    put("last_synced_at", b.optLong("synced_at", 0L))
                    put("catalog_etag", b.optString("etag", ""))
                    put("connected_at", b.optLong("connected_at", System.currentTimeMillis()))
                }
                db.insertWithOnConflict("b2_vault_accounts", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                count++
            }
        }

        cloudObj.optJSONArray("cloud_media")?.let { mArr ->
            for (i in 0 until mArr.length()) {
                val m = mArr.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("owner_sub_id", m.optString("owner"))
                    put("media_item_id", m.optString("item_id"))
                    put("mime_type", m.optString("mime", "image/jpeg"))
                    put("filename", m.optString("name"))
                    put("create_time_ms", m.optLong("ctime", 0L))
                    put("width", m.optInt("w", 0))
                    put("height", m.optInt("h", 0))
                    put("duration_ms", m.optLong("dur", 0L))
                    put("cached_base_url", m.optString("url", ""))
                    put("base_url_fetched_at", m.optLong("url_at", 0L))
                    if (m.has("album")) put("album_name", m.optString("album"))
                    put("is_screenshot", if (m.optBoolean("scr", false)) 1 else 0)
                    put("is_favorite", if (m.optBoolean("fav", false)) 1 else 0)
                    put("source_type", m.optString("src", "GOOGLE_PICKER"))
                    put("b2_object_key", m.optString("b2_key", ""))
                    put("thumb_object_key", m.optString("t_key", ""))
                    put("sha256_hash", m.optString("sha", ""))
                    put("is_encrypted", if (m.optBoolean("enc", false)) 1 else 0)
                    put("size_bytes", m.optLong("size", 0L))
                }
                db.insertWithOnConflict("cloud_media", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        return count
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    private fun resolveDisplayLocation(uri: Uri, fileName: String): String {
        val rawPath = uri.lastPathSegment?.replace(':', '/').orEmpty().trim('/')
        return when {
            rawPath.contains("Download", ignoreCase = true) -> "Downloads / $fileName"
            rawPath.contains('/') -> "${rawPath.substringBeforeLast('/')} / $fileName"
            else -> "Selected Folder / $fileName"
        }
    }

    private fun stageFileProviderBackupCopy(context: Context, fileName: String, archiveBytes: ByteArray): Uri? {
        return runCatching {
            val dir = File(context.cacheDir, "shared_backups").apply {
                if (!exists()) mkdirs()
                listFiles()?.forEach { old -> if (old.name != fileName) old.delete() }
            }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._() -]"), "_")
            val target = File(dir, safeName)
            target.writeBytes(archiveBytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        }.getOrNull()
    }

    private fun queryScalarInt(db: SQLiteDatabase, sql: String): Int {
        return runCatching {
            db.rawQuery(sql, null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }.getOrDefault(0)
    }
}
