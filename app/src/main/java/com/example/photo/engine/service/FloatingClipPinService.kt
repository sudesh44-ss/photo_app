package com.example.photo.engine.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import coil.compose.AsyncImage
import com.example.photo.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Smart "Clip-Pin" Floating Reference Bubble Service (`TYPE_APPLICATION_OVERLAY`).
 * Pins any reference screenshot or document over other apps in a draggable, resizable,
 * zoomable Frosted Liquid Glass floating card until dismissed.
 */
class FloatingClipPinService : Service(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    companion object {
        private const val CHANNEL_ID = "glimpse_clip_pin_channel"
        private const val NOTIFICATION_ID = 4702
        const val ACTION_PIN_IMAGE = "com.example.photo.action.CLIP_PIN_IMAGE"
        const val ACTION_UNPIN = "com.example.photo.action.CLIP_UNPIN"
        const val EXTRA_IMAGE_URI = "extra_clip_pin_uri"
        const val EXTRA_TITLE = "extra_clip_pin_title"

        fun canDrawOverlay(context: Context): Boolean =
            Settings.canDrawOverlays(context)

        fun createOverlayPermissionIntent(context: Context): Intent =
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun pinImage(context: Context, imageUri: Uri, title: String) {
            val intent = Intent(context, FloatingClipPinService::class.java).apply {
                action = ACTION_PIN_IMAGE
                putExtra(EXTRA_IMAGE_URI, imageUri.toString())
                putExtra(EXTRA_TITLE, title)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun unpin(context: Context) {
            context.startService(
                Intent(context, FloatingClipPinService::class.java).apply { action = ACTION_UNPIN }
            )
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val serviceViewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = serviceViewModelStore

    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var activeUriString by mutableStateOf<String?>(null)
    private var activeTitle by mutableStateOf("Pinned Reference")
    private var sizeTier by mutableIntStateOf(1) // 0=Compact(168dp), 1=Medium(232dp), 2=Large(300dp)
    private var bubbleAlpha by mutableFloatStateOf(0.96f)

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        ensureNotificationChannel()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_UNPIN) {
            stopSelf()
            return START_NOT_STICKY
        }

        startPinForegroundNotification()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        val uriStr = intent?.getStringExtra(EXTRA_IMAGE_URI)
        if (!uriStr.isNullOrBlank()) {
            activeUriString = uriStr
            activeTitle = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Pinned Reference"
        }

        if (canDrawOverlay(this)) {
            attachOrUpdateOverlayWindow()
        } else {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        rootContainer?.let { container ->
            runCatching { windowManager?.removeViewImmediate(container) }
        }
        rootContainer = null
        serviceViewModelStore.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startPinForegroundNotification() {
        val unpinPending = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingClipPinService::class.java).apply { action = ACTION_UNPIN },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Clip-Pin Floating Bubble Active")
            .setContentText(activeTitle)
            .setOngoing(true)
            .addAction(0, "Unpin", unpinPending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Clip-Pin Floating Reference",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
    }

    private fun attachOrUpdateOverlayWindow() {
        val wm = windowManager ?: return
        if (rootContainer != null) return

        val density = resources.displayMetrics.density
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).roundToInt()
            y = (140 * density).roundToInt()
        }
        layoutParams = params

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val screenHeightPx = resources.displayMetrics.heightPixels

        val container = object : FrameLayout(this) {
            private var startX = 0
            private var startY = 0
            private var startRawX = 0f
            private var startRawY = 0f
            private var dragging = false

            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                // Drag cleanly only when touching header strip (`y < 42dp`)
                val headerLimitPx = 42f * density
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (ev.y <= headerLimitPx) {
                            startX = params.x
                            startY = params.y
                            startRawX = ev.rawX
                            startRawY = ev.rawY
                            dragging = false
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (ev.y <= headerLimitPx * 1.5f) {
                            val dx = ev.rawX - startRawX
                            val dy = ev.rawY - startRawY
                            if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                                dragging = true
                                return true
                            }
                        }
                    }
                }
                return super.onInterceptTouchEvent(ev)
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (!dragging) return super.onTouchEvent(event)
                when (event.actionMasked) {
                    MotionEvent.ACTION_MOVE -> {
                        params.x = (startX + (event.rawX - startRawX)).roundToInt()
                        params.y = (startY + (event.rawY - startRawY)).roundToInt()
                        runCatching { wm.updateViewLayout(this, params) }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        dragging = false
                        // Swipe down to bottom 14% dismiss zone -> unpin cleanly
                        if (event.rawY >= screenHeightPx * 0.86f) {
                            stopSelf()
                        }
                        return true
                    }
                }
                return super.onTouchEvent(event)
            }
        }

        container.setViewTreeLifecycleOwner(this)
        container.setViewTreeSavedStateRegistryOwner(this)
        container.setViewTreeViewModelStoreOwner(this)

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                FloatingClipPinCard(
                    uriString = activeUriString,
                    title = activeTitle,
                    sizeTier = sizeTier,
                    alphaFraction = bubbleAlpha,
                    onCycleSize = { sizeTier = (sizeTier + 1) % 3 },
                    onToggleOpacity = { bubbleAlpha = if (bubbleAlpha > 0.8f) 0.58f else 0.96f },
                    onClose = { stopSelf() }
                )
            }
        }
        container.addView(composeView)
        runCatching {
            wm.addView(container, params)
            rootContainer = container
        }.onFailure {
            stopSelf()
        }
    }
}

