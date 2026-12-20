package com.example.photo.engine.cloud

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-wide background pre-warmed repository for Share targets & pre-scaled `ImageBitmap`
 * app icons (`96x96 ARGB_8888` in an `LruCache`), eliminating the 500ms-1.5s `PackageManager`
 * query & AdaptiveIconDrawable decoding lag when opening `GlimpseShareSheet`.
 */
object ShareTargetRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val receiverRegistered = AtomicBoolean(false)
    private val isPrewarming = AtomicBoolean(false)

    private val cachedAppGroups = ConcurrentHashMap<String, List<ShareAppGroup>>()
    private val iconBitmapCache = object : LruCache<ComponentName, ImageBitmap>(128) {}

    fun normalizeMimeBucket(mimeType: String): String = when {
        mimeType.startsWith("image/", ignoreCase = true) -> "image/*"
        mimeType.startsWith("video/", ignoreCase = true) -> "video/*"
        else -> "*/*"
    }

    fun cacheKey(mimeType: String, isMultiple: Boolean): String =
        "${normalizeMimeBucket(mimeType)}_$isMultiple"

    fun prewarmShareTargets(context: Context) {
        val appCtx = context.applicationContext ?: context
        registerPackageChangeReceiverOnce(appCtx)
        if (!isPrewarming.compareAndSet(false, true)) return
        repoScope.launch {
            try {
                val freqStore = ShareFrequencyStore.fromContext(appCtx)
                listOf("image/*" to false, "image/*" to true, "video/*" to false).forEach { (mime, multi) ->
                    val groups = ShareAppDiscovery.queryInstalledShareApps(
                        context = appCtx,
                        mimeType = mime,
                        isMultiple = multi,
                        frequencyStore = freqStore
                    )
                    groups.forEach { g ->
                        val comp = ComponentName(g.packageName, g.primaryTarget.activityName)
                        getOrDecodeIcon(comp, g.primaryIcon, 96)
                    }
                    cachedAppGroups[cacheKey(mime, multi)] = groups
                }
            } finally {
                isPrewarming.set(false)
            }
        }
    }

    fun getCachedRankedTargets(
        context: Context,
        mimeType: String,
        isMultiple: Boolean
    ): List<ShareAppGroup>? {
        val key = cacheKey(mimeType, isMultiple)
        val cached = cachedAppGroups[key]
            ?: cachedAppGroups[cacheKey("*/*", isMultiple)]
            ?: return null
        val freqStore = ShareFrequencyStore.fromContext(context)
        val usageCounts = freqStore.snapshotAll(cached.map { it.packageName })
        return cached
            .map { group -> group.copy(usageCount = usageCounts[group.packageName] ?: group.usageCount) }
            .sortedWith(
                compareByDescending<ShareAppGroup> { it.usageCount }
                    .thenBy { it.appLabel.lowercase() }
            )
    }

    suspend fun getOrQueryShareApps(
        context: Context,
        mimeType: String,
        isMultiple: Boolean
    ): List<ShareAppGroup> {
        val appCtx = context.applicationContext ?: context
        registerPackageChangeReceiverOnce(appCtx)
        getCachedRankedTargets(appCtx, mimeType, isMultiple)?.let { return it }

        val groups = ShareAppDiscovery.queryInstalledShareApps(
            context = appCtx,
            mimeType = mimeType,
            isMultiple = isMultiple
        )
        groups.forEach { g ->
            val comp = ComponentName(g.packageName, g.primaryTarget.activityName)
            getOrDecodeIcon(comp, g.primaryIcon, 96)
        }
        cachedAppGroups[cacheKey(mimeType, isMultiple)] = groups
        return groups
    }

    fun getCachedIcon(packageName: String, activityName: String): ImageBitmap? =
        iconBitmapCache.get(ComponentName(packageName, activityName))

    fun getOrDecodeIcon(
        component: ComponentName,
        drawable: Drawable?,
        sizePx: Int = 96
    ): ImageBitmap? {
        iconBitmapCache.get(component)?.let { return it }
        if (drawable == null) return null
        val decoded = runCatching {
            if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
                val src = drawable.bitmap
                if (src.width <= sizePx * 2 && src.height <= sizePx * 2) {
                    return@runCatching src.asImageBitmap()
                }
            }
            val w = drawable.intrinsicWidth.takeIf { it > 1 }?.coerceAtMost(sizePx) ?: sizePx
            val h = drawable.intrinsicHeight.takeIf { it > 1 }?.coerceAtMost(sizePx) ?: sizePx
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        }.getOrNull() ?: return null
        iconBitmapCache.put(component, decoded)
        return decoded
    }

    fun buildInstantMessagingDirectTargets(rankedApps: List<ShareAppGroup>): List<DirectPersonTarget> {
        if (rankedApps.isEmpty()) return emptyList()
        return rankedApps.filter { app ->
            app.packageName in setOf(
                "com.whatsapp",
                "com.whatsapp.w4b",
                "org.telegram.messenger",
                "com.instagram.android",
                "com.google.android.apps.messaging",
                "com.google.android.gm"
            ) || "quick share" in app.appLabel.lowercase() ||
                "nearby" in app.appLabel.lowercase() ||
                "nexa" in app.appLabel.lowercase()
        }.take(6).map { app ->
            DirectPersonTarget(
                id = "app:${app.packageName}",
                displayName = app.appLabel,
                badgeAppLabel = app.appLabel,
                packageName = app.packageName,
                activityName = app.primaryTarget.activityName,
                appIcon = app.primaryIcon,
                isAiFaceMatch = false
            )
        }
    }

    fun invalidateCache() {
        cachedAppGroups.clear()
        iconBitmapCache.evictAll()
    }

    private fun registerPackageChangeReceiverOnce(appContext: Context) {
        if (!receiverRegistered.compareAndSet(false, true)) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                invalidateCache()
                prewarmShareTargets(appContext)
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(receiver, filter)
            }
        }
    }
}
