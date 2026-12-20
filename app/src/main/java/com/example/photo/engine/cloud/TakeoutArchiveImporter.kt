package com.example.photo.engine.cloud

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.Keep
import androidx.exifinterface.media.ExifInterface
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

@Keep
data class TakeoutSidecarMetadata(
    val title: String?,
    val photoTakenTimeMs: Long?,
    val latitude: Double?,
    val longitude: Double?
)

@Keep
data class TakeoutArchiveImportSummary(
    val importedCount: Int,
    val skippedCount: Int,
    val albumCount: Int,
    val vaultRootPath: String = "",
    val totalExtractedBytes: Long = 0L
)

@Keep
data class DetectedTakeoutZip(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val modifiedMs: Long
)

/**
 * Isolated Private Google Takeout Importer:
 * - Zero Gallery Leak: NEVER inserts extracted Takeout media into `MediaStore`, `DCIM/`, or `Pictures/`.
 * - Extracts strictly into `context.filesDir/google_takeout_vault/<ownerSubId>/<album>/` guarded by `.nomedia`.
 * - Supports single & multi-part Takeout ZIPs (`-001.zip`, `-002.zip`), parsing `.json` & truncated
 *   `.supplemental-metadata.json` sidecars purely in memory and injecting real EXIF timestamps/GPS.
 */
