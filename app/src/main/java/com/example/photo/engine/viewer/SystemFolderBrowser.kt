package com.example.photo.engine.viewer

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

data class SafFolderNode(
    val name: String,
    val treeUri: Uri,
    val documentId: String,
    val documentUri: Uri
)

data class SystemFolderNode(
    val name: String,
    val relativePath: String,
    val subfolderCount: Int = 0,
    val isDirectlyWritable: Boolean = true,
    val safNode: SafFolderNode? = null
)

data class FolderCreationResult(
    val success: Boolean,
    val createdNode: SystemFolderNode? = null,
    val errorMessage: String? = null
)

/**
 * Device-wide folder browser, `+ New Folder` creator, filename sanitizer, and scoped-storage-safe
 * PDF writer supporting `MediaStore.Files` (`Documents` & `Download` trees), direct filesystem paths,
 * and Storage Access Framework (`DocumentsContract`) trees.
 */
object SystemFolderBrowser {

    private const val DIR_DOCUMENTS = "Documents"
    private const val DIR_DOWNLOAD = "Download"
    private const val DIR_PICTURES = "Pictures"
    private const val DIR_DCIM = "DCIM"

    private val INVALID_PATH_CHARS_REGEX = Regex("""[/\\:*?"<>|\u0000-\u001F]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun sanitizeExportBaseName(raw: String, extension: String = "pdf"): String {
        val extLower = extension.lowercase().trimStart('.')
        return raw
            .replace(INVALID_PATH_CHARS_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .removeSuffix(".$extLower")
            .removeSuffix(".${extLower.uppercase()}")
            .trim()
    }

    fun sanitizePdfBaseName(raw: String): String = sanitizeExportBaseName(raw, "pdf")

    fun ensureExportFileName(baseNameOrWithExt: String, extension: String = "pdf"): String {
        val ext = extension.lowercase().trimStart('.').ifBlank { "pdf" }
        val cleanedBase = sanitizeExportBaseName(baseNameOrWithExt, ext).ifBlank { "Glimpse_Document" }
        return "$cleanedBase.$ext"
    }

    fun ensurePdfFileName(baseNameOrWithExt: String): String = ensureExportFileName(baseNameOrWithExt, "pdf")

    fun sanitizeFolderName(raw: String): String {
        return raw
            .replace(INVALID_PATH_CHARS_REGEX, "")
            .trim()
            .trimStart('.')
            .trim()
    }

    fun isMediaStorePdfWritableRelativePath(relativePath: String): Boolean {
        val normalized = normalizeRelativePath(relativePath)
        return normalized == DIR_DOCUMENTS ||
            normalized.startsWith("$DIR_DOCUMENTS/") ||
            normalized == DIR_DOWNLOAD ||
            normalized.startsWith("$DIR_DOWNLOAD/")
    }

    fun normalizeRelativePath(path: String): String {
        return path
            .replace('\\', '/')
            .trim()
            .trim('/')
    }

    fun parseBreadcrumbs(relativePath: String): List<Pair<String, String>> {
        val normalized = normalizeRelativePath(relativePath)
        val crumbs = mutableListOf("Internal Storage" to "")
        if (normalized.isEmpty()) return crumbs
        val acc = StringBuilder()
        normalized.split('/').filter { it.isNotBlank() }.forEach { segment ->
            if (acc.isNotEmpty()) acc.append('/')
            acc.append(segment)
            crumbs += segment to acc.toString()
        }
        return crumbs
    }

    fun parentRelativePath(relativePath: String): String {
        val normalized = normalizeRelativePath(relativePath)
        val idx = normalized.lastIndexOf('/')
        return if (idx <= 0) "" else normalized.substring(0, idx)
    }

    fun resolveSafRootNode(context: Context, treeUri: Uri): SafFolderNode? {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            var displayName: String? = null
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    displayName = cursor.getString(0)
                }
            }
            val fallbackName = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Selected Folder" }
            SafFolderNode(
                name = displayName?.takeIf { it.isNotBlank() } ?: fallbackName,
                treeUri = treeUri,
                documentId = docId,
                documentUri = docUri
            )
        }.getOrNull()
    }

    fun listSafChildFolders(context: Context, parent: SafFolderNode): List<SafFolderNode> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(parent.treeUri, parent.documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val result = mutableListOf<SafFolderNode>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                if (idIdx < 0 || mimeIdx < 0) return@use
                while (cursor.moveToNext()) {
                    val mime = cursor.getString(mimeIdx) ?: continue
                    if (mime != DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val childId = cursor.getString(idIdx) ?: continue
                    val childName = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        cursor.getString(nameIdx)
                    } else {
                        childId.substringAfterLast('/')
                    }
                    result += SafFolderNode(
                        name = childName,
                        treeUri = parent.treeUri,
                        documentId = childId,
                        documentUri = DocumentsContract.buildDocumentUriUsingTree(parent.treeUri, childId)
                    )
                }
            }
        }
        return result.sortedBy { it.name.lowercase() }
    }

    @Suppress("DEPRECATION")
    fun listChildFolders(
        context: Context,
        currentRelativePath: String,
        sessionCreatedPaths: Set<String> = emptySet()
    ): List<SystemFolderNode> {
        val normalizedParent = normalizeRelativePath(currentRelativePath)
        val rootDir = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val hasAllFilesAccess = Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            Environment.isExternalStorageManager()

        val discoveredByRel = linkedMapOf<String, SystemFolderNode>()

        // 1. Seed standard top-level folders when at Internal Storage root.
        if (normalizedParent.isEmpty()) {
            listOf(
                DIR_DOCUMENTS,
                DIR_DOWNLOAD,
                DIR_PICTURES,
                DIR_DCIM
            ).forEach { seedRel ->
                val dir = rootDir?.let { File(it, seedRel) }
                discoveredByRel[seedRel] = SystemFolderNode(
                    name = seedRel,
                    relativePath = seedRel,
                    subfolderCount = countChildDirectories(dir),
                    isDirectlyWritable = hasAllFilesAccess || isMediaStorePdfWritableRelativePath(seedRel)
                )
            }
        } else if (normalizedParent == DIR_DOCUMENTS) {
            val exportsRel = "$DIR_DOCUMENTS/Glimpse_Exports"
            val dir = rootDir?.let { File(it, exportsRel) }
            discoveredByRel[exportsRel] = SystemFolderNode(
                name = "Glimpse_Exports",
                relativePath = exportsRel,
                subfolderCount = countChildDirectories(dir),
                isDirectlyWritable = true
            )
        }

        // 2. Direct filesystem directory enumeration.
        val parentFile = when {
            rootDir == null -> null
            normalizedParent.isEmpty() -> rootDir
            else -> File(rootDir, normalizedParent)
        }
        parentFile?.listFiles { file ->
            file.isDirectory && !file.name.startsWith(".") && file.name != "Android"
        }?.forEach { childDir ->
            val childRel = if (normalizedParent.isEmpty()) {
                childDir.name
            } else {
                "$normalizedParent/${childDir.name}"
            }
            discoveredByRel[childRel] = SystemFolderNode(
                name = childDir.name,
                relativePath = childRel,
                subfolderCount = countChildDirectories(childDir),
                isDirectlyWritable = hasAllFilesAccess || isMediaStorePdfWritableRelativePath(childRel)
            )
        }

        // 3. Query MediaStore.Files for relative paths (finds app/media subfolders under Scoped Storage).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreChildPaths(context, normalizedParent).forEach { childRel ->
                if (!discoveredByRel.containsKey(childRel)) {
                    discoveredByRel[childRel] = SystemFolderNode(
                        name = childRel.substringAfterLast('/'),
                        relativePath = childRel,
                        subfolderCount = 0,
                        isDirectlyWritable = hasAllFilesAccess || isMediaStorePdfWritableRelativePath(childRel)
                    )
                }
            }
        }

        // 4. Merge folders created during this session via `+ New Folder`.
        sessionCreatedPaths.forEach { createdRel ->
            val normCreated = normalizeRelativePath(createdRel)
            if (parentRelativePath(normCreated) == normalizedParent && normCreated.isNotBlank()) {
                discoveredByRel.putIfAbsent(
                    normCreated,
                    SystemFolderNode(
                        name = normCreated.substringAfterLast('/'),
                        relativePath = normCreated,
                        subfolderCount = 0,
                        isDirectlyWritable = hasAllFilesAccess || isMediaStorePdfWritableRelativePath(normCreated)
                    )
                )
            }
        }

        return discoveredByRel.values.sortedWith(
            compareBy<SystemFolderNode>(
                { !it.isDirectlyWritable },
                { it.name.lowercase() }
            )
        )
    }

    @Suppress("DEPRECATION")
    fun createSubfolder(
        context: Context,
        parentRelativePath: String,
        parentSafNode: SafFolderNode?,
        rawFolderName: String
    ): FolderCreationResult {
        val cleanName = sanitizeFolderName(rawFolderName)
        if (cleanName.isBlank()) {
            return FolderCreationResult(false, errorMessage = "Enter a valid folder name")
        }

        if (parentSafNode != null) {
            val existing = listSafChildFolders(context, parentSafNode)
                .firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
            val createdSaf = existing ?: runCatching {
                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentSafNode.documentUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    cleanName
                ) ?: return@runCatching null
                val createdDocId = DocumentsContract.getDocumentId(createdUri)
                SafFolderNode(
                    name = cleanName,
                    treeUri = parentSafNode.treeUri,
                    documentId = createdDocId,
                    documentUri = createdUri
                )
            }.getOrNull()

            return if (createdSaf != null) {
                FolderCreationResult(
                    success = true,
                    createdNode = SystemFolderNode(
                        name = cleanName,
                        relativePath = normalizeRelativePath("$parentRelativePath/$cleanName"),
                        isDirectlyWritable = true,
                        safNode = createdSaf
                    )
                )
            } else {
                FolderCreationResult(false, errorMessage = "Could not create folder in selected directory")
            }
        }

        val normParent = normalizeRelativePath(parentRelativePath)
        val childRel = if (normParent.isEmpty()) cleanName else "$normParent/$cleanName"
        val hasAllFilesAccess = Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            Environment.isExternalStorageManager()

        val rootDir = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val createdOnDisk = rootDir?.let { root ->
            val dir = File(root, childRel)
            dir.exists() || runCatching { dir.mkdirs() }.getOrDefault(false)
        } ?: false

        // MediaStore.Files auto-creates nested folders under Documents and Download during PDF write.
        val mediaStoreAllowed = isMediaStorePdfWritableRelativePath(childRel)
        if (!createdOnDisk && !mediaStoreAllowed && !hasAllFilesAccess) {
            return FolderCreationResult(
                success = false,
                errorMessage = "Choose Documents, Download, or use System Picker to create folders here"
            )
        }

        return FolderCreationResult(
            success = true,
            createdNode = SystemFolderNode(
                name = cleanName,
                relativePath = childRel,
                isDirectlyWritable = createdOnDisk || mediaStoreAllowed || hasAllFilesAccess
            )
        )
    }

    @Suppress("DEPRECATION")
    fun writePdfBytesToDestination(
        context: Context,
        relativePath: String,
        safTargetNode: SafFolderNode?,
        fileName: String,
        bytes: ByteArray
    ): ViewerExportResult? = writeExportBytesToDestination(
        context = context,
        relativePath = relativePath,
        safTargetNode = safTargetNode,
        fileName = fileName,
        extension = "pdf",
        mimeType = "application/pdf",
        bytes = bytes
    )

    @Suppress("DEPRECATION")
    fun writeExportBytesToDestination(
        context: Context,
        relativePath: String,
        safTargetNode: SafFolderNode?,
        fileName: String,
        extension: String,
        mimeType: String,
        bytes: ByteArray
    ): ViewerExportResult? {
        val finalName = ensureExportFileName(fileName, extension)

        // Mode A: SAF DocumentsContract tree (SD card, Downloads, custom restricted dir)
        if (safTargetNode != null) {
            return runCatching {
                val resolver = context.contentResolver
                val createdUri = DocumentsContract.createDocument(
                    resolver,
                    safTargetNode.documentUri,
                    mimeType,
                    finalName
                ) ?: return@runCatching null
                resolver.openOutputStream(createdUri)?.use { it.write(bytes) } ?: return@runCatching null
                ViewerExportResult(
                    uri = createdUri,
                    displayName = finalName,
                    mimeType = mimeType,
                    folderDisplay = safTargetNode.name
                )
            }.getOrNull()
        }

        val normRel = normalizeRelativePath(relativePath).ifBlank {
            "$DIR_DOCUMENTS/Glimpse_Exports"
        }

        // Mode B: Android 10+ Scoped Storage MediaStore.Files (Documents or Download subtrees)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isMediaStorePdfWritableRelativePath(normRel)) {
            val mediaUri = runCatching {
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, normRel)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Files.getContentUri("external"), cv) ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                cv.clear()
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, cv, null, null)
                uri
            }.getOrNull()

            if (mediaUri != null) {
                return ViewerExportResult(
                    uri = mediaUri,
                    displayName = finalName,
                    mimeType = mimeType,
                    folderDisplay = normRel
                )
            }
        }

        // Mode C: Direct File write (Android <= 9 or MANAGE_EXTERNAL_STORAGE / writable dir)
        return runCatching {
            val rootDir = Environment.getExternalStorageDirectory()
            val targetDir = File(rootDir, normRel)
            if (!targetDir.exists()) targetDir.mkdirs()
            val outFile = File(targetDir, finalName)
            FileOutputStream(outFile).use { it.write(bytes) }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf(mimeType),
                null
            )
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            ViewerExportResult(
                uri = uri,
                displayName = finalName,
                mimeType = mimeType,
                folderDisplay = normRel
            )
        }.getOrNull()
    }

    fun openPdfUri(context: Context, uri: Uri): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open PDF"))
            true
        }.getOrDefault(false)
    }

    private fun countChildDirectories(dir: File?): Int {
        if (dir == null || !dir.exists() || !dir.isDirectory) return 0
        return runCatching {
            dir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }?.size ?: 0
        }.getOrDefault(0)
    }

    private fun queryMediaStoreChildPaths(
        context: Context,
        normalizedParent: String
    ): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptySet()
        val result = linkedSetOf<String>()
        val projection = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH)
        val selection = if (normalizedParent.isEmpty()) {
            null
        } else {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        }
        val args = if (normalizedParent.isEmpty()) {
            null
        } else {
            arrayOf("$normalizedParent/%")
        }

        runCatching {
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                selection,
                args,
                null
            )?.use { cursor ->
                val relIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                if (relIdx < 0) return@use
                while (cursor.moveToNext() && result.size < 160) {
                    val raw = normalizeRelativePath(cursor.getString(relIdx) ?: continue)
                    if (raw.isEmpty()) continue
                    if (normalizedParent.isEmpty()) {
                        val top = raw.substringBefore('/')
                        if (top.isNotBlank() && top != "Android") result += top
                    } else if (raw.startsWith("$normalizedParent/")) {
                        val rest = raw.removePrefix("$normalizedParent/")
                        val immediate = rest.substringBefore('/')
                        if (immediate.isNotBlank()) {
                            result += "$normalizedParent/$immediate"
                        }
                    }
                }
            }
        }
        return result
    }
}
