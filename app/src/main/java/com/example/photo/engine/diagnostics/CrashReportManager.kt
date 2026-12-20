package com.example.photo.engine.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.example.photo.BuildConfig
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class CrashReportType(val key: String, val badgeLabel: String) {
    CRASH("CRASH", "Crash"),
    ISSUE("ISSUE", "Issue"),
    PROCESS_KILL("PROCESS_KILL", "Process Kill"),
    ANR("ANR", "ANR");

    companion object {
        fun fromKey(raw: String?): CrashReportType {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: ISSUE
        }
    }
}

data class CrashReportEntry(
    val id: String,
    val timestamp: Long,
    val type: CrashReportType,
    val screenName: String,
    val appVersion: String,
    val deviceModel: String,
    val androidVersion: String,
    val exceptionName: String,
    val message: String,
    val plainEnglishSummary: String,
    val fullStackTrace: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestamp", timestamp)
        put("type", type.key)
        put("screenName", screenName)
        put("appVersion", appVersion)
        put("deviceModel", deviceModel)
        put("androidVersion", androidVersion)
        put("exceptionName", exceptionName)
        put("message", message)
        put("plainEnglishSummary", plainEnglishSummary)
        put("fullStackTrace", fullStackTrace)
    }

    fun toTechnicalShareText(): String = buildString {
        appendLine("Glimpse ${type.badgeLabel} Report")
        appendLine("ID: $id")
        appendLine("Screen: $screenName")
        appendLine("App Version: $appVersion")
        appendLine("Device: $deviceModel (Android $androidVersion)")
        appendLine("Exception: $exceptionName")
        if (message.isNotBlank()) appendLine("Message: $message")
        appendLine("Summary: $plainEnglishSummary")
        appendLine()
        appendLine("--- Stack Trace ---")
        append(fullStackTrace)
    }

    companion object {
        fun fromJson(obj: JSONObject): CrashReportEntry? {
            val id = obj.optString("id", "").trim()
            if (id.isBlank()) return null
            val exceptionName = obj.optString("exceptionName", "Throwable")
            val message = obj.optString("message", "")
            val fullStack = obj.optString("fullStackTrace", "")
            val summary = obj.optString("plainEnglishSummary", "").ifBlank {
                CrashReasonExplainer.explain(exceptionName, message, fullStack)
            }
            return CrashReportEntry(
                id = id,
                timestamp = obj.optLong("timestamp", 0L),
                type = CrashReportType.fromKey(obj.optString("type", "ISSUE")),
                screenName = obj.optString("screenName", "Unknown").ifBlank { "Unknown" },
                appVersion = obj.optString("appVersion", BuildConfig.VERSION_NAME),
                deviceModel = obj.optString("deviceModel", "Android"),
                androidVersion = obj.optString("androidVersion", ""),
                exceptionName = exceptionName,
                message = message,
                plainEnglishSummary = summary,
                fullStackTrace = fullStack
            )
        }
    }
}

/**
 * 100% on-device crash & non-fatal issue recorder.
 * Stores lightweight JSON logs inside `context.filesDir/crash_reports/`
 * and keeps at most [MAX_REPORTS] recent entries.
 */
object CrashReportManager {

    const val CRASH_REPORTS_DIR = "crash_reports"
    const val MAX_REPORTS = 30

    private val installed = AtomicBoolean(false)
    private val writeLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var currentScreenName: String = "Launch"
        private set

    private val _reportsVersionFlow = MutableStateFlow(0)
    val reportsVersionFlow: StateFlow<Int> = _reportsVersionFlow.asStateFlow()

    fun updateCurrentScreen(screenName: String) {
        if (screenName.isNotBlank()) {
            currentScreenName = screenName
        }
    }

