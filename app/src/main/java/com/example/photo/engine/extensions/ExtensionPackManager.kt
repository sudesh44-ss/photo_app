package com.example.photo.engine.extensions

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.photo.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Manages imported `.videoexclusive` and `.imgexclusive` extension packs stored under
 * `context.filesDir/extensions/<id>/` with persistent enable/disable state.
 */
class ExtensionPackManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _packs = MutableStateFlow<List<InstalledExtensionPack>>(emptyList())
    val packs: StateFlow<List<InstalledExtensionPack>> = _packs.asStateFlow()

    init {
        refresh()
    }

    fun rootExtensionsDir(): File = File(appContext.filesDir, "extensions").apply {
        if (!exists()) mkdirs()
    }

    private fun safeFolderName(id: String): String =
        id.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    fun getPackDir(id: String): File = File(rootExtensionsDir(), safeFolderName(id))

    fun getInstalledExtensions(): List<InstalledExtensionPack> = _packs.value

    fun getActiveVideoTitlePack(): InstalledExtensionPack? =
        _packs.value.firstOrNull {
            it.isEnabled && it.manifest.type.equals(TYPE_VIDEO_TITLE, ignoreCase = true)
        }

    fun getActiveVideoEpisodesPack(): InstalledExtensionPack? =
        _packs.value.firstOrNull {
            it.isEnabled && it.manifest.type.equals(TYPE_VIDEO_EPISODES, ignoreCase = true)
        }

    fun refresh() {
        val loaded = loadPersistedPacks()
            .filter { File(it.installDirPath).exists() }
            .map { it.copy(sizeBytes = computeDirBytes(File(it.installDirPath))) }
        _packs.value = loaded
    }

    fun importExtensionFromAsset(assetPath: String): Result<InstalledExtensionPack> = runCatching {
        val stream = appContext.assets.open(assetPath)
        importFromInputStream(stream).getOrThrow()
    }

    fun importExtension(uri: Uri): Result<InstalledExtensionPack> = runCatching {
        val displayName = resolveDisplayName(uri).orEmpty()
        val lowerName = displayName.lowercase(Locale.US)
        if (lowerName.isNotEmpty() &&
            !lowerName.endsWith(".videoexclusive") &&
            !lowerName.endsWith(".imgexclusive") &&
            !lowerName.endsWith(".zip")
        ) {
            error("Unsupported file. Please select a .videoexclusive or .imgexclusive pack.")
        }

        val inputStream = appContext.contentResolver.openInputStream(uri)
            ?: error("Could not open selected extension file.")
        importFromInputStream(inputStream).getOrThrow()
    }

    private fun importFromInputStream(inputStream: java.io.InputStream): Result<InstalledExtensionPack> = runCatching {
        val tempDir = File(appContext.cacheDir, "ext_import_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        try {
            val canonicalTemp = tempDir.canonicalPath + File.separator

            inputStream.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val rawName = entry.name
                        val outFile = File(tempDir, rawName)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalTemp)) {
                            error("Invalid archive path entry: $rawName")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val manifestFile = File(tempDir, "manifest.json")
            if (!manifestFile.exists() || !manifestFile.isFile) {
                error("Missing manifest.json at the root of the extension archive.")
            }

            val manifest = ExtensionManifest.fromJson(manifestFile.readText(Charsets.UTF_8))
                ?: error("Invalid manifest.json format.")

            val normalizedType = manifest.type.uppercase(Locale.US)
            if (normalizedType !in SUPPORTED_TYPES) {
                error("Unsupported extension type '${manifest.type}'. Supported: ${SUPPORTED_TYPES.joinToString(", ")}.")
            }

            if (manifest.minGlimpseVersion > BuildConfig.VERSION_CODE) {
                error("Requires Glimpse build ${manifest.minGlimpseVersion}+ (current: ${BuildConfig.VERSION_CODE}).")
            }

            val targetDir = getPackDir(manifest.id)
            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            targetDir.mkdirs()

            tempDir.copyRecursively(targetDir, overwrite = true)

            val installed = InstalledExtensionPack(
                manifest = manifest,
                isEnabled = true,
                installDirPath = targetDir.absolutePath,
                sizeBytes = computeDirBytes(targetDir)
            )
            val current = loadPersistedPacks().filterNot { it.id == manifest.id }.toMutableList()
            current.add(installed)
            savePersistedPacks(current)
            refresh()
            installed
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
    }

    fun setExtensionEnabled(id: String, enabled: Boolean) {
        val current = loadPersistedPacks().map { pack ->
            if (pack.id == id) pack.copy(isEnabled = enabled) else pack
        }
        savePersistedPacks(current)
        refresh()
    }

    fun uninstallExtension(id: String) {
        val dir = getPackDir(id)
        runCatching {
            if (dir.exists()) dir.deleteRecursively()
        }
        val remaining = loadPersistedPacks().filterNot { it.id == id }
        savePersistedPacks(remaining)
        VideoTitleExtensionService.clearCacheForExtension(appContext, id)
        refresh()
    }

    fun readVideoTitleConfig(pack: InstalledExtensionPack): VideoTitleExtensionConfig? {
        val safeConfigName = File(pack.manifest.configFile).name
        val configFile = File(pack.installDirPath, safeConfigName)
        if (!configFile.exists() || !configFile.isFile) return null
        return runCatching {
            VideoTitleExtensionConfig.fromJson(configFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun readVideoEpisodesConfig(pack: InstalledExtensionPack): VideoEpisodesExtensionConfig? {
        val safeConfigName = File(pack.manifest.configFile).name
        val configFile = File(pack.installDirPath, safeConfigName)
        if (!configFile.exists() || !configFile.isFile) return null
        return runCatching {
            VideoEpisodesExtensionConfig.fromJson(configFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun totalStorageBytes(): Long = computeDirBytes(rootExtensionsDir())

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun computeDirBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf(::computeDirBytes) ?: 0L
    }

    private fun loadPersistedPacks(): List<InstalledExtensionPack> {
        val raw = prefs.getString(KEY_PACKS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val manifestObj = obj.optJSONObject("manifest") ?: continue
                    val manifest = ExtensionManifest.fromJson(manifestObj.toString()) ?: continue
                    val installDir = obj.optString("installDirPath").trim()
                        .ifEmpty { getPackDir(manifest.id).absolutePath }
                    add(
                        InstalledExtensionPack(
                            manifest = manifest,
                            isEnabled = obj.optBoolean("isEnabled", true),
                            installDirPath = installDir,
                            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun savePersistedPacks(list: List<InstalledExtensionPack>) {
        val arr = JSONArray()
        list.forEach { pack ->
            arr.put(
                JSONObject().apply {
                    put("manifest", pack.manifest.toJsonObject())
                    put("isEnabled", pack.isEnabled)
                    put("installDirPath", pack.installDirPath)
                    put("sizeBytes", pack.sizeBytes)
                }
            )
        }
        prefs.edit().putString(KEY_PACKS_JSON, arr.toString()).apply()
    }

    companion object {
        const val TYPE_VIDEO_TITLE = "VIDEO_TITLE"
        const val TYPE_VIDEO_EPISODES = "VIDEO_EPISODES"
        const val TYPE_IMAGE_FILTER = "IMAGE_FILTER"
        const val TYPE_IMAGE_RULES = "IMAGE_RULES"
        const val TYPE_IMAGE_PLUGIN = "IMAGE_PLUGIN"
        val SUPPORTED_TYPES = setOf(
            TYPE_VIDEO_TITLE,
            TYPE_VIDEO_EPISODES,
            TYPE_IMAGE_FILTER,
            TYPE_IMAGE_RULES,
            TYPE_IMAGE_PLUGIN
        )
        private const val PREFS_NAME = "glimpse_extension_packs_prefs"
        private const val KEY_PACKS_JSON = "installed_packs_json"

        @Volatile
        private var instance: ExtensionPackManager? = null

        fun getInstance(context: Context): ExtensionPackManager {
            return instance ?: synchronized(this) {
                instance ?: ExtensionPackManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
