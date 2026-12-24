package com.example.photo.engine.extensions

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class RemoteExtensionItem(
    val id: String,
    val packageId: String,
    val title: String,
    val version: String,
    val sizeLabel: String,
    val type: String,
    val requiresInternet: Boolean,
    val badgeLabel: String,
    val description: String,
    val previewImageUrl: String,
    val downloadUrl: String,
    val pageUrl: String
)

sealed class RemoteCatalogResult {
    data class Success(
        val items: List<RemoteExtensionItem>,
        val fromCache: Boolean
    ) : RemoteCatalogResult()

    data class Error(val message: String) : RemoteCatalogResult()
}

/**
 * Live remote extension catalog backed by `https://glimpse.sudeshcreation.shop/extensions/catalog.json`
 * with local JSON cache fallback (`context.filesDir/extensions_catalog_cache.json`) for offline use.
 */
object RemoteExtensionCatalogRepository {

    const val CATALOG_URL = "https://glimpse.sudeshcreation.shop/extensions/catalog.json"
    private const val CACHE_FILENAME = "extensions_catalog_cache.json"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchCatalog(context: Context): RemoteCatalogResult = withContext(Dispatchers.IO) {
        val cacheFile = File(context.applicationContext.filesDir, CACHE_FILENAME)
        val networkJson = runCatching {
            val request = Request.Builder()
                .url(CATALOG_URL)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}")
                }
                response.body?.string()?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()

        if (networkJson != null) {
            val parsed = parseCatalog(networkJson)
            if (parsed.isNotEmpty()) {
                runCatching { cacheFile.writeText(networkJson, Charsets.UTF_8) }
                return@withContext RemoteCatalogResult.Success(items = parsed, fromCache = false)
            }
        }

        if (cacheFile.exists()) {
            val cachedItems = runCatching {
                parseCatalog(cacheFile.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
            if (cachedItems.isNotEmpty()) {
                return@withContext RemoteCatalogResult.Success(items = cachedItems, fromCache = true)
            }
        }

        RemoteCatalogResult.Error("Couldn't load catalog — check connection or browse online")
    }

    internal fun parseCatalog(json: String): List<RemoteExtensionItem> {
        return runCatching {
            val root = JSONObject(json)
            val arr = root.optJSONArray("extensions") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = obj.optString("title").trim()
                    if (id.isEmpty() || title.isEmpty()) continue
                    val packageId = obj.optString("packageId").trim().ifEmpty { id }
                    val version = obj.optString("version", "1.0.0").trim().ifEmpty { "1.0.0" }
                    val type = obj.optString("type", "VIDEO_TITLE").trim()
                    val requiresInternet = obj.optBoolean("requiresInternet", false)
                    val sizeLabel = obj.optString("sizeLabel").trim()
                        .ifEmpty { if (requiresInternet) "Online" else "100% Offline" }
                    val badgeLabel = obj.optString("badgeLabel").trim()
                        .ifEmpty { if (requiresInternet) "Uses Internet when enabled" else "100% Offline" }
                    val pageUrl = obj.optString("pageUrl").trim()
                        .ifEmpty { "https://glimpse.sudeshcreation.shop/extensions/#$id" }
                    add(
                        RemoteExtensionItem(
                            id = id,
                            packageId = packageId,
                            title = title,
                            version = version,
                            sizeLabel = sizeLabel,
                            type = type,
                            requiresInternet = requiresInternet,
                            badgeLabel = badgeLabel,
                            description = obj.optString("description").trim(),
                            previewImageUrl = obj.optString("previewImageUrl").trim(),
                            downloadUrl = obj.optString("downloadUrl").trim(),
                            pageUrl = pageUrl
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isRemoteNewer(remoteVersion: String, installedVersion: String): Boolean {
        val rParts = remoteVersion.split('.').map { it.toIntOrNull() ?: 0 }
        val iParts = installedVersion.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, iParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val inst = iParts.getOrElse(i) { 0 }
            if (r != inst) return r > inst
        }
        return false
    }
}