    fun install(context: Context) {
        appContext = context.applicationContext
        if (!installed.compareAndSet(false, true)) return

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val targetContext = appContext ?: context.applicationContext
                recordReport(
                    context = targetContext,
                    type = CrashReportType.CRASH,
                    tag = thread.name,
                    screen = currentScreenName,
                    throwable = throwable
                )
            } catch (_: Throwable) {
                // Never block Android's default crash teardown.
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun logNonFatal(tag: String, screen: String, throwable: Throwable) {
        val ctx = appContext ?: return
        logNonFatal(ctx, tag, screen, throwable)
    }

    fun logNonFatal(context: Context, tag: String, screen: String, throwable: Throwable) {
        try {
            recordReport(
                context = context.applicationContext,
                type = CrashReportType.ISSUE,
                tag = tag,
                screen = screen.ifBlank { currentScreenName },
                throwable = throwable
            )
        } catch (_: Throwable) {
        }
    }

    fun coroutineExceptionHandler(tag: String, screen: String = ""): CoroutineExceptionHandler =
        CoroutineExceptionHandler { _, throwable ->
            logNonFatal(tag = tag, screen = screen.ifBlank { currentScreenName }, throwable = throwable)
        }

    /**
     * API 30+: Inspects historical OS process exit reasons on cold start so silent
     * `REASON_LOW_MEMORY`, `REASON_ANR`, `REASON_CRASH_NATIVE`, and `REASON_EXCESSIVE_RESOURCE_USAGE`
     * restarts are recorded in the local Bug Report (100% on-device).
     */
    fun recordHistoricalExitReasons(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        Thread({
            try {
                val appCtx = context.applicationContext
                val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@Thread
                val prefs = appCtx.getSharedPreferences("glimpse_diagnostics_prefs", Context.MODE_PRIVATE)
                val lastRecordedTs = prefs.getLong("last_exit_info_timestamp", 0L)
                var newestSeenTs = lastRecordedTs
                val exits = am.getHistoricalProcessExitReasons(appCtx.packageName, 0, 5)
                for (exit in exits) {
                    val ts = exit.timestamp
                    if (ts <= lastRecordedTs) continue
                    if (ts > newestSeenTs) newestSeenTs = ts

                    val (type, label) = when (exit.reason) {
                        ApplicationExitInfo.REASON_LOW_MEMORY -> CrashReportType.PROCESS_KILL to "REASON_LOW_MEMORY"
                        ApplicationExitInfo.REASON_ANR -> CrashReportType.ANR to "REASON_ANR"
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> CrashReportType.CRASH to "REASON_CRASH_NATIVE"
                        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> CrashReportType.PROCESS_KILL to "REASON_EXCESSIVE_RESOURCE_USAGE"
                        else -> continue
                    }

                    val pssMb = exit.pss / 1024L
                    val rssMb = exit.rss / 1024L
                    val desc = exit.description.orEmpty().ifBlank { "No system description provided." }
                    val summary = when (exit.reason) {
                        ApplicationExitInfo.REASON_LOW_MEMORY ->
                            "Android stopped Glimpse in the background to free RAM (${rssMb}MB RSS)."
                        ApplicationExitInfo.REASON_ANR ->
                            "Glimpse stopped responding and was terminated by Android (ANR)."
                        ApplicationExitInfo.REASON_CRASH_NATIVE ->
                            "A native library caused Glimpse to close unexpectedly."
                        else ->
                            "Android stopped Glimpse due to high background resource usage."
                    }
                    val entry = CrashReportEntry(
                        id = "${ts}_${UUID.randomUUID().toString().take(8)}",
                        timestamp = ts,
                        type = type,
                        screenName = "System / Background",
                        appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        deviceModel = buildDeviceModelString(),
                        androidVersion = "${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})",
                        exceptionName = label,
                        message = desc,
                        plainEnglishSummary = summary,
                        fullStackTrace = "Process Exit Reason: $label\nImportance: ${exit.importance}\nPSS: ${pssMb}MB\nRSS: ${rssMb}MB\nDescription: $desc"
                    )
                    synchronized(writeLock) {
                        saveReportToDir(reportsDirectory(appCtx), entry, MAX_REPORTS)
                        notifyChanged()
                    }
                }
                if (newestSeenTs > lastRecordedTs) {
                    prefs.edit().putLong("last_exit_info_timestamp", newestSeenTs).apply()
                }
            } catch (_: Throwable) {
                // Never block app startup.
            }
        }, "GlimpseExitReasonCheck").apply { isDaemon = true }.start()
    }

    fun reportsDirectory(context: Context): File {
        return File(context.filesDir, CRASH_REPORTS_DIR).apply {
            if (!exists()) mkdirs()
        }
    }

    fun loadReports(context: Context): List<CrashReportEntry> {
        return synchronized(writeLock) {
            loadReportsFromDir(reportsDirectory(context))
        }
    }

    fun getReportCount(context: Context): Int {
        return loadReports(context).size
    }

    fun deleteReport(context: Context, reportId: String) {
        synchronized(writeLock) {
            val dir = reportsDirectory(context)
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.forEach { file ->
                if (file.name.contains(reportId)) {
                    file.delete()
                }
            }
            notifyChanged()
        }
    }

    fun clearAll(context: Context) {
        synchronized(writeLock) {
            clearReportsInDir(reportsDirectory(context))
            notifyChanged()
        }
    }

    internal fun recordReport(
        context: Context,
        type: CrashReportType,
        tag: String,
        screen: String,
        throwable: Throwable,
        timestampMs: Long = System.currentTimeMillis()
    ): CrashReportEntry {
        val stackText = formatStackTrace(tag, throwable)
        val excName = throwable::class.java.simpleName.ifBlank { throwable::class.java.name }
        val msg = throwable.message.orEmpty()
        val entry = CrashReportEntry(
            id = "${timestampMs}_${UUID.randomUUID().toString().take(8)}",
            timestamp = timestampMs,
            type = type,
            screenName = screen.ifBlank { "Unknown" },
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            deviceModel = buildDeviceModelString(),
            androidVersion = "${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})",
            exceptionName = excName,
            message = msg,
            plainEnglishSummary = CrashReasonExplainer.explain(excName, msg, stackText),
            fullStackTrace = stackText
        )
        synchronized(writeLock) {
            saveReportToDir(reportsDirectory(context), entry, MAX_REPORTS)
            notifyChanged()
        }
        return entry
    }

    internal fun saveReportToDir(dir: File, entry: CrashReportEntry, maxReports: Int = MAX_REPORTS): File {
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "report_${entry.timestamp}_${entry.id}.json")
        file.writeText(entry.toJson().toString(2))
        trimReportsInDir(dir, maxReports)
        return file
    }

