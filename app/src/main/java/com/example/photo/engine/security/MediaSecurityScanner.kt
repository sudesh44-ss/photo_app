package com.example.photo.engine.security

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Debug
import androidx.core.app.NotificationCompat
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.engine.service.NotificationHelper
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.util.Locale

data class SecurityAlertItem(
    val issueType: String,
    val title: String,
    val explanation: String,
    val fileName: String,
    val filePath: String,
    val folderPath: String,
    val lastModifiedMs: Long,
    val fileSizeBytes: Long,
    val isCritical: Boolean
) {
    val dedupKey: String get() = "$filePath|$lastModifiedMs"
}

/**
 * Lightweight 2-tier on-device media safety scanner.
 *
 * - Always-on baseline: magic-byte header validation for media extensions
 *   (catches disguised `.apk`/`.zip`/ELF/PE/script/PDF files renamed to `.jpg`/`.mp4`).
 * - Deep checks (only when Suspicious Mode is enabled): JPEG/PNG trailing data
 *   indicators (steganography heuristic), double extensions, and oversized hidden dot-files.
 *
 * Streams only the first few header bytes and tail bytes—never loads full files into RAM.
 */
object MediaSecurityScanner {

    const val CHANNEL_SECURITY_ALERTS = "security_alerts"
    const val CHANNEL_SECURITY_ALERTS_NAME = "Security & Suspicious File Alerts"

    const val EXTRA_SECURITY_ALERT_TYPE = "extra_security_alert_type"
    const val EXTRA_SECURITY_ALERT_TITLE = "extra_security_alert_title"
    const val EXTRA_SECURITY_ALERT_EXPLANATION = "extra_security_alert_explanation"
    const val EXTRA_SECURITY_ALERT_NAME = "extra_security_alert_name"
    const val EXTRA_SECURITY_ALERT_PATH = "extra_security_alert_path"
    const val EXTRA_SECURITY_ALERT_FOLDER = "extra_security_alert_folder"
    const val EXTRA_SECURITY_ALERT_MODIFIED = "extra_security_alert_modified"
    const val EXTRA_SECURITY_ALERT_SIZE = "extra_security_alert_size"
    const val EXTRA_SECURITY_ALERT_CRITICAL = "extra_security_alert_critical"

    private const val PREFS_NAME = "glimpse_security_prefs"
    private const val KEY_TRUSTED_FILES = "trusted_file_keys"
    private const val KEY_ALERTED_FILES = "alerted_file_keys"
    private const val MAX_STORED_KEYS = 500
    private const val TRAILING_DATA_THRESHOLD_BYTES = 16L * 1024L
    private const val HIDDEN_HEAVY_FILE_THRESHOLD_BYTES = 1024L * 1024L
    private const val TAIL_READ_BYTES = 64 * 1024

