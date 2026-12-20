package com.example.photo.engine.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class SystemFolderTransferResult(
    val success: Boolean,
    val destUri: Uri? = null,
    val destPath: String? = null,
    val destFilename: String? = null,
    val folderDisplay: String = "",
    val errorMessage: String? = null
)

/**
 * Centralized privileged storage helper for Glimpse (`103423.jpg`).
 *
 * When `MANAGE_EXTERNAL_STORAGE` (All Files Access) is granted once, file writes, renames,
 * original overwrites, and deletes run directly against the filesystem/MediaStore without
 * triggering repeated Android 11+ per-file `Allow Glimpse to modify this photo?` popups,
 * and MediaScanner indexing is dispatched non-blockingly on `Dispatchers.IO`.
 */
object MediaStorageManager {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun hasAllFilesAccess(
        sdkInt: Int = Build.VERSION.SDK_INT,
        isExternalManagerProvider: () -> Boolean = { Environment.isExternalStorageManager() }
    ): Boolean {
        if (sdkInt < Build.VERSION_CODES.R) return true
        return runCatching { isExternalManagerProvider() }.getOrDefault(false)
    }

    fun hasManageMediaAccess(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
        canManageMediaProvider: (Context) -> Boolean = { ctx ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaStore.canManageMedia(ctx)
            } else {
                false
            }
        }
    ): Boolean {
        if (sdkInt < Build.VERSION_CODES.S) return false
        return runCatching { canManageMediaProvider(context) }.getOrDefault(false)
    }

    fun canInstantManageMedia(context: Context): Boolean =
        hasAllFilesAccess() || hasManageMediaAccess(context)

    fun createManageMediaSettingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val packageIntent = Intent(
                Settings.ACTION_REQUEST_MANAGE_MEDIA,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (packageIntent.resolveActivity(context.packageManager) != null) {
                return packageIntent
            }
        }
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun shouldShowOneTimeAllFilesPrompt(
        hasPromptedBefore: Boolean,
        allFilesGranted: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean = sdkInt >= Build.VERSION_CODES.R && !allFilesGranted && !hasPromptedBefore

    fun createAllFilesAccessSettingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val packageSpecific = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (packageSpecific.resolveActivity(context.packageManager) != null) {
                return packageSpecific
            }
            return Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun overwriteFileDirectlyIfPermitted(
        sourcePath: String,
        encodedBytes: ByteArray
    ): Boolean {
        if (!hasAllFilesAccess() || sourcePath.isBlank()) return false
        return runCatching {
            val targetFile = File(sourcePath)
            val parent = targetFile.parentFile ?: return@runCatching false
            if (!parent.exists() && !parent.mkdirs()) return@runCatching false
            FileOutputStream(targetFile, false).use { out ->
                out.write(encodedBytes)
                out.fd.sync()
            }
            true
        }.getOrDefault(false)
    }

    fun renameFileDirectlyIfPermitted(
        filePath: String,
        newFullName: String
    ): File? {
        if (!hasAllFilesAccess() || filePath.isBlank()) return null
        return runCatching {
            val oldFile = File(filePath)
            val parent = oldFile.parentFile ?: return@runCatching null
            if (!oldFile.exists()) return@runCatching null
            val destFile = File(parent, newFullName)
            if (destFile.exists() && !destFile.absolutePath.equals(oldFile.absolutePath, ignoreCase = true)) {
                return@runCatching null
            }
            if (oldFile.renameTo(destFile)) destFile else null
        }.getOrNull()
    }

    fun deleteMediaDirectlyIfPermitted(
        context: Context,
        uris: List<Uri>,
        filePaths: List<String> = emptyList()
    ): Boolean {
        val allFiles = hasAllFilesAccess()
        val manageMedia = hasManageMediaAccess(context)
        if ((!allFiles && !manageMedia) || (uris.isEmpty() && filePaths.isEmpty())) return false
        val resolver = context.contentResolver
        val deletedPaths = mutableListOf<String>()
        var allRemoved = true

        if (allFiles) {
            val resolvedPaths = filePaths.filter { it.isNotBlank() }.ifEmpty {
                resolveFilePathsForUris(context, uris)
            }
            resolvedPaths.forEach { path ->
                val file = File(path)
                if (file.exists()) {
                    val removed = runCatching { file.delete() }.getOrDefault(false)
                    if (removed) {
                        deletedPaths.add(file.absolutePath)
                    } else {
                        allRemoved = false
                    }
                }
            }
        }

        var mediaDeletedCount = 0
        uris.forEach { uri ->
            val rows = runCatching { resolver.delete(uri, null, null) }.getOrDefault(0)
            if (rows > 0) mediaDeletedCount++
        }

        if (deletedPaths.isNotEmpty()) {
            scanPathsAsync(context, deletedPaths)
        }
        return if (allFiles) {
            allRemoved && (deletedPaths.isNotEmpty() || mediaDeletedCount > 0 || uris.isNotEmpty())
        } else {
            mediaDeletedCount > 0
        }
    }

    fun trashMediaDirectlyIfPermitted(
        context: Context,
        uris: List<Uri>,
        isTrashed: Boolean
    ): Boolean {
        if (!canInstantManageMedia(context) || uris.isEmpty()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_TRASHED, if (isTrashed) 1 else 0)
        }
        var updatedCount = 0
        uris.forEach { uri ->
            val rows = runCatching { resolver.update(uri, values, null, null) }.getOrDefault(0)
            if (rows > 0) updatedCount++
        }
        return updatedCount == uris.size
    }

    fun resolveFilePathsForUris(context: Context, uris: List<Uri>): List<String> {
        val resolver = context.contentResolver
        val paths = mutableListOf<String>()
        uris.forEach { uri ->
            if (uri.scheme == "file") {
                uri.path?.takeIf { it.isNotBlank() }?.let { paths.add(it) }
                return@forEach
            }
            val path = runCatching {
                resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()
            if (!path.isNullOrBlank()) {
                paths.add(path)
            } else {
                val id = runCatching { ContentUris.parseId(uri) }.getOrNull()
                if (id != null && id > 0L) {
                    val baseUri = if (uri.toString().contains("/video/")) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    runCatching {
                        resolver.query(
                            baseUri,
                            arrayOf(MediaStore.MediaColumns.DATA),
                            "${MediaStore.MediaColumns._ID} = ?",
                            arrayOf(id.toString()),
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { paths.add(it) }
                        }
                    }
                }
            }
        }
        return paths
    }

    fun copyOrMoveImageToSystemFolder(
        context: Context,
        sourceUri: Uri,
        sourcePath: String,
        filename: String,
        relativeDestFolder: String,
        isMove: Boolean
    ): SystemFolderTransferResult {
        val normRel = relativeDestFolder.replace('\\', '/').trim().trim('/')
        val folderDisplay = normRel.ifBlank { "Internal Storage" }
        val resolvedSrcPath = sourcePath.takeIf { it.isNotBlank() }
            ?: resolveFilePathsForUris(context, listOf(sourceUri)).firstOrNull().orEmpty()
        val mime = when {
            filename.endsWith(".png", true) -> "image/png"
            filename.endsWith(".webp", true) -> "image/webp"
            else -> "image/jpeg"
        }

        // Fast privileged path when All Files Access is granted: zero system confirmation popups
        if (hasAllFilesAccess()) {
            val rootDir = Environment.getExternalStorageDirectory()
            val destDir = if (normRel.isBlank()) rootDir else File(rootDir, normRel)
            if (!destDir.exists() && !destDir.mkdirs()) {
                return SystemFolderTransferResult(false, errorMessage = "Unable to create destination folder")
            }
            val destFile = resolveUniqueFile(destDir, filename.ifBlank { "Glimpse_${System.currentTimeMillis()}.jpg" })
            val srcFile = resolvedSrcPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }

            if (isMove && srcFile != null) {
                if (srcFile.absolutePath.equals(destFile.absolutePath, ignoreCase = true)) {
                    return SystemFolderTransferResult(true, sourceUri, srcFile.absolutePath, srcFile.name, folderDisplay)
                }
                val moved = runCatching {
                    srcFile.renameTo(destFile) || run {
                        FileInputStream(srcFile).use { input ->
                            FileOutputStream(destFile, false).use { output -> input.copyTo(output) }
                        }
                        srcFile.delete()
                    }
                }.getOrDefault(false)
                if (moved && destFile.exists()) {
                    scanPathsAsync(context, listOf(srcFile.absolutePath, destFile.absolutePath))
                    return SystemFolderTransferResult(
                        success = true,
                        destUri = Uri.fromFile(destFile),
                        destPath = destFile.absolutePath,
                        destFilename = destFile.name,
                        folderDisplay = folderDisplay
                    )
                }
            } else {
                val copied = runCatching {
                    val input = when {
                        srcFile != null -> FileInputStream(srcFile)
                        else -> context.contentResolver.openInputStream(sourceUri)
                    } ?: return@runCatching false
                    input.use { inStream ->
                        FileOutputStream(destFile, false).use { output -> inStream.copyTo(output) }
                    }
                    true
                }.getOrDefault(false)
                if (copied && destFile.exists()) {
                    scanPathsAsync(context, listOf(destFile.absolutePath))
                    return SystemFolderTransferResult(
                        success = true,
                        destUri = Uri.fromFile(destFile),
                        destPath = destFile.absolutePath,
                        destFilename = destFile.name,
                        folderDisplay = folderDisplay
                    )
                }
            }
        }

        // Standard Scoped Storage fallback (Pictures/ & DCIM/ copy)
        return runCatching {
            val resolver = context.contentResolver
            val targetRel = if (normRel.startsWith(Environment.DIRECTORY_PICTURES) || normRel.startsWith(Environment.DIRECTORY_DCIM)) {
                normRel
            } else {
                "${Environment.DIRECTORY_PICTURES}/${normRel.substringAfterLast('/').ifBlank { "Glimpse" }}"
            }
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename.ifBlank { "Glimpse_${System.currentTimeMillis()}.jpg" })
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, targetRel)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                ?: return@runCatching SystemFolderTransferResult(false, errorMessage = "Unable to insert destination file")
            resolver.openOutputStream(insertedUri)?.use { out ->
                val inStream = if (resolvedSrcPath.isNotBlank() && File(resolvedSrcPath).exists()) {
                    FileInputStream(File(resolvedSrcPath))
                } else {
                    resolver.openInputStream(sourceUri)
                }
                inStream?.use { it.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(insertedUri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
            SystemFolderTransferResult(
                success = true,
                destUri = insertedUri,
                destFilename = filename,
                folderDisplay = targetRel
            )
        }.getOrElse {
            SystemFolderTransferResult(false, errorMessage = it.message ?: "Folder transfer failed")
        }
    }

    private fun resolveUniqueFile(dir: File, filename: String): File {
        val candidate = File(dir, filename)
        if (!candidate.exists()) return candidate
        val dot = filename.lastIndexOf('.')
        val stem = if (dot > 0) filename.substring(0, dot) else filename
        val ext = if (dot > 0) filename.substring(dot) else ""
        var idx = 1
        while (idx < 1000) {
            val numbered = File(dir, "${stem}_$idx$ext")
            if (!numbered.exists()) return numbered
            idx++
        }
        return File(dir, "${stem}_${System.currentTimeMillis()}$ext")
    }

    fun scanPathsAsync(
        context: Context,
        paths: List<String>,
        onUriResolved: ((path: String, uri: Uri?) -> Unit)? = null
    ) {
        val clean = paths.filter { it.isNotBlank() }.distinct().toTypedArray()
        if (clean.isEmpty()) return
        val appContext = context.applicationContext
        backgroundScope.launch {
            runCatching {
                MediaScannerConnection.scanFile(appContext, clean, null) { scannedPath, uri ->
                    if (scannedPath != null) {
                        onUriResolved?.invoke(scannedPath, uri)
                    }
                }
            }
        }
    }
}
