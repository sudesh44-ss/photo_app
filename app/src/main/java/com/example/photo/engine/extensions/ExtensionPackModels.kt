package com.example.photo.engine.extensions

import org.json.JSONObject

data class ExtensionManifest(
    val id: String,
    val name: String,
    val version: String,
    val type: String,
    val author: String = "",
    val minGlimpseVersion: Int = 1,
    val requiresInternet: Boolean = false,
    val configFile: String = "config.json"
) {
    companion object {
        fun fromJson(raw: String): ExtensionManifest? = runCatching {
            val obj = JSONObject(raw)
            val id = obj.optString("id").trim()
            val name = obj.optString("name").trim()
            val type = obj.optString("type").trim()
            if (id.isEmpty() || name.isEmpty() || type.isEmpty()) return null
            ExtensionManifest(
                id = id,
                name = name,
                version = obj.optString("version", "1.0.0").trim().ifEmpty { "1.0.0" },
                type = type,
                author = obj.optString("author", "").trim(),
                minGlimpseVersion = obj.optInt("minGlimpseVersion", 1).coerceAtLeast(1),
                requiresInternet = obj.optBoolean("requiresInternet", false),
                configFile = obj.optString("configFile", "config.json").trim().ifEmpty { "config.json" }
            )
        }.getOrNull()
    }

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("version", version)
        put("type", type)
        put("author", author)
        put("minGlimpseVersion", minGlimpseVersion)
        put("requiresInternet", requiresInternet)
        put("configFile", configFile)
    }
}

data class VideoTitleExtensionConfig(
    val provider: String,
    val searchUrl: String,
    val titleJsonPath: String,
    val filenameCleanRegex: String
) {
    companion object {
        fun fromJson(raw: String): VideoTitleExtensionConfig? = runCatching {
            val obj = JSONObject(raw)
            val searchUrl = obj.optString("searchUrl").trim()
            val titleJsonPath = obj.optString("titleJsonPath").trim()
            if (searchUrl.isEmpty() || titleJsonPath.isEmpty()) return null
            VideoTitleExtensionConfig(
                provider = obj.optString("provider", "").trim(),
                searchUrl = searchUrl,
                titleJsonPath = titleJsonPath,
                filenameCleanRegex = obj.optString("filenameCleanRegex", "").trim()
            )
        }.getOrNull()
    }
}

data class InstalledExtensionPack(
    val manifest: ExtensionManifest,
    val isEnabled: Boolean,
    val installDirPath: String,
    val sizeBytes: Long
) {
    val id: String get() = manifest.id
}
