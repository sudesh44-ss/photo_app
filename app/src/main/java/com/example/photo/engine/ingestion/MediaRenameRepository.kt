package com.example.photo.engine.ingestion

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.photo.data.MediaRepository
import com.example.photo.model.ScreenshotItem
import java.io.File
import java.util.Locale

data class FilenameSplit(
    val baseName: String,
    val extensionWithDot: String,
    val extensionWithoutDot: String
)

sealed class RenameValidationResult {
    data class Valid(
        val cleanedBaseName: String,
        val newFullFilename: String
    ) : RenameValidationResult()

    data class Unchanged(val fullFilename: String) : RenameValidationResult()

    data class Invalid(val errorMessage: String) : RenameValidationResult()
}

/**
 * Pure filename validation, Scoped Storage [MediaStore] renaming, and sibling conflict helper.
 *
 * Updates device `DISPLAY_NAME` in place while preserving the `MediaStore` ID, URIs, AI
 * embeddings, face clusters, OCR text, Private Notes, and custom albums.
 */
object MediaRenameRepository {

    private val ILLEGAL_FILENAME_CHARS_REGEX = Regex("[\\\\/:*?\"<>|]")
    const val MAX_BASE_NAME_LENGTH = 96

    fun splitFilename(filename: String): FilenameSplit {
        val trimmed = filename.trim()
        val lastDot = trimmed.lastIndexOf('.')
        return if (lastDot > 0 && lastDot < trimmed.lastIndex) {
            val base = trimmed.substring(0, lastDot)
            val extNoDot = trimmed.substring(lastDot + 1)
            FilenameSplit(
                baseName = base,
                extensionWithDot = ".$extNoDot",
                extensionWithoutDot = extNoDot
            )
        } else {
            FilenameSplit(
                baseName = trimmed,
                extensionWithDot = "",
                extensionWithoutDot = ""
            )
        }
    }

    fun containsIllegalCharacters(input: String): Boolean =
        ILLEGAL_FILENAME_CHARS_REGEX.containsMatchIn(input)

    fun sanitizeBaseName(input: String): String =
        input.trim().replace(ILLEGAL_FILENAME_CHARS_REGEX, "_").take(MAX_BASE_NAME_LENGTH)

    fun buildFullFilename(requestedBaseName: String, originalFilename: String): String {
        val trimmed = requestedBaseName.trim()
        val split = splitFilename(originalFilename)
        if (split.extensionWithDot.isEmpty()) return trimmed
        return if (trimmed.endsWith(split.extensionWithDot, ignoreCase = true) &&
            trimmed.length > split.extensionWithDot.length
        ) {
            trimmed
        } else {
            "$trimmed${split.extensionWithDot}"
        }
    }

    fun validateRenameInput(
        currentFilename: String,
        draftBaseName: String,
        existingSiblingNamesInFolder: Set<String> = emptySet(),
        allowNoOp: Boolean = false
    ): RenameValidationResult {
        val trimmed = draftBaseName.trim()
        if (trimmed.isEmpty()) {
            return RenameValidationResult.Invalid("File name cannot be empty")
        }
        if (containsIllegalCharacters(trimmed)) {
            return RenameValidationResult.Invalid("Name cannot contain / \\ : * ? \" < > |")
        }
        if (trimmed == "." || trimmed == "..") {
            return RenameValidationResult.Invalid("Enter a valid file name")
        }
        val split = splitFilename(currentFilename)
        val cleanBase = if (split.extensionWithDot.isNotEmpty() &&
            trimmed.endsWith(split.extensionWithDot, ignoreCase = true) &&
            trimmed.length > split.extensionWithDot.length
        ) {
            trimmed.dropLast(split.extensionWithDot.length).trim()
        } else {
            trimmed
        }
        if (cleanBase.isEmpty()) {
            return RenameValidationResult.Invalid("File name cannot be empty")
        }

        val newFull = buildFullFilename(cleanBase, currentFilename)
        if (newFull == currentFilename) {
            return if (allowNoOp) {
                RenameValidationResult.Unchanged(newFull)
            } else {
                RenameValidationResult.Invalid("Enter a different name")
            }
        }

        val currentLower = currentFilename.trim().lowercase(Locale.ROOT)
        val candidateLower = newFull.lowercase(Locale.ROOT)
        val hasDuplicate = existingSiblingNamesInFolder.any { sibling ->
            val siblingLower = sibling.trim().lowercase(Locale.ROOT)
            siblingLower.isNotEmpty() && siblingLower != currentLower && siblingLower == candidateLower
        }
        if (hasDuplicate) {
            return RenameValidationResult.Invalid("A file named \"$newFull\" already exists in this folder")
        }

        return RenameValidationResult.Valid(
            cleanedBaseName = cleanBase,
            newFullFilename = newFull
        )
    }

