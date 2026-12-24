package com.example.photo.engine.extensions

import android.content.Context
import android.util.Log
import com.example.photo.data.VideoMediaItem
import com.glimpse.plugin.api.MediaEnrichmentPlugin
import dalvik.system.DexClassLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class EnrichedItemMetadata(
    val displayTitle: String? = null,
    val subtitleLabel: String? = null
)

data class GroupedMediaItem(
    val video: VideoMediaItem,
    val sectionNumber: Int,
    val itemNumber: Int,
    val displayTitle: String
)

/**
 * Generic `DexClassLoader` host for dynamically loaded `.dex` extension packs.
 * - Zero feature-specific URLs, regexes, or parsing logic live in the host app.
 * - Marks every `.dex` file read-only before loading (Android 14+ / API 34+ requirement).
 * - Runs [PluginVerifier.verify] before loading any plugin archive.
 * - Gracefully shuts down and unregisters plugins when disabled or uninstalled.
 */
object DynamicPluginHost {

    private const val TAG = "DynamicPluginHost"
    private const val DEX_FILE_NAME = "classes.dex"
    private const val CACHE_PREFS = "glimpse_plugin_enrichment_cache"

    private val loadedPlugins = ConcurrentHashMap<String, MediaEnrichmentPlugin>()

    private fun cacheKey(pluginId: String, itemKey: String, fileName: String): String =
        "${pluginId}::${itemKey}::${fileName}"