    private val MEDIA_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif",
        "mp4", "mkv", "mov", "avi", "webm", "3gp"
    )
    private val DANGEROUS_EXTENSIONS = setOf(
        "apk", "xapk", "apks", "exe", "msi", "sh", "bat", "cmd", "ps1", "js", "jar", "dex", "so", "elf"
    )
    private val DOUBLE_EXT_SECOND = setOf(
        "apk", "exe", "sh", "bat", "jar", "zip", "rar", "7z", "pdf"
    )
    private val PNG_IEND_TRAILER = byteArrayOf(
        0x00, 0x00, 0x00, 0x00,
        0x49, 0x45, 0x4E, 0x44,
        0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
    )

    fun isDebuggerAttached(): Boolean = runCatching { Debug.isDebuggerConnected() }.getOrDefault(false)

    fun ensureSecurityChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_SECURITY_ALERTS) != null) return
        val channel = NotificationChannel(
            CHANNEL_SECURITY_ALERTS,
            CHANNEL_SECURITY_ALERTS_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when disguised, tampered, or suspicious media files are detected"
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun scanFile(file: File, suspiciousMode: Boolean): SecurityAlertItem? {
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        val name = file.name
        val lower = name.lowercase(Locale.US)
        val path = file.absolutePath
        val folder = file.parent ?: ""
        val size = file.length()
        val modified = file.lastModified()
        if (size <= 0L) return null

        val ext = lower.substringAfterLast('.', "")

        // Tier 1: Always-on baseline magic-byte check for media extensions
        if (ext in MEDIA_EXTENSIONS) {
            val header = readHeaderBytes(file, 16)
            val disguisedAs = detectDisguisedPayload(header)
            if (disguisedAs != null) {
                return SecurityAlertItem(
                    issueType = "Disguised File",
                    title = "Security Warning: Disguised File Detected",
                    explanation = "This file uses a .$ext media extension, but its header matches $disguisedAs. Do not execute or extract it.",
                    fileName = name,
                    filePath = path,
                    folderPath = folder,
                    lastModifiedMs = modified,
                    fileSizeBytes = size,
                    isCritical = true
                )
            }
        }

        if (!suspiciousMode) return null

        // Tier 2: Deep heuristic checks when Suspicious Mode is enabled
        val parts = lower.split('.')
        if (parts.size >= 3) {
            val lastExt = parts.last()
            val prevExt = parts[parts.size - 2]
            if ((lastExt in DANGEROUS_EXTENSIONS && prevExt in MEDIA_EXTENSIONS) ||
                (lastExt in MEDIA_EXTENSIONS && prevExt in DOUBLE_EXT_SECOND)
            ) {
                return SecurityAlertItem(
                    issueType = "Double Extension",
                    title = "Suspicious Double Extension Detected",
                    explanation = "This filename combines .$prevExt and .$lastExt, a pattern commonly used to disguise risky files.",
                    fileName = name,
                    filePath = path,
                    folderPath = folder,
                    lastModifiedMs = modified,
                    fileSizeBytes = size,
                    isCritical = false
                )
            }
        }

        if (name.startsWith(".") && size >= HIDDEN_HEAVY_FILE_THRESHOLD_BYTES && ext !in setOf("nomedia")) {
            val mb = String.format(Locale.US, "%.1f MB", size / (1024.0 * 1024.0))
            return SecurityAlertItem(
                issueType = "Hidden Heavy File",
                title = "Hidden Large File Detected",
                explanation = "A hidden dot-file ($mb) was found inside a media folder. Review whether you recognize it.",
                fileName = name,
                filePath = path,
                folderPath = folder,
                lastModifiedMs = modified,
                fileSizeBytes = size,
                isCritical = false
            )
        }

        // Trailing data (steganography / appended archive indicator) for JPEG & PNG
        if (ext == "jpg" || ext == "jpeg") {
            val trailingBytes = detectJpegTrailingBytes(file, size)
            if (trailingBytes > TRAILING_DATA_THRESHOLD_BYTES) {
                val kb = trailingBytes / 1024L
                return SecurityAlertItem(
                    issueType = "Extra Trailing Data",
                    title = "Suspicious Trailing Data in JPEG",
                    explanation = "Found approximately $kb KB of extra bytes appended after the JPEG end marker (FF D9). This can indicate hidden or appended data.",
                    fileName = name,
                    filePath = path,
                    folderPath = folder,
                    lastModifiedMs = modified,
                    fileSizeBytes = size,
                    isCritical = false
                )
            }
        } else if (ext == "png") {
            val trailingBytes = detectPngTrailingBytes(file, size)
            if (trailingBytes > TRAILING_DATA_THRESHOLD_BYTES) {
                val kb = trailingBytes / 1024L
                return SecurityAlertItem(
                    issueType = "Extra Trailing Data",
                    title = "Suspicious Trailing Data in PNG",
                    explanation = "Found approximately $kb KB of extra bytes appended after the PNG IEND chunk. This can indicate hidden or appended data.",
                    fileName = name,
                    filePath = path,
                    folderPath = folder,
                    lastModifiedMs = modified,
                    fileSizeBytes = size,
                    isCritical = false
                )
            }
        }

        return null
    }

    fun isTrusted(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_TRUSTED_FILES, emptySet())?.contains(key) == true
    }

    fun trustFile(context: Context, alert: SecurityAlertItem) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_TRUSTED_FILES, emptySet())?.toMutableSet() ?: mutableSetOf()
        updated.add(alert.dedupKey)
        val trimmed = if (updated.size > MAX_STORED_KEYS) updated.toList().takeLast(MAX_STORED_KEYS).toSet() else updated
        prefs.edit().putStringSet(KEY_TRUSTED_FILES, trimmed).apply()
    }

    private fun wasAlreadyAlerted(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_ALERTED_FILES, emptySet())?.contains(key) == true
    }

    private fun markAlerted(context: Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_ALERTED_FILES, emptySet())?.toMutableSet() ?: mutableSetOf()
        updated.add(key)
        val trimmed = if (updated.size > MAX_STORED_KEYS) updated.toList().takeLast(MAX_STORED_KEYS).toSet() else updated
        prefs.edit().putStringSet(KEY_ALERTED_FILES, trimmed).apply()
    }

    fun postAlertNotification(context: Context, alert: SecurityAlertItem): Boolean {
        if (isTrusted(context, alert.dedupKey) || wasAlreadyAlerted(context, alert.dedupKey)) {
            return false
        }
        ensureSecurityChannel(context)
        markAlerted(context, alert.dedupKey)
        if (!NotificationHelper.hasNotificationPermission(context)) return true

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SECURITY_ALERT_TYPE, alert.issueType)
            putExtra(EXTRA_SECURITY_ALERT_TITLE, alert.title)
            putExtra(EXTRA_SECURITY_ALERT_EXPLANATION, alert.explanation)
            putExtra(EXTRA_SECURITY_ALERT_NAME, alert.fileName)
            putExtra(EXTRA_SECURITY_ALERT_PATH, alert.filePath)
            putExtra(EXTRA_SECURITY_ALERT_FOLDER, alert.folderPath)
            putExtra(EXTRA_SECURITY_ALERT_MODIFIED, alert.lastModifiedMs)
            putExtra(EXTRA_SECURITY_ALERT_SIZE, alert.fileSizeBytes)
            putExtra(EXTRA_SECURITY_ALERT_CRITICAL, alert.isCritical)
        }
        val notifId = 7100 + (alert.dedupKey.hashCode() and 0x0FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val displayLocation = alert.folderPath.removePrefix("/storage/emulated/0/").ifBlank { alert.folderPath }
        val body = "${alert.fileName}\n$displayLocation"
        val notification = NotificationCompat.Builder(context, CHANNEL_SECURITY_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(alert.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n${alert.explanation}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(notifId, notification)
        return true
    }

    fun alertFromIntent(intent: Intent?): SecurityAlertItem? {
        if (intent == null) return null
        val path = intent.getStringExtra(EXTRA_SECURITY_ALERT_PATH)?.takeIf { it.isNotBlank() } ?: return null
        return SecurityAlertItem(
            issueType = intent.getStringExtra(EXTRA_SECURITY_ALERT_TYPE) ?: "Security Alert",
            title = intent.getStringExtra(EXTRA_SECURITY_ALERT_TITLE) ?: "Security Warning",
            explanation = intent.getStringExtra(EXTRA_SECURITY_ALERT_EXPLANATION) ?: "This file was flagged for review.",
            fileName = intent.getStringExtra(EXTRA_SECURITY_ALERT_NAME) ?: File(path).name,
            filePath = path,
            folderPath = intent.getStringExtra(EXTRA_SECURITY_ALERT_FOLDER) ?: (File(path).parent ?: ""),
            lastModifiedMs = intent.getLongExtra(EXTRA_SECURITY_ALERT_MODIFIED, 0L),
            fileSizeBytes = intent.getLongExtra(EXTRA_SECURITY_ALERT_SIZE, 0L),
            isCritical = intent.getBooleanExtra(EXTRA_SECURITY_ALERT_CRITICAL, false)
        )
    }

    private fun readHeaderBytes(file: File, count: Int): ByteArray {
        return runCatching {
            val buf = ByteArray(count)
            FileInputStream(file).use { stream ->
                val read = stream.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            }
        }.getOrDefault(ByteArray(0))
    }

    private fun detectDisguisedPayload(header: ByteArray): String? {
        if (header.size < 4) return null
        // ZIP / APK / JAR: PK\x03\x04
        if (header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
        ) {
            return "an Archive / APK executable (ZIP signature)"
        }
        // ELF binary: \x7FELF
        if (header[0] == 0x7F.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0x4C.toByte() && header[3] == 0x46.toByte()
        ) {
            return "a Linux/Android native binary (ELF)"
        }
        // Windows PE executable: MZ
        if (header[0] == 0x4D.toByte() && header[1] == 0x5A.toByte()) {
            return "a Windows executable (MZ/PE)"
        }
        // Android DEX: dex\n
        if (header[0] == 0x64.toByte() && header[1] == 0x65.toByte() &&
            header[2] == 0x78.toByte() && header[3] == 0x0A.toByte()
        ) {
            return "an Android Dalvik bytecode file (DEX)"
        }
        // Shell / script shebang: #!
        if (header[0] == 0x23.toByte() && header[1] == 0x21.toByte()) {
            return "an executable script (#!)"
        }
        // PDF disguised as image/video
        if (header[0] == 0x25.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
        ) {
            return "a PDF document"
        }
        return null
    }

    private fun detectJpegTrailingBytes(file: File, fileSize: Long): Long {
        if (fileSize < 128L) return 0L
        return runCatching {
            val readLen = minOf(fileSize, TAIL_READ_BYTES.toLong()).toInt()
            val startPos = fileSize - readLen
            val buf = ByteArray(readLen)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(startPos)
                raf.readFully(buf)
            }
            // Scan backwards for JPEG EOI marker (0xFF 0xD9)
            for (i in buf.size - 2 downTo 0) {
                if (buf[i] == 0xFF.toByte() && buf[i + 1] == 0xD9.toByte()) {
                    val trailing = buf.size - (i + 2)
                    return@runCatching trailing.toLong()
                }
            }
            0L
        }.getOrDefault(0L)
    }

    private fun detectPngTrailingBytes(file: File, fileSize: Long): Long {
        if (fileSize < 128L) return 0L
        return runCatching {
            val readLen = minOf(fileSize, TAIL_READ_BYTES.toLong()).toInt()
            val startPos = fileSize - readLen
            val buf = ByteArray(readLen)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(startPos)
                raf.readFully(buf)
            }
            val markerLen = PNG_IEND_TRAILER.size
            outer@ for (i in buf.size - markerLen downTo 0) {
                for (j in 0 until markerLen) {
                    if (buf[i + j] != PNG_IEND_TRAILER[j]) continue@outer
                }
                return@runCatching (buf.size - (i + markerLen)).toLong()
            }
            0L
        }.getOrDefault(0L)
    }
}
