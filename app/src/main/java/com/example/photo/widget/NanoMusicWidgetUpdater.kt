package com.example.photo.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.appwidget.updateAll
import com.example.photo.engine.player.NanoPlaybackStateStore
import com.example.photo.engine.player.NanoWidgetThemeStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Coordinates instant Jetpack Glance widget refreshes whenever playback state, active track,
 * or Light/Dark Nano Pill style changes, and triggers OS home-screen pinning (`requestPinAppWidget`).
 */
object NanoMusicWidgetUpdater {

    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        updateScope.launch {
            runCatching { NanoMusicGlanceWidget().updateAll(appContext) }
        }
    }

    fun hasPinnedWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        val provider = ComponentName(context, NanoMusicWidgetReceiver::class.java)
        return runCatching { manager.getAppWidgetIds(provider).isNotEmpty() }.getOrDefault(false)
    }

    fun isPinSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)
    }

    /**
     * Persists the user-chosen `Light` / `Dark` preview style and asks the system launcher
     * (`AppWidgetManager.requestPinAppWidget`) to pin the `2x1` Nano Music Player pill widget.
     */
    fun pinToHomeScreen(
        context: Context,
        selectedStyle: NanoWidgetThemeStyle
    ): Boolean {
        NanoPlaybackStateStore.setWidgetThemeStyle(context, selectedStyle)
        requestUpdate(context)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false

        val provider = ComponentName(context, NanoMusicWidgetReceiver::class.java)
        val callbackIntent = Intent(context, NanoMusicWidgetReceiver::class.java).apply {
            action = NanoMusicWidgetReceiver.ACTION_WIDGET_PINNED
        }
        val successCallback = android.app.PendingIntent.getBroadcast(
            context,
            4089,
            callbackIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        return runCatching {
            manager.requestPinAppWidget(provider, null, successCallback)
        }.getOrDefault(false)
    }
}