class TakeoutArchiveImporter(
    context: Context,
    private val cloudMediaDao: CloudMediaDao
) {
    private val appContext = context.applicationContext ?: context

    suspend fun importZipArchive(
        zipUri: Uri,
        ownerSubId: String?,
        onProgress: (Int) -> Unit = {}
    ): TakeoutArchiveImportSummary = importMultiPartZipArchives(
        zipUris = listOf(zipUri),
        ownerSubId = ownerSubId,
        onProgress = onProgress
    )

    suspend fun importMultiPartZipArchives(
        zipUris: List<Uri>,
        ownerSubId: String?,
        onProgress: (Int) -> Unit = {}
    ): TakeoutArchiveImportSummary = withContext(Dispatchers.IO) {
        if (zipUris.isEmpty()) {
            return@withContext TakeoutArchiveImportSummary(0, 0, 0)
        }
        val resolver = appContext.contentResolver
        val targetOwner = ownerSubId?.takeIf { it.isNotBlank() } ?: DEFAULT_TAKEOUT_OWNER
        val vaultOwnerDir = ensureIsolatedVaultRoot(appContext, targetOwner)
        val sidecarMap = HashMap<String, TakeoutSidecarMetadata>()

        // Pass 1: Read all .json sidecars strictly in memory across all archive parts (never saved to disk)
        for (zipUri in zipUris) {
            runCatching {
                resolver.openInputStream(zipUri)?.use { rawIn ->
                    ZipInputStream(rawIn).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && entry.name.endsWith(".json", ignoreCase = true)) {
                                val raw = runCatching { zis.bufferedReader().readText() }.getOrNull()
                                val meta = parseTakeoutSidecarJson(raw)
                                if (meta != null) {
                                    indexSidecarEntry(sidecarMap, entry.name, meta)
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
            }
        }

        // Pass 2: Stream media files exclusively into internal google_takeout_vault + DB upsert
        var imported = 0
        var skipped = 0
        var totalBytes = 0L
        val discoveredAlbums = HashSet<String>()
        val cloudBatch = mutableListOf<CloudMediaEntity>()
        val now = System.currentTimeMillis()

        for (zipUri in zipUris) {
            runCatching {
                resolver.openInputStream(zipUri)?.use { rawIn ->
                    ZipInputStream(rawIn).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory &&
                                !entry.name.endsWith(".json", ignoreCase = true) &&
                                !entry.name.endsWith(".html", ignoreCase = true)
                            ) {
                                val cleanName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                                val mime = mimeForFilename(cleanName)
                                if (mime != null && !cleanName.startsWith(".")) {
                                    val albumName = extractTakeoutAlbumName(entry.name)
                                    val meta = lookupSidecar(sidecarMap, entry.name, cleanName)
                                    val outFile = saveStreamToIsolatedVault(
                                        vaultOwnerDir = vaultOwnerDir,
                                        input = zis,
                                        filename = meta?.title ?: cleanName,
                                        mimeType = mime,
                                        albumName = albumName,
                                        meta = meta
                                    )
                                    if (outFile != null) {
                                        imported++
                                        totalBytes += outFile.length()
                                        discoveredAlbums += albumName
                                        cloudBatch += buildVaultMediaEntity(
                                            ownerSubId = targetOwner,
                                            uniqueKey = "takeout_${entry.name.hashCode()}_${outFile.name}",
                                            vaultFile = outFile,
                                            filename = outFile.name,
                                            mimeType = mime,
                                            albumName = albumName,
                                            captureMs = meta?.photoTakenTimeMs ?: now,
                                            fetchedAt = now
                                        )
                                        if (cloudBatch.size >= 100) {
                                            cloudMediaDao.upsertMediaItems(cloudBatch.toList())
                                            cloudBatch.clear()
                                        }
                                        if (imported % 20 == 0) onProgress(imported)
                                    } else {
                                        skipped++
                                    }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
            }
        }

        if (cloudBatch.isNotEmpty()) {
            cloudMediaDao.upsertMediaItems(cloudBatch)
        }
        onProgress(imported)
        TakeoutArchiveImportSummary(
            importedCount = imported,
            skippedCount = skipped,
            albumCount = discoveredAlbums.size,
            vaultRootPath = vaultOwnerDir.absolutePath,
            totalExtractedBytes = totalBytes
        )
    }

    suspend fun importDirectoryTree(
        treeUri: Uri,
        ownerSubId: String?,
        onProgress: (Int) -> Unit = {}
    ): TakeoutArchiveImportSummary = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext TakeoutArchiveImportSummary(0, 0, 0)
        val targetOwner = ownerSubId?.takeIf { it.isNotBlank() } ?: DEFAULT_TAKEOUT_OWNER
        val vaultOwnerDir = ensureIsolatedVaultRoot(appContext, targetOwner)

        var imported = 0
        var skipped = 0
        var totalBytes = 0L
        val discoveredAlbums = HashSet<String>()
        val cloudBatch = mutableListOf<CloudMediaEntity>()
        val now = System.currentTimeMillis()

        data class FolderNode(val docId: String, val folderName: String)

        val stack = ArrayDeque<FolderNode>()
        stack.addLast(FolderNode(rootDocId, "Takeout Library"))

        while (stack.isNotEmpty()) {
            val current = stack.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, current.docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )

            val subFolders = mutableListOf<FolderNode>()
            val mediaFiles = mutableListOf<Triple<String, String, String>>()
            val jsonDocs = mutableListOf<Pair<String, String>>()

            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (c.moveToNext()) {
                        val cid = c.getString(idCol)
                        val cname = c.getString(nameCol).orEmpty()
                        val cmime = c.getString(mimeCol).orEmpty()
                        if (cmime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            subFolders += FolderNode(cid, cname.ifBlank { current.folderName })
                        } else if (cname.endsWith(".json", ignoreCase = true)) {
                            jsonDocs += cid to cname
                        } else if (!cname.endsWith(".html", ignoreCase = true)) {
                            val inferred = mimeForFilename(cname) ?: cmime.takeIf {
                                it.startsWith("image/") || it.startsWith("video/")
                            }
                            if (inferred != null && !cname.startsWith(".")) {
                                mediaFiles += Triple(cid, cname, inferred)
                            }
                        }
                    }
                }
            }
            subFolders.forEach { stack.addLast(it) }

            val localSidecars = HashMap<String, TakeoutSidecarMetadata>()
            for ((jId, jName) in jsonDocs) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, jId)
                val raw = runCatching {
                    resolver.openInputStream(docUri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val meta = parseTakeoutSidecarJson(raw)
                if (meta != null) {
                    indexSidecarEntry(localSidecars, jName, meta)
                }
            }

            for ((docId, displayName, mime) in mediaFiles) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val meta = lookupSidecar(localSidecars, displayName, displayName)
                val outFile = runCatching {
                    resolver.openInputStream(docUri)?.use { input ->
                        saveStreamToIsolatedVault(
                            vaultOwnerDir = vaultOwnerDir,
                            input = input,
                            filename = meta?.title ?: displayName,
                            mimeType = mime,
                            albumName = current.folderName,
                            meta = meta
                        )
                    }
                }.getOrNull()

                if (outFile != null) {
                    imported++
                    totalBytes += outFile.length()
                    discoveredAlbums += current.folderName
                    cloudBatch += buildVaultMediaEntity(
                        ownerSubId = targetOwner,
                        uniqueKey = "takeout_tree_${docId.hashCode()}_${outFile.name}",
                        vaultFile = outFile,
                        filename = outFile.name,
                        mimeType = mime,
                        albumName = current.folderName,
                        captureMs = meta?.photoTakenTimeMs ?: now,
                        fetchedAt = now
                    )
                    if (cloudBatch.size >= 100) {
                        cloudMediaDao.upsertMediaItems(cloudBatch.toList())
                        cloudBatch.clear()
                    }
                    if (imported % 20 == 0) onProgress(imported)
                } else {
                    skipped++
                }
            }
        }

        if (cloudBatch.isNotEmpty()) {
            cloudMediaDao.upsertMediaItems(cloudBatch)
        }
        onProgress(imported)
        TakeoutArchiveImportSummary(
            importedCount = imported,
            skippedCount = skipped,
            albumCount = discoveredAlbums.size,
            vaultRootPath = vaultOwnerDir.absolutePath,
            totalExtractedBytes = totalBytes
        )
    }

    private fun saveStreamToIsolatedVault(
        vaultOwnerDir: File,
        input: InputStream,
        filename: String,
        mimeType: String,
        albumName: String,
        meta: TakeoutSidecarMetadata?
    ): File? {
        val isVid = mimeType.startsWith("video/", ignoreCase = true)
        val safeAlbum = albumName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim().ifBlank { "Takeout Library" }
        val albumDir = File(vaultOwnerDir, safeAlbum).apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
        val safeName = filename.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().ifBlank {
            "takeout_${System.currentTimeMillis()}.${if (isVid) "mp4" else "jpg"}"
        }
        val destFile = resolveCollisionFreeVaultFile(albumDir, safeName)
        return try {
            FileOutputStream(destFile).use { out ->
                input.copyTo(out)
            }
            if (destFile.length() <= 0L) {
                destFile.delete()
                return null
            }
            if (!isVid && meta != null) {
                injectTakeoutExifMetadata(destFile, meta)
            }
            if (meta?.photoTakenTimeMs != null && meta.photoTakenTimeMs > 0L) {
                runCatching { destFile.setLastModified(meta.photoTakenTimeMs) }
            }
            destFile
        } catch (_: Throwable) {
            runCatching { destFile.delete() }
            null
        }
    }

    private fun buildVaultMediaEntity(
        ownerSubId: String,
        uniqueKey: String,
        vaultFile: File,
        filename: String,
        mimeType: String,
        albumName: String,
        captureMs: Long,
        fetchedAt: Long
    ): CloudMediaEntity {
        val isVid = mimeType.startsWith("video/", ignoreCase = true)
        var dur = 0L
        var width = 0
        var height = 0
        if (isVid) {
            runCatching {
                val mmr = MediaMetadataRetriever()
                mmr.setDataSource(vaultFile.absolutePath)
                dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                mmr.release()
            }
        } else {
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(vaultFile.absolutePath, opts)
                width = opts.outWidth.coerceAtLeast(0)
                height = opts.outHeight.coerceAtLeast(0)
            }
        }
        val fileUri = Uri.fromFile(vaultFile).toString()
        return CloudMediaEntity(
            ownerSubId = ownerSubId,
            mediaItemId = uniqueKey,
            sessionId = "takeout_import",
            mimeType = mimeType,
            filename = filename,
            createTimeMs = captureMs,
            width = width,
            height = height,
            durationMs = dur,
            cachedBaseUrl = fileUri,
            baseUrlFetchedAt = fetchedAt,
            albumName = albumName,
            isScreenshot = filename.lowercase(Locale.ROOT).contains("screenshot"),
            sourceType = CloudSourceType.TAKEOUT_VAULT,
            localVaultPath = vaultFile.absolutePath,
            sizeBytes = vaultFile.length()
        )
    }

    companion object {
        const val VAULT_ROOT_DIR_NAME = "google_takeout_vault"
        const val DEFAULT_TAKEOUT_OWNER = "takeout_local_vault"
        const val TAKEOUT_EXPORT_URL = "https://takeout.google.com/settings/takeout/custom/photos"

        fun ensureIsolatedVaultRoot(context: Context, ownerSubId: String): File {
            val safeOwner = ownerSubId.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { DEFAULT_TAKEOUT_OWNER }
            val root = File(context.applicationContext.filesDir, VAULT_ROOT_DIR_NAME).apply {
                if (!exists()) mkdirs()
                val nomedia = File(this, ".nomedia")
                if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
            }
            return File(root, safeOwner).apply {
                if (!exists()) mkdirs()
                val nomedia = File(this, ".nomedia")
                if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
            }
        }

        fun resolveCollisionFreeVaultFile(dir: File, filename: String): File {
            val candidate = File(dir, filename)
            if (!candidate.exists()) return candidate
            val dot = filename.lastIndexOf('.')
            val stem = if (dot > 0) filename.substring(0, dot) else filename
            val ext = if (dot > 0) filename.substring(dot) else ""
            var idx = 2
            while (true) {
                val next = File(dir, "${stem}_$idx$ext")
                if (!next.exists()) return next
                idx++
            }
        }

        fun injectTakeoutExifMetadata(file: File, meta: TakeoutSidecarMetadata) {
            runCatching {
                val exif = ExifInterface(file.absolutePath)
                meta.photoTakenTimeMs?.takeIf { it > 0L }?.let { ts ->
                    val formatted = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(ts))
                    exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formatted)
                    exif.setAttribute(ExifInterface.TAG_DATETIME, formatted)
                    exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, formatted)
                }
                if (meta.latitude != null && meta.longitude != null) {
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, formatExifDms(meta.latitude))
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (meta.latitude >= 0.0) "N" else "S")
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, formatExifDms(meta.longitude))
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (meta.longitude >= 0.0) "E" else "W")
                }
                exif.saveAttributes()
            }
        }

        fun detectTakeoutZipsInDownloads(context: Context): List<DetectedTakeoutZip> {
            val found = mutableListOf<DetectedTakeoutZip>()
            val seenNames = HashSet<String>()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val projection = arrayOf(
                    MediaStore.Downloads._ID,
                    MediaStore.Downloads.DISPLAY_NAME,
                    MediaStore.Downloads.SIZE,
                    MediaStore.Downloads.DATE_MODIFIED
                )
                runCatching {
                    context.contentResolver.query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        projection,
                        "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?",
                        arrayOf("takeout-%.zip"),
                        "${MediaStore.Downloads.DATE_MODIFIED} DESC"
                    )?.use { c ->
                        val idCol = c.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                        val nameCol = c.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                        val sizeCol = c.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                        val modCol = c.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                        while (c.moveToNext()) {
                            val name = c.getString(nameCol).orEmpty()
                            if (!isTakeoutArchiveFilename(name)) continue
                            val id = c.getLong(idCol)
                            val uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                            found += DetectedTakeoutZip(
                                uri = uri,
                                displayName = name,
                                sizeBytes = c.getLong(sizeCol).coerceAtLeast(0L),
                                modifiedMs = c.getLong(modCol).coerceAtLeast(0L) * 1000L
                            )
                            seenNames += name.lowercase(Locale.ROOT)
                        }
                    }
                }
            }

            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (downloadsDir != null && downloadsDir.exists() && downloadsDir.isDirectory) {
                downloadsDir.listFiles()?.forEach { f ->
                    if (f.isFile && isTakeoutArchiveFilename(f.name) && f.name.lowercase(Locale.ROOT) !in seenNames) {
                        found += DetectedTakeoutZip(
                            uri = Uri.fromFile(f),
                            displayName = f.name,
                            sizeBytes = f.length(),
                            modifiedMs = f.lastModified()
                        )
                    }
                }
            }
            return found.sortedBy { it.displayName.lowercase(Locale.ROOT) }
        }

        fun isTakeoutArchiveFilename(name: String): Boolean {
            val lower = name.trim().lowercase(Locale.ROOT)
            return lower.startsWith("takeout-") && lower.endsWith(".zip")
        }

        fun deleteSourceZipIfPermitted(context: Context, uri: Uri): Boolean {
            if (uri.scheme == "file") {
                return uri.path?.let { File(it).delete() } == true
            }
            return runCatching {
                if (DocumentsContract.isDocumentUri(context, uri)) {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                } else {
                    context.contentResolver.delete(uri, null, null) > 0
                }
            }.getOrDefault(false)
        }

        fun indexSidecarEntry(
            map: MutableMap<String, TakeoutSidecarMetadata>,
            jsonEntryName: String,
            meta: TakeoutSidecarMetadata
        ) {
            val norm = jsonEntryName.replace('\\', '/').lowercase(Locale.ROOT)
            val withoutJson = norm.removeSuffix(".json")
            map[withoutJson] = meta

            // Strip `.supplemental-metadata` AND Google Takeout truncated variants (`.suppl`, `.supplementa`, `.su`, etc.)
            val supplementalStripped = withoutJson.replace(
                Regex("\\.suppl[a-z\\-]*(\\(\\d+\\))?$"),
                "$1"
            )
            map[supplementalStripped] = meta
            val withoutSupDot = withoutJson.substringBefore(".supplemental-metadata")
            map[withoutSupDot] = meta

            val dir = norm.substringBeforeLast('/', "")
            meta.title?.trim()?.takeIf { it.isNotBlank() }?.let { t ->
                map["$dir/${t.lowercase(Locale.ROOT)}"] = meta
            }
        }

        fun lookupSidecar(
            map: Map<String, TakeoutSidecarMetadata>,
            mediaEntryName: String,
            filename: String
        ): TakeoutSidecarMetadata? {
            val norm = mediaEntryName.replace('\\', '/').lowercase(Locale.ROOT)
            val dir = norm.substringBeforeLast('/', "")
            val cleanLower = filename.lowercase(Locale.ROOT)
            val stem = cleanLower.substringBeforeLast('.')
            return map[norm]
                ?: map["$dir/$cleanLower"]
                ?: map[norm.substringBeforeLast('.')]
                ?: map["$dir/$stem"]
        }

        fun formatExifDms(decimal: Double): String {
            val absVal = kotlin.math.abs(decimal)
            val deg = absVal.toInt()
            val minFull = (absVal - deg) * 60.0
            val min = minFull.toInt()
            val sec = ((minFull - min) * 60000.0).toInt()
            return "$deg/1,$min/1,$sec/1000"
        }

        fun mimeForFilename(filename: String): String? {
            return when (filename.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "heic" -> "image/heic"
                "mp4" -> "video/mp4"
                "mov" -> "video/quicktime"
                "mkv" -> "video/x-matroska"
                else -> null
            }
        }

        fun extractTakeoutAlbumName(entryPath: String): String {
            val norm = entryPath.replace('\\', '/').trim('/')
            val parent = norm.substringBeforeLast('/', "")
            val folder = parent.substringAfterLast('/').trim()
            return if (folder.isBlank() ||
                folder.equals("Takeout", ignoreCase = true) ||
                folder.equals("Google Photos", ignoreCase = true)
            ) {
                "Takeout Library"
            } else {
                folder
            }
        }

        fun parseTakeoutSidecarJson(rawJson: String?): TakeoutSidecarMetadata? {
            if (rawJson.isNullOrBlank()) return null
            return runCatching {
                val json = JSONObject(rawJson)
                val title = json.optString("title").takeIf { it.isNotBlank() }
                val takenSec = json.optJSONObject("photoTakenTime")
                    ?.optString("timestamp")
                    ?.toLongOrNull()
                    ?.takeIf { it > 0L }
                    ?: json.optJSONObject("creationTime")
                        ?.optString("timestamp")
                        ?.toLongOrNull()
                        ?.takeIf { it > 0L }
                val takenMs = takenSec?.times(1000L)

                val geo = json.optJSONObject("geoData") ?: json.optJSONObject("geoDataExif")
                val lat = geo?.optDouble("latitude", 0.0)?.takeIf { !it.isNaN() && it != 0.0 }
                val lon = geo?.optDouble("longitude", 0.0)?.takeIf { !it.isNaN() && it != 0.0 }

                TakeoutSidecarMetadata(
                    title = title,
                    photoTakenTimeMs = takenMs,
                    latitude = lat,
                    longitude = lon
                )
            }.getOrNull()
        }
    }
}
