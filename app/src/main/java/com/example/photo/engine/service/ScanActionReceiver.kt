package com.example.photo.engine.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * BroadcastReceiver catching user interactions from notification action buttons
 * (Pause, Resume, Cancel) and delegating to the unified ScanCoordinator.
 * Operates reliably even when the UI Activity is not alive or in the background.
 */
class ScanActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_PAUSE = "com.example.photo.action.SCAN_PAUSE"
        const val ACTION_RESUME = "com.example.photo.action.SCAN_RESUME"
        const val ACTION_CANCEL = "com.example.photo.action.SCAN_CANCEL"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val coordinator = ScanCoordinator.getInstance(context)

        when (action) {
            ACTION_PAUSE -> coordinator.pauseScan()
            ACTION_RESUME -> coordinator.resumeScan()
            ACTION_CANCEL -> coordinator.cancelScan()
        }
    }
}
