package com.example.photo.engine.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import com.example.photo.R

/**
 * Android Quick Settings Tile launching Zero-Clutter Ghost Clipboard Screenshot mode.
 */
class GhostClipboardCaptureTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "Ghost Clip"
            subtitle = "Copy without saving"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, GhostCaptureActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = android.app.PendingIntent.getActivity(
                this,
                4703,
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/**
 * Minimal ForegroundService (`mediaProjection`) required by Android 14+ before capturing a frame.
 */
class GhostScreenProjectionService : Service() {
    companion object {
        private const val CHANNEL_ID = "glimpse_ghost_capture_channel"
        private const val NOTIF_ID = 4704
        const val EXTRA_HAS_FRESH_CONSENT = "extra_has_fresh_consent"

        @Volatile
        var isForegroundActive: Boolean = false
            internal set
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android 14+/15+ strictly require a fresh MediaProjection consent grant in the same session.
        // Never attempt startForeground(MEDIA_PROJECTION) without an explicit fresh consent token.
        val hasFreshConsent = intent?.getBooleanExtra(EXTRA_HAS_FRESH_CONSENT, false) == true
        if (!hasFreshConsent) {
            android.util.Log.w("GhostProjectionSvc", "Blocked start without fresh MediaProjection consent; stopping self.")
            stopSelf()
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Ghost Clipboard Capture", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Ghost Clipboard Capture")
            .setContentText("Capturing screen directly to clipboard...")
            .setSilent(true)
            .build()
        val started = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(NOTIF_ID, notif)
            }
            true
        } catch (se: SecurityException) {
            android.util.Log.w("GhostProjectionSvc", "SecurityException starting mediaProjection FGS", se)
            false
        } catch (t: Throwable) {
            android.util.Log.w("GhostProjectionSvc", "Failed starting mediaProjection FGS", t)
            false
        }
        if (!started) {
            stopSelf()
        } else {
            isForegroundActive = true
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isForegroundActive = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/**
 * Translucent Ghost Capture Host: acquires 1 MediaProjection frame, copies directly to clipboard
 * WITHOUT writing to MediaStore/Gallery, and displays an optional 1-tap Share / Save-to-Gallery HUD.
 */
class GhostCaptureActivity : ComponentActivity() {

    private var capturedResult by mutableStateOf<GhostClipboardResult?>(null)
    private var previewBitmap by mutableStateOf<Bitmap?>(null)
    private var savedToGallery by mutableStateOf(false)

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            // Android 14+ (API 34+): Start the `mediaProjection` ForegroundService ONLY AFTER
            // the user taps Continue and grants MediaProjection consent.
            val fgIntent = Intent(this, GhostScreenProjectionService::class.java).apply {
                putExtra(GhostScreenProjectionService.EXTRA_HAS_FRESH_CONSENT, true)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(fgIntent)
                } else {
                    startService(fgIntent)
                }
            }.onFailure {
                Toast.makeText(this, "Could not start screen capture service", Toast.LENGTH_SHORT).show()
                finish()
                return@registerForActivityResult
            }
            val resultData = res.data!!
            Handler(Looper.getMainLooper()).postDelayed({
                captureSingleScreenFrame(res.resultCode, resultData)
            }, 300L)
        } else {
            stopService(Intent(this, GhostScreenProjectionService::class.java))
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mpm.createScreenCaptureIntent())

        setContent {
            val res = capturedResult
            val bmp = previewBitmap
            if (res != null && bmp != null) {
                GhostCaptureOverlayHud(
                    bitmap = bmp,
                    savedToGallery = savedToGallery,
                    onShareClick = {
                        startActivity(GhostClipboardCaptureEngine.buildShareIntent(this, res.contentUri))
                    },
                    onSaveToGalleryClick = {
                        if (!savedToGallery) {
                            val savedUri = GhostClipboardCaptureEngine.saveToGalleryNow(this, res.cacheFile)
                            if (savedUri != null) {
                                savedToGallery = true
                                Toast.makeText(this, "Saved to Gallery Screenshots", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this, "Could not save to Gallery", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    override fun onDestroy() {
        stopService(Intent(this, GhostScreenProjectionService::class.java))
        super.onDestroy()
    }

    private fun captureSingleScreenFrame(resultCode: Int, data: Intent) {
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection: MediaProjection = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull()
            ?: run {
                Toast.makeText(this, "Could not acquire screen capture session", Toast.LENGTH_SHORT).show()
                stopService(Intent(this, GhostScreenProjectionService::class.java))
                return finish()
            }

        val mainHandler = Handler(Looper.getMainLooper())
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.coerceAtLeast(360)
        val height = metrics.heightPixels.coerceAtLeast(640)
        val density = metrics.densityDpi

        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        var virtualDisplay: VirtualDisplay? = null
        var cleanedUp = false

        fun cleanup() {
            if (cleanedUp) return
            cleanedUp = true
            runCatching { imageReader.setOnImageAvailableListener(null, null) }
            runCatching { virtualDisplay?.release() }
            virtualDisplay = null
            runCatching { imageReader.close() }
            runCatching { projection.stop() }
            runCatching { stopService(Intent(this, GhostScreenProjectionService::class.java)) }
        }

        // Mandatory on Android 14+ (API 34+) BEFORE calling createVirtualDisplay(...)
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                cleanup()
            }
        }, mainHandler)

        imageReader.setOnImageAvailableListener({ reader ->
            val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val rawBmp = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
                rawBmp.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(rawBmp, 0, 0, width, height)
                rawBmp.recycle()

                val res = GhostClipboardCaptureEngine.copyBitmapToClipboardOnly(this, cropped)
                runOnUiThread {
                    if (res != null) {
                        previewBitmap = cropped
                        capturedResult = res
                        Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    } else {
                        finish()
                    }
                }
            } catch (_: Throwable) {
                runOnUiThread { finish() }
            } finally {
                runCatching { image.close() }
                cleanup()
            }
        }, mainHandler)

        runCatching {
            virtualDisplay = projection.createVirtualDisplay(
                "GlimpseGhostCapture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                mainHandler
            )
        }.onFailure {
            cleanup()
            Toast.makeText(this, "Screen capture failed to start", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}

@Composable
private fun GhostCaptureOverlayHud(
    bitmap: Bitmap,
    savedToGallery: Boolean,
    onShareClick: () -> Unit,
    onSaveToGalleryClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x77000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xEB101218))
                .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPasteGo,
                        contentDescription = null,
                        tint = Color(0xFF4ADE80),
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Copied to Clipboard",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (savedToGallery) "Also saved to Screenshots" else "Zero-clutter mode • Not saved in Gallery",
                            color = Color(0xFFA1A1AA),
                            fontSize = 11.5.sp
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color(0xFFA1A1AA))
                }
            }

            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = "Ghost Screenshot Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onShareClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("1-Tap Share")
                }
                OutlinedButton(
                    onClick = onSaveToGalleryClick,
                    enabled = !savedToGallery,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (savedToGallery) "Saved" else "Save to Gallery", color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}
