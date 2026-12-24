package com.example.photo.engine.extensions

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Pure generic model representing an optional Glimpse extension / plugin.
 * Contains zero hardcoded AI or runtime model dependencies.
 */
data class ExtensionItem(
    val id: String,
    val name: String,
    val description: String,
    val version: String,
    val category: String,
    val sizeBytes: Long = 0L,
    val isInstalled: Boolean = false,
    val isEnabled: Boolean = false,
    val downloadUrl: String? = null,
    val localPath: String? = null
)

/**
 * Clean, extensible registry for discovering available extensions locally or from a remote JSON manifest.
 */
object ExtensionRegistry {
    private val _registered = mutableListOf<ExtensionItem>()

    fun availableExtensions(): List<ExtensionItem> = _registered.toList()

    fun register(item: ExtensionItem) {
        _registered.removeAll { it.id == item.id }
        _registered.add(item)
    }

    fun registerFromManifestJson(json: String): List<ExtensionItem> {
        val parsed = runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    add(
                        ExtensionItem(
                            id = id,
                            name = name,
                            description = obj.optString("description").trim(),
                            version = obj.optString("version", "1.0.0").trim(),
                            category = obj.optString("category", "Tools").trim(),
                            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                            downloadUrl = obj.optString("downloadUrl").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        parsed.forEach(::register)
        return parsed
    }
}

/**
 * Persistent state & storage manager for optional Glimpse extensions stored under `filesDir/extensions/{id}`.
 */
class ExtensionManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _extensions = MutableStateFlow<List<ExtensionItem>>(emptyList())
    val extensions: StateFlow<List<ExtensionItem>> = _extensions.asStateFlow()

    private val _activeCount = MutableStateFlow(0)
    val activeCount: StateFlow<Int> = _activeCount.asStateFlow()

    private val packManager by lazy { ExtensionPackManager.getInstance(appContext) }

    init {
        packManager.setOnPacksChangedListener { packs ->
            updateActiveCount(_extensions.value, packs)
        }
        refresh()
    }

    fun rootExtensionsDir(): File = File(appContext.filesDir, "extensions").apply {
        if (!exists()) mkdirs()
    }

    fun getExtensionDir(extensionId: String): File {
        val safeId = extensionId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(rootExtensionsDir(), safeId)
    }

    fun isEnabled(extensionId: String): Flow<Boolean> =
        extensions.map { list -> list.firstOrNull { it.id == extensionId }?.let { it.isInstalled && it.isEnabled } == true }

    fun refresh() {
        val savedStates = loadPersistedStates()
        val merged = ExtensionRegistry.availableExtensions().map { base ->
            val saved = savedStates[base.id]
            val dir = getExtensionDir(base.id)
            if (saved != null) {
                base.copy(
                    isInstalled = saved.isInstalled,
                    isEnabled = saved.isInstalled && saved.isEnabled,
                    version = saved.version.ifBlank { base.version },
                    localPath = if (saved.isInstalled) dir.absolutePath else null
                )
            } else {
                base
            }
        }
        val knownIds = merged.map { it.id }.toSet()
        val locals = savedStates.values
            .filter { it.id !in knownIds && it.isInstalled }
            .map { saved ->
                ExtensionItem(
                    id = saved.id,
                    name = saved.name.ifBlank { saved.id },
                    description = saved.description,
                    version = saved.version.ifBlank { "1.0.0" },
                    category = saved.category.ifBlank { "Tools" },
                    sizeBytes = computeDirBytes(getExtensionDir(saved.id)),
                    isInstalled = true,
                    isEnabled = saved.isEnabled,
                    localPath = getExtensionDir(saved.id).absolutePath
                )
            }
        val finalList = merged + locals
        _extensions.value = finalList
        updateActiveCount(finalList, packManager.getInstalledExtensions())
    }

    private fun updateActiveCount(
        items: List<ExtensionItem>,
        packs: List<InstalledExtensionPack>
    ) {
        val activeIds = buildSet {
            items.forEach { if (it.isInstalled && it.isEnabled) add(it.id) }
            packs.forEach { if (it.isEnabled) add(it.id) }
        }
        _activeCount.value = activeIds.size
    }

    fun install(id: String) {
        val item = _extensions.value.firstOrNull { it.id == id }
            ?: ExtensionRegistry.availableExtensions().firstOrNull { it.id == id }
            ?: return
        val dir = getExtensionDir(id).apply { if (!exists()) mkdirs() }
        persistExtensionState(
            item.copy(
                isInstalled = true,
                isEnabled = true,
                localPath = dir.absolutePath
            )
        )
        refresh()
    }

    fun uninstall(id: String) {
        runCatching {
            val dir = getExtensionDir(id)
            if (dir.exists()) dir.deleteRecursively()
        }
        removePersistedState(id)
        refresh()
    }

    fun toggleEnabled(id: String, enabled: Boolean) {
        val item = _extensions.value.firstOrNull { it.id == id && it.isInstalled } ?: return
        persistExtensionState(item.copy(isEnabled = enabled))
        refresh()
    }

    fun update(id: String) {
        val item = _extensions.value.firstOrNull { it.id == id && it.isInstalled } ?: return
        val registryVersion = ExtensionRegistry.availableExtensions().firstOrNull { it.id == id }?.version ?: item.version
        persistExtensionState(item.copy(version = registryVersion))
        refresh()
    }

    fun totalStorageBytes(): Long = computeDirBytes(rootExtensionsDir())

    fun clearUnusedStorage(): Long {
        val installedIds = _extensions.value
            .filter { it.isInstalled }
            .map { getExtensionDir(it.id).name }
            .toMutableSet()
        ExtensionPackManager.getInstance(appContext).getInstalledExtensions().forEach { pack ->
            installedIds.add(java.io.File(pack.installDirPath).name)
        }
        var freed = 0L
        rootExtensionsDir().listFiles()?.forEach { child ->
            if (child.name !in installedIds) {
                freed += computeDirBytes(child)
                runCatching { child.deleteRecursively() }
            }
        }
        return freed
    }

    private fun computeDirBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf(::computeDirBytes) ?: 0L
    }