@Composable
private fun FloatingClipPinCard(
    uriString: String?,
    title: String,
    sizeTier: Int,
    alphaFraction: Float,
    onCycleSize: () -> Unit,
    onToggleOpacity: () -> Unit,
    onClose: () -> Unit
) {
    val widthDp = when (sizeTier) {
        0 -> 172.dp
        1 -> 236.dp
        else -> 308.dp
    }
    val heightDp = when (sizeTier) {
        0 -> 212.dp
        1 -> 290.dp
        else -> 378.dp
    }

    var scale by androidx.compose.runtime.remember(uriString) { mutableFloatStateOf(1f) }
    var pan by androidx.compose.runtime.remember(uriString) { mutableStateOf(Offset.Zero) }

    Column(
        modifier = Modifier
            .width(widthDp)
            .alpha(alphaFraction)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xEB0E1016))
            .border(1.dp, Color(0x47FFFFFF), RoundedCornerShape(20.dp))
    ) {
        // Draggable Top Handle + Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(Color(0xFF171923))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = "Drag bubble",
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0x22FFFFFF))
                        .clickable {
                            if (scale > 1.2f) {
                                scale = 1f
                                pan = Offset.Zero
                            } else {
                                scale = 2.0f
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Toggle Zoom", tint = Color(0xFF7DD3FC), modifier = Modifier.size(14.dp))
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0x22FFFFFF))
                        .clickable(onClick = onCycleSize),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AspectRatio, contentDescription = "Resize", tint = Color.White, modifier = Modifier.size(14.dp))
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0x33EF4444))
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Clip-Pin", tint = Color(0xFFFCA5A5), modifier = Modifier.size(14.dp))
                }
            }
        }

        // Interactive Zoomable Reference Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp)
                .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                .pointerInput(uriString) {
                    detectTransformGestures { _, panDelta, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        pan = if (nextScale <= 1.02f) {
                            Offset.Zero
                        } else {
                            Offset(pan.x + panDelta.x, pan.y + panDelta.y)
                        }
                    }
                }
        ) {
            if (!uriString.isNullOrBlank()) {
                AsyncImage(
                    model = Uri.parse(uriString),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = pan.x
                            translationY = pan.y
                        }
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .clickable(onClick = onToggleOpacity)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (alphaFraction > 0.8f) "96%" else "58%",
                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontSize = 9.5.sp)
                )
            }
        }
    }
}