    fun collectSiblingFilenames(
        targetFilePath: String,
        targetFilename: String,
        items: List<ScreenshotItem>
    ): Set<String> {
        val parentPath = targetFilePath.takeIf { it.isNotBlank() }?.let { File(it).parent }
        val result = linkedSetOf<String>()
        if (!parentPath.isNullOrBlank()) {
            for (item in items) {
                val itemParent = item.filePath.takeIf { it.isNotBlank() }?.let { File(it).parent }
                if (itemParent != null && itemParent.equals(parentPath, ignoreCase = true)) {
                    if (!item.filename.equals(targetFilename, ignoreCase = false)) {
                        result.add(item.filename)
                    }
                }
            }
            try {
                File(parentPath).list()?.forEach { sibling ->
                    if (sibling != targetFilename) {
                        result.add(sibling)
                    }
                }
            } catch (_: Exception) {
            }
        }
        return result
    }

    fun computeUpdatedFilePath(oldFilePath: String, oldFilename: String, newFilename: String): String? {
        if (oldFilePath.isBlank()) return null
        val file = File(oldFilePath)
        val parent = file.parent
        return if (!parent.isNullOrBlank()) {
            File(parent, newFilename).absolutePath
        } else if (oldFilePath.endsWith(oldFilename)) {
            oldFilePath.removeSuffix(oldFilename) + newFilename
        } else {
            null
        }
    }

    fun renameMediaStoreEntry(
        context: Context,
        uri: Uri,
        currentFilename: String,
        filePath: String,
        requestedBaseName: String,
        siblingFilenamesInFolder: Set<String> = emptySet(),
        commitAfterPermission: Boolean = false,
        onMediaUriScanned: ((Uri) -> Unit)? = null
    ): Pair<MediaRepository.MediaRenameResult, String?> {
        val validation = validateRenameInput(
            currentFilename = currentFilename,
            draftBaseName = requestedBaseName,
            existingSiblingNamesInFolder = siblingFilenamesInFolder,
            allowNoOp = true
        )
        val newFullName = when (validation) {
            is RenameValidationResult.Invalid -> {
                return MediaRepository.MediaRenameResult.Failed(validation.errorMessage) to null
            }
            is RenameValidationResult.Unchanged -> {
                return MediaRepository.MediaRenameResult.Success(validation.fullFilename) to null
            }
            is RenameValidationResult.Valid -> validation.newFullFilename
        }

        if (filePath.isNotBlank()) {
            val oldFile = File(filePath)
            val parentFile = oldFile.parentFile
            if (parentFile != null) {
                val candidateDest = File(parentFile, newFullName)
                if (candidateDest.exists() && !candidateDest.absolutePath.equals(oldFile.absolutePath, ignoreCase = true)) {
                    return MediaRepository.MediaRenameResult.Failed(
                        "A file named \"$newFullName\" already exists in this folder"
                    ) to null
                }
            }
        }

        // Fast zero-popup privileged path when All Files Access (`MANAGE_EXTERNAL_STORAGE`) is granted:
        // Renames on disk immediately (<5ms) and syncs MediaStore asynchronously on Dispatchers.IO.
        val directDest = com.example.photo.engine.storage.MediaStorageManager.renameFileDirectlyIfPermitted(
            filePath = filePath,
            newFullName = newFullName
        )
        if (directDest != null) {
            com.example.photo.engine.storage.MediaStorageManager.scanPathsAsync(
                context = context,
                paths = listOf(filePath, directDest.absolutePath)
            ) { scannedPath, scannedUri ->
                if (scannedPath == directDest.absolutePath && scannedUri != null) {
                    onMediaUriScanned?.invoke(scannedUri)
                }
            }
            return MediaRepository.MediaRenameResult.Success(newFullName) to directDest.absolutePath
        }

        return try {
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, newFullName)
            }
            val updatedRows = context.contentResolver.update(uri, cv, null, null)
            var updatedFilePath = computeUpdatedFilePath(filePath, currentFilename, newFullName)

            if (updatedRows <= 0 && filePath.isNotBlank()) {
                val oldFile = File(filePath)
                if (oldFile.exists() && oldFile.parentFile != null) {
                    val destFile = File(oldFile.parentFile, newFullName)
                    if (!destFile.exists() && oldFile.renameTo(destFile)) {
                        updatedFilePath = destFile.absolutePath
                        com.example.photo.engine.storage.MediaStorageManager.scanPathsAsync(
                            context = context,
                            paths = listOf(oldFile.absolutePath, destFile.absolutePath)
                        ) { scannedPath, scannedUri ->
                            if (scannedPath == destFile.absolutePath && scannedUri != null) {
                                onMediaUriScanned?.invoke(scannedUri)
                            }
                        }
                    } else if (!destFile.exists()) {
                        return MediaRepository.MediaRenameResult.Failed("Unable to rename file on storage") to null
                    }
                } else if (updatedRows <= 0) {
                    return MediaRepository.MediaRenameResult.Failed("Unable to rename file in MediaStore") to null
                }
            }

            MediaRepository.MediaRenameResult.Success(newFullName) to updatedFilePath
        } catch (sec: SecurityException) {
            if (!commitAfterPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pi = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                MediaRepository.MediaRenameResult.RequiresWritePermission(pi.intentSender) to null
            } else if (!commitAfterPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                MediaRepository.MediaRenameResult.RequiresWritePermission(sec.userAction.actionIntent.intentSender) to null
            } else {
                MediaRepository.MediaRenameResult.Failed("Permission denied to rename file") to null
            }
        } catch (e: Exception) {
            MediaRepository.MediaRenameResult.Failed(e.message ?: "Rename failed") to null
        }
    }
}