    private data class PersistedExtension(
        val id: String,
        val name: String,
        val description: String,
        val version: String,
        val category: String,
        val isInstalled: Boolean,
        val isEnabled: Boolean
    )

    private fun loadPersistedStates(): Map<String, PersistedExtension> {
        val raw = prefs.getString(KEY_STATES_JSON, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    put(
                        id,
                        PersistedExtension(
                            id = id,
                            name = obj.optString("name"),
                            description = obj.optString("description"),
                            version = obj.optString("version"),
                            category = obj.optString("category"),
                            isInstalled = obj.optBoolean("isInstalled", false),
                            isEnabled = obj.optBoolean("isEnabled", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun persistExtensionState(item: ExtensionItem) {
        val current = loadPersistedStates().toMutableMap()
        current[item.id] = PersistedExtension(
            id = item.id,
            name = item.name,
            description = item.description,
            version = item.version,
            category = item.category,
            isInstalled = item.isInstalled,
            isEnabled = item.isEnabled
        )
        savePersistedStates(current)
    }

    private fun removePersistedState(id: String) {
        val current = loadPersistedStates().toMutableMap()
        current.remove(id)
        savePersistedStates(current)
    }

    private fun savePersistedStates(map: Map<String, PersistedExtension>) {
        val arr = JSONArray()
        map.values.forEach { state ->
            arr.put(
                JSONObject().apply {
                    put("id", state.id)
                    put("name", state.name)
                    put("description", state.description)
                    put("version", state.version)
                    put("category", state.category)
                    put("isInstalled", state.isInstalled)
                    put("isEnabled", state.isEnabled)
                }
            )
        }
        prefs.edit().putString(KEY_STATES_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "glimpse_extensions_prefs"
        private const val KEY_STATES_JSON = "extensions_state_json"

        @Volatile
        private var instance: ExtensionManager? = null

        fun getInstance(context: Context): ExtensionManager {
            return instance ?: synchronized(this) {
                instance ?: ExtensionManager(context.applicationContext).also { instance = it }
            }
        }

        fun formatBytes(bytes: Long): String = when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024f)} KB"
            else -> "${"%.1f".format(bytes / (1024f * 1024f))} MB"
        }
    }
}