    internal fun loadReportsFromDir(dir: File): List<CrashReportEntry> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .mapNotNull { file ->
                runCatching {
                    CrashReportEntry.fromJson(JSONObject(file.readText()))
                }.getOrNull()
            }
            .sortedByDescending { it.timestamp }
    }

    internal fun trimReportsInDir(dir: File, maxReports: Int = MAX_REPORTS) {
        if (!dir.exists() || maxReports <= 0) return
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedByDescending { file ->
                runCatching { JSONObject(file.readText()).optLong("timestamp", file.lastModified()) }
                    .getOrDefault(file.lastModified())
            }
        if (files.size > maxReports) {
            files.drop(maxReports).forEach { it.delete() }
        }
    }

    internal fun clearReportsInDir(dir: File) {
        if (!dir.exists()) return
        dir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            ?.forEach { it.delete() }
    }

    private fun formatStackTrace(tag: String, throwable: Throwable): String {
        val sw = StringWriter()
        if (tag.isNotBlank()) {
            sw.append("Thread/Tag: ").append(tag).append('\n')
        }
        PrintWriter(sw).use { pw ->
            throwable.printStackTrace(pw)
        }
        return sw.toString()
    }

    private fun buildDeviceModelString(): String {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return when {
            manufacturer.isBlank() && model.isBlank() -> "Android Device"
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model".trim()
        }
    }

    private fun notifyChanged() {
        _reportsVersionFlow.value = _reportsVersionFlow.value + 1
    }
}