    fun getOrLoadPlugin(context: Context, pack: InstalledExtensionPack): MediaEnrichmentPlugin? {
        if (!pack.isEnabled) {
            unloadPlugin(pack.id)
            return null
        }
        loadedPlugins[pack.id]?.let { return it }

        val entryClass = pack.manifest.entryClass.trim()
        if (entryClass.isEmpty()) {
            Log.w(TAG, "Pack '${pack.id}' declares no entryClass; skipping dynamic load")
            return null
        }

        val packDir = File(pack.installDirPath)
        val dexFile = File(packDir, DEX_FILE_NAME)
        if (!PluginVerifier.verify(dexFile)) {
            Log.w(TAG, "PluginVerifier rejected dex for '${pack.id}'")
            return null
        }

        return synchronized(this) {
            loadedPlugins[pack.id]?.let { return@synchronized it }
            runCatching {
                // Android 14+ (API 34+) throws SecurityException if a dynamically loaded DEX is writable.
                if (dexFile.canWrite() && !dexFile.setReadOnly()) {
                    Log.w(TAG, "Failed to mark ${dexFile.absolutePath} read-only")
                }
                val optDir = File(context.applicationContext.codeCacheDir, "plugin_opt/${pack.id.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
                if (!optDir.exists()) optDir.mkdirs()

                val loader = DexClassLoader(
                    dexFile.absolutePath,
                    optDir.absolutePath,
                    null,
                    DynamicPluginHost::class.java.classLoader
                )
                val clazz = loader.loadClass(entryClass)
                val instance = clazz.getDeclaredConstructor().newInstance()
                val plugin = instance as? MediaEnrichmentPlugin
                    ?: error("Entry class '$entryClass' does not implement MediaEnrichmentPlugin")
                plugin.initialize(packDir)
                loadedPlugins[pack.id] = plugin
                Log.d(TAG, "Loaded dynamic plugin '${plugin.id}' v${plugin.version} (${plugin.capability})")
                plugin
            }.onFailure { err ->
                Log.e(TAG, "Failed to load dynamic plugin '${pack.id}'", err)
            }.getOrNull()
        }
    }

    fun unloadPlugin(pluginId: String) {
        val removed = loadedPlugins.remove(pluginId) ?: return
        runCatching { removed.shutdown() }
        Log.d(TAG, "Unloaded dynamic plugin '$pluginId'")
    }

    fun syncWithInstalledPacks(context: Context, packs: List<InstalledExtensionPack>) {
        val enabledIds = packs.filter { it.isEnabled }.map { it.id }.toSet()
        loadedPlugins.keys.toList().forEach { id ->
            if (id !in enabledIds) {
                unloadPlugin(id)
            }
        }
    }

    suspend fun enrichItem(
        context: Context,
        itemKey: String,
        fileName: String,
        filePath: String = "",
        folderName: String = ""
    ): EnrichedItemMetadata? = withContext(Dispatchers.IO) {
        val packManager = ExtensionPackManager.getInstance(context)
        val activePack = packManager.getActiveVideoTitlePack() ?: return@withContext null
        val prefs = context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        val titleKey = cacheKey(activePack.id, itemKey, fileName)
        val subtitleKey = "$titleKey::sub"

        val cachedTitle = prefs.getString(titleKey, null)?.takeIf { it.isNotBlank() }
        val cachedSub = prefs.getString(subtitleKey, null)?.takeIf { it.isNotBlank() }
        if (cachedTitle != null || cachedSub != null) {
            return@withContext EnrichedItemMetadata(displayTitle = cachedTitle, subtitleLabel = cachedSub)
        }

        val plugin = getOrLoadPlugin(context, activePack) ?: return@withContext null
        val raw = runCatching {
            plugin.enrichItem(itemKey, fileName, filePath, folderName)
        }.onFailure { err ->
            Log.e(TAG, "enrichItem failed for plugin '${activePack.id}'", err)
        }.getOrNull() ?: return@withContext null

        val displayTitle = raw["displayTitle"]?.trim()?.takeIf { it.isNotEmpty() }
        val subtitleLabel = raw["subtitleLabel"]?.trim()?.takeIf { it.isNotEmpty() }
        if (displayTitle == null && subtitleLabel == null) return@withContext null

        prefs.edit().apply {
            if (displayTitle != null) putString(titleKey, displayTitle)
            if (subtitleLabel != null) putString(subtitleKey, subtitleLabel)
        }.apply()

        EnrichedItemMetadata(displayTitle = displayTitle, subtitleLabel = subtitleLabel)
    }

    fun groupItems(
        context: Context,
        currentVideo: VideoMediaItem,
        allVideos: List<VideoMediaItem>
    ): Map<Int, List<GroupedMediaItem>> {
        val packManager = ExtensionPackManager.getInstance(context)
        val activePack = packManager.getActiveVideoEpisodesPack() ?: return emptyMap()
        val plugin = getOrLoadPlugin(context, activePack) ?: return emptyMap()

        val byId = allVideos.associateBy { it.uri.toString() }
        val currentMap = mapOf(
            "id" to currentVideo.uri.toString(),
            "fileName" to currentVideo.filename,
            "filePath" to currentVideo.filePath,
            "folderName" to currentVideo.bucketName.orEmpty()
        )
        val candidateMaps = allVideos.map { video ->
            mapOf(
                "id" to video.uri.toString(),
                "fileName" to video.filename,
                "filePath" to video.filePath,
                "folderName" to video.bucketName.orEmpty()
            )
        }

        val rawGroups = runCatching {
            plugin.groupItems(currentMap, candidateMaps)
        }.onFailure { err ->
            Log.e(TAG, "groupItems failed for plugin '${activePack.id}'", err)
        }.getOrNull() ?: return emptyMap()

        val result = linkedMapOf<Int, List<GroupedMediaItem>>()
        for ((sectionNum, entries) in rawGroups) {
            val mapped = entries.mapNotNull { entry ->
                val id = entry["id"] ?: return@mapNotNull null
                val video = byId[id] ?: return@mapNotNull null
                val sec = entry["sectionIndex"]?.toIntOrNull() ?: sectionNum
                val idx = entry["itemIndex"]?.toIntOrNull() ?: 1
                val title = entry["displayTitle"]?.takeIf { it.isNotBlank() } ?: video.filename
                GroupedMediaItem(
                    video = video,
                    sectionNumber = sec,
                    itemNumber = idx,
                    displayTitle = title
                )
            }
            if (mapped.isNotEmpty()) {
                result[sectionNum] = mapped
            }
        }
        return result
    }

    fun resolvePrevNext(
        groups: Map<Int, List<GroupedMediaItem>>,
        currentUriString: String
    ): Pair<GroupedMediaItem?, GroupedMediaItem?> {
        val flat = groups.values.flatten()
        val idx = flat.indexOfFirst { it.video.uri.toString() == currentUriString }
        if (idx < 0) return null to null
        return flat.getOrNull(idx - 1) to flat.getOrNull(idx + 1)
    }

    fun clearCacheForExtension(context: Context, extensionId: String) {
        val prefs = context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        val prefix = "${extensionId}::"
        val editor = prefs.edit()
        var removed = false
        prefs.all.keys.forEach { key ->
            if (key.startsWith(prefix)) {
                editor.remove(key)
                removed = true
            }
        }
        if (removed) editor.apply()
    }
}
