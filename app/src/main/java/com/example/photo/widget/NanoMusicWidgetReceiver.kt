package com.example.photo.widget

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.example.photo.engine.player.GlimpsePlaybackService

/**
 * AppWidget receiver for [NanoMusicGlanceWidget] handling Glance updates, broadcast media
 * actions, and pin confirmation refreshes on any Android launcher.
 */
class NanoMusicWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = NanoMusicGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE_PLAY -> {
                GlimpsePlaybackService.togglePlayFromWidget(context)
                NanoMusicWidgetUpdater.requestUpdate(context)
            }
            ACTION_PREV -> {
                GlimpsePlaybackService.skipPreviousFromWidget(context)
                NanoMusicWidgetUpdater.requestUpdate(context)
            }
            ACTION_NEXT -> {
                GlimpsePlaybackService.skipNextFromWidget(context)
                NanoMusicWidgetUpdater.requestUpdate(context)
            }
            ACTION_TOGGLE_LIKE -> {
                GlimpsePlaybackService.toggleLikeFromWidget(context)
                NanoMusicWidgetUpdater.requestUpdate(context)
            }
            ACTION_CYCLE_SOURCE -> {
                GlimpsePlaybackService.cycleSourceFromWidget(context)
                NanoMusicWidgetUpdater.requestUpdate(context)
            }
            ACTION_WIDGET_PINNED -> {
                NanoMusicWidgetUpdater.requestUpdate(context)
            }
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_TOGGLE_PLAY = "com.example.photo.action.NANO_WIDGET_TOGGLE_PLAY"
        const val ACTION_PREV = "com.example.photo.action.NANO_WIDGET_PREV"
        const val ACTION_NEXT = "com.example.photo.action.NANO_WIDGET_NEXT"
        const val ACTION_TOGGLE_LIKE = "com.example.photo.action.NANO_WIDGET_TOGGLE_LIKE"
        const val ACTION_CYCLE_SOURCE = "com.example.photo.action.NANO_WIDGET_CYCLE_SOURCE"
        const val ACTION_WIDGET_PINNED = "com.example.photo.action.NANO_WIDGET_PINNED"
    }
}
