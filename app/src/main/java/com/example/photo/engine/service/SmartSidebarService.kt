package com.example.photo.engine.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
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
import coil.request.ImageRequest
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.data.MediaRepository
import com.example.photo.data.SidebarEdgeSide
import com.example.photo.data.SmartSidebarConfig
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.PastelPeriwinkle
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val SidebarAccentGreen = Color(0xFF34D399)
private val SidebarAccentAmber = Color(0xFFFBBF24)

/**
 * System-wide floating Smart Sidebar Overlay Service (`SYSTEM_ALERT_WINDOW`).
 *
 * Layer 1: Compact vertical edge handle (`6.dp x 96.dp` capsule) docked to the right or left edge
 * with live idle opacity, vertical drag repositioning, and inward swipe expansion.
 * Layer 2: Floating AMOLED Liquid Glass dock panel supporting Quick Search, Recent Screenshots
 * preview (1-tap view/copy/share), and quick navigation shortcuts over any app.
 */
class SmartSidebarService : Service() {

    companion object {
        const val ACTION_START = "com.example.photo.action.SIDEBAR_START"
        const val ACTION_STOP = "com.example.photo.action.SIDEBAR_STOP"
        const val ACTION_EXPAND = "com.example.photo.action.SIDEBAR_EXPAND"

        const val EXTRA_SIDEBAR_DESTINATION = "SIDEBAR_DESTINATION"
        const val EXTRA_SIDEBAR_SCREENSHOT_ID = "SIDEBAR_SCREENSHOT_ID"

        const val DEST_HOME = "home"
        const val DEST_LIBRARY = "library"
        const val DEST_CATEGORIES = "categories"
        const val DEST_VAULT = "hidden_vault"
        const val DEST_SCAN = "scan_organize"
        const val DEST_VIEWER = "viewer"
        const val DEST_SIDEBAR_SETTINGS = "sidebar_settings"

        private const val CHANNEL_ID = "smart_sidebar_service"
        private const val NOTIFICATION_ID = 3501

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, SmartSidebarService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                try {
                    context.startService(intent)
                } catch (_: Exception) {}
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, SmartSidebarService::class.java))
            } catch (_: Exception) {}
        }
    }

    private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val store = ViewModelStore()
        private val savedStateController = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

        fun start() {
            savedStateController.performAttach()
            savedStateController.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun destroy() {
            if (registry.currentState != Lifecycle.State.DESTROYED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
            store.clear()
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var userPreferences: UserPreferencesRepository
    private lateinit var repository: MediaRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val configState = MutableStateFlow(SmartSidebarConfig())
    private val isHandleTouched = MutableStateFlow(false)
    private val isPanelExpanded = MutableStateFlow(false)

    private var edgeHandleContainer: FrameLayout? = null
    private var edgeHandleParams: WindowManager.LayoutParams? = null
    private var edgeLifecycleOwner: OverlayLifecycleOwner? = null

    private var panelContainer: FrameLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelLifecycleOwner: OverlayLifecycleOwner? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        userPreferences = UserPreferencesRepository.getInstance(applicationContext)
        repository = MediaRepository.getInstance(applicationContext)
        AppImageLoader.get(applicationContext)

        startAsForegroundService()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        serviceScope.launch {
            val initialConfig = withContext(Dispatchers.IO) { userPreferences.getSmartSidebarConfig() }
            configState.value = initialConfig
            if (!initialConfig.isEnabled || !Settings.canDrawOverlays(this@SmartSidebarService)) {
                stopSelf()
                return@launch
            }
            attachEdgeHandle()
        }

        serviceScope.launch {
            userPreferences.smartSidebarConfigFlow.collectLatest { updated ->
                configState.value = updated
                if (!updated.isEnabled || !Settings.canDrawOverlays(this@SmartSidebarService)) {
                    stopSelf()
                } else {
                    updateEdgeHandleLayout(updated)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EXPAND -> {
                if (Settings.canDrawOverlays(this)) {
                    expandSidebarPanel()
                }
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateEdgeHandleVisibility(configState.value, newConfig)
    }

    override fun onDestroy() {
        isRunning = false
        removePanelOverlay()
        removeEdgeHandleOverlay()
        serviceScope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startAsForegroundService() {
        createNotificationChannel()
        val notification = buildServiceNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Smart Sidebar",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps the floating Smart Sidebar edge handle active"
            setShowBadge(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildServiceNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SIDEBAR_DESTINATION, DEST_SIDEBAR_SETTINGS)
        }
        val pi = PendingIntent.getActivity(
            this,
            3502,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle("Smart Sidebar Active")
            .setContentText("Swipe inward from screen edge to open Glimpse")
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun screenHeightPx(): Int = resources.displayMetrics.heightPixels.coerceAtLeast(800)

    private fun dpToPx(dp: Float): Float = dp * resources.displayMetrics.density

    private fun attachEdgeHandle() {
        if (edgeHandleContainer != null || !Settings.canDrawOverlays(this)) return

        val config = configState.value
        val lifecycleOwner = OverlayLifecycleOwner().apply { start() }
        edgeLifecycleOwner = lifecycleOwner

        val hitWidthPx = dpToPx(22f).roundToInt()
        val hitHeightPx = dpToPx(112f).roundToInt()
        val screenH = screenHeightPx()
        val maxY = (screenH - hitHeightPx - dpToPx(32f)).roundToInt().coerceAtLeast(0)
        val initialY = (screenH * config.verticalPositionFraction).roundToInt().coerceIn(0, maxY)

        val params = WindowManager.LayoutParams(
            hitWidthPx,
            hitHeightPx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or if (config.edgeSide == SidebarEdgeSide.LEFT) Gravity.START else Gravity.END
            x = 0
            y = initialY
        }
        edgeHandleParams = params

        val container = FrameLayout(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        }

        val composeView = ComposeView(this).apply {
            setContent {
                val cfg by configState.collectAsState()
                val touched by isHandleTouched.collectAsState()
                EdgeIndicatorPill(
                    config = cfg,
                    isTouched = touched
                )
            }
        }
        container.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        val swipeThresholdPx = dpToPx(24f)
        var downRawX = 0f
        var downRawY = 0f
        var startParamsY = 0
        var draggingVertical = false
        var expandedDuringGesture = false

        container.setOnTouchListener { _, event ->
            val currentCfg = configState.value
            val currentParams = edgeHandleParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isHandleTouched.value = true
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startParamsY = currentParams.y
                    draggingVertical = false
                    expandedDuringGesture = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (expandedDuringGesture) return@setOnTouchListener true
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    val inwardDx = if (currentCfg.edgeSide == SidebarEdgeSide.RIGHT) -dx else dx

                    if (!draggingVertical && inwardDx >= swipeThresholdPx) {
                        expandedDuringGesture = true
                        isHandleTouched.value = false
                        expandSidebarPanel()
                        return@setOnTouchListener true
                    }

                    if (!draggingVertical && abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.25f) {
                        draggingVertical = true
                    }

                    if (draggingVertical) {
                        val sh = screenHeightPx()
                        val minY = dpToPx(48f).roundToInt()
                        val maxBoundY = (sh - hitHeightPx - dpToPx(48f)).roundToInt().coerceAtLeast(minY)
                        currentParams.y = (startParamsY + dy).roundToInt().coerceIn(minY, maxBoundY)
                        try {
                            windowManager.updateViewLayout(container, currentParams)
                        } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isHandleTouched.value = false
                    if (draggingVertical) {
                        val fraction = (currentParams.y.toFloat() / screenHeightPx().toFloat())
                            .coerceIn(SmartSidebarConfig.MIN_VERTICAL_FRACTION, SmartSidebarConfig.MAX_VERTICAL_FRACTION)
                        serviceScope.launch(Dispatchers.IO) {
                            userPreferences.setSmartSidebarVerticalPosition(fraction)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        edgeHandleContainer = container
        try {
            windowManager.addView(container, params)
            updateEdgeHandleVisibility(config, resources.configuration)
        } catch (e: Exception) {
            android.util.Log.e("SmartSidebarService", "Failed to add edge handle", e)
            removeEdgeHandleOverlay()
        }
    }

    private fun updateEdgeHandleLayout(config: SmartSidebarConfig) {
        val container = edgeHandleContainer
        val params = edgeHandleParams
        if (container == null || params == null) {
            if (config.isEnabled && Settings.canDrawOverlays(this)) {
                attachEdgeHandle()
            }
            return
        }

        val targetGravity = Gravity.TOP or if (config.edgeSide == SidebarEdgeSide.LEFT) Gravity.START else Gravity.END
        if (params.gravity != targetGravity) {
            params.gravity = targetGravity
            try {
                windowManager.updateViewLayout(container, params)
            } catch (_: Exception) {}
        }
        updateEdgeHandleVisibility(config, resources.configuration)
    }

    private fun updateEdgeHandleVisibility(config: SmartSidebarConfig, configuration: Configuration) {
        val container = edgeHandleContainer ?: return
        val hideFullscreen = config.autoHideInFullscreen &&
            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        container.visibility = if (isPanelExpanded.value || hideFullscreen) View.GONE else View.VISIBLE
    }

    private fun expandSidebarPanel() {
        if (isPanelExpanded.value || panelContainer != null || !Settings.canDrawOverlays(this)) return
        isPanelExpanded.value = true
        edgeHandleContainer?.visibility = View.GONE

        val lifecycleOwner = OverlayLifecycleOwner().apply { start() }
        panelLifecycleOwner = lifecycleOwner

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        panelParams = params

        val container = FrameLayout(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    collapseSidebarPanel()
                    true
                } else {
                    false
                }
            }
        }

        val composeView = ComposeView(this).apply {
            setContent {
                val cfg by configState.collectAsState()
                val allItems by repository.items.collectAsState()
                val recentItems = remember(allItems, cfg.showRecentScreenshots) {
                    if (cfg.showRecentScreenshots) {
                        allItems.filterNot { it.isRecycled || it.isHidden }.take(4)
                    } else {
                        emptyList()
                    }
                }
                SidebarExpandedDockOverlay(
                    config = cfg,
                    recentItems = recentItems,
                    onSearchActiveChange = { isSearchFocused ->
                        setPanelFocusable(isSearchFocused)
                    },
                    onPerformSearch = { query ->
                        repository.searchImageMatches(
                            query = query,
                            ocrEnabled = true,
                            topicEnabled = true
                        ).take(6).map { it.image }
                    },
                    onOpenDestination = { dest, screenshotId ->
                        collapseSidebarPanel()
                        launchAppDestination(dest, screenshotId)
                    },
                    onShareItem = { item ->
                        collapseSidebarPanel()
                        shareScreenshotFromOverlay(item)
                    },
                    onCopyOcr = { item ->
                        copyOcrToClipboard(item)
                    },
                    onDismiss = {
                        collapseSidebarPanel()
                    }
                )
            }
        }

        container.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        panelContainer = container
        try {
            windowManager.addView(container, params)
        } catch (e: Exception) {
            android.util.Log.e("SmartSidebarService", "Failed to add expanded panel", e)
            collapseSidebarPanel()
        }
    }

    private fun setPanelFocusable(focusable: Boolean) {
        val container = panelContainer ?: return
        val params = panelParams ?: return
        val newFlags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        if (params.flags != newFlags) {
            params.flags = newFlags
            try {
                windowManager.updateViewLayout(container, params)
                if (focusable) {
                    container.requestFocus()
                }
            } catch (_: Exception) {}
        }
    }

    private fun collapseSidebarPanel() {
        isPanelExpanded.value = false
        removePanelOverlay()
        updateEdgeHandleVisibility(configState.value, resources.configuration)
    }

    private fun removeEdgeHandleOverlay() {
        edgeHandleContainer?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {}
        }
        edgeHandleContainer = null
        edgeHandleParams = null
        edgeLifecycleOwner?.destroy()
        edgeLifecycleOwner = null
    }

    private fun removePanelOverlay() {
        panelContainer?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {}
        }
        panelContainer = null
        panelParams = null
        panelLifecycleOwner?.destroy()
        panelLifecycleOwner = null
    }

    private fun launchAppDestination(destination: String, screenshotId: Long? = null) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_SIDEBAR_DESTINATION, destination)
            if (screenshotId != null) {
                putExtra(EXTRA_SIDEBAR_SCREENSHOT_ID, screenshotId)
            }
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("SmartSidebarService", "Failed to open Intelligence destination", e)
        }
    }

    private fun shareScreenshotFromOverlay(item: ScreenshotItem) {
        try {
            val chooser = ShareHelper.createSingleImageShareIntent(applicationContext, item).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(chooser)
        } catch (e: Exception) {
            android.util.Log.e("SmartSidebarService", "Share failed from overlay", e)
        }
    }

    private fun copyOcrToClipboard(item: ScreenshotItem) {
        val text = item.ocrText?.trim().orEmpty()
        if (text.isBlank()) {
            Toast.makeText(applicationContext, "No extracted text on this screenshot", Toast.LENGTH_SHORT).show()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Screenshot OCR", text))
        Toast.makeText(applicationContext, "Copied OCR text to clipboard", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun EdgeIndicatorPill(
    config: SmartSidebarConfig,
    isTouched: Boolean
) {
    val effectiveAlpha = if (isTouched) 0.96f else config.clampedIdleOpacity
    val align = if (config.edgeSide == SidebarEdgeSide.LEFT) {
        Alignment.CenterStart
    } else {
        Alignment.CenterEnd
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = align
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .width(6.dp)
                .height(96.dp)
                .clip(CircleShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = (effectiveAlpha + 0.12f).coerceAtMost(1f)),
                            Color.White.copy(alpha = effectiveAlpha),
                            Color.White.copy(alpha = (effectiveAlpha * 0.85f).coerceAtLeast(0.15f))
                        )
                    )
                )
                .border(
                    width = 0.75.dp,
                    color = Color.White.copy(alpha = (effectiveAlpha + 0.25f).coerceAtMost(1f)),
                    shape = CircleShape
                )
        )
    }
}

@Composable
private fun SidebarExpandedDockOverlay(
    config: SmartSidebarConfig,
    recentItems: List<ScreenshotItem>,
    onSearchActiveChange: (Boolean) -> Unit,
    onPerformSearch: suspend (String) -> List<ScreenshotItem>,
    onOpenDestination: (String, Long?) -> Unit,
    onShareItem: (ScreenshotItem) -> Unit,
    onCopyOcr: (ScreenshotItem) -> Unit,
    onDismiss: () -> Unit
) {
    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ScreenshotItem>>(emptyList()) }
    var selectedItem by remember { mutableStateOf<ScreenshotItem?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        onSearchActiveChange(isSearchExpanded)
        if (isSearchExpanded) {
            delay(80L)
            try {
                searchFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(searchQuery, isSearchExpanded) {
        if (!isSearchExpanded || searchQuery.isBlank()) {
            searchResults = emptyList()
            return@LaunchedEffect
        }
        delay(220L)
        searchResults = withContext(Dispatchers.IO) {
            onPerformSearch(searchQuery.trim())
        }
    }

    val panelAlign = if (config.edgeSide == SidebarEdgeSide.LEFT) {
        Alignment.CenterStart
    } else {
        Alignment.CenterEnd
    }

    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 12.dp, vertical = 48.dp)
    ) {
        val dockShape = RoundedCornerShape(26.dp)
        Column(
            modifier = Modifier
                .align(panelAlign)
                .width(if (isSearchExpanded) 288.dp else 248.dp)
                .clip(dockShape)
                .background(Color(0xF0050507))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = dockShape
                )
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Glimpse",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Smart Sidebar",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.sp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close Sidebar",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Quick Search Trigger / Active Mini Search Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .clickable { isSearchExpanded = !isSearchExpanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Search,
                        contentDescription = null,
                        tint = PastelSkyCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    if (!isSearchExpanded) {
                        Text(
                            text = "Quick Search (OCR, UPI...)",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Type UPI, notes, OCR...",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 13.sp
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 13.sp
                                ),
                                cursorBrush = SolidColor(PastelSkyCyan),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isSearchExpanded && searchResults.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        searchResults.take(4).forEach { match ->
                            SidebarSearchResultRow(
                                item = match,
                                onView = {
                                    onOpenDestination(SmartSidebarService.DEST_VIEWER, match.id)
                                },
                                onCopy = { onCopyOcr(match) },
                                onShare = { onShareItem(match) }
                            )
                        }
                    }
                }
            }

            // Recent Screenshots Strip
            if (recentItems.isNotEmpty()) {
                Text(
                    text = "Recent Screenshots",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(recentItems, key = { it.id }) { item ->
                        SidebarRecentThumbnail(
                            item = item,
                            isSelected = selectedItem?.id == item.id,
                            onClick = {
                                selectedItem = if (selectedItem?.id == item.id) null else item
                            }
                        )
                    }
                }

                selectedItem?.let { current ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SidebarMiniChip(
                            label = "View",
                            tint = Color.White,
                            onClick = { onOpenDestination(SmartSidebarService.DEST_VIEWER, current.id) }
                        )
                        SidebarMiniChip(
                            label = "Copy OCR",
                            tint = PastelSkyCyan,
                            onClick = { onCopyOcr(current) }
                        )
                        SidebarMiniChip(
                            label = "Share",
                            tint = SidebarAccentGreen,
                            onClick = { onShareItem(current) }
                        )
                    }
                }
            }

            // Quick Actions
            Text(
                text = "Quick Actions",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            SidebarActionTile(
                icon = AppIcons.ScanningLibrary,
                label = "Scan & Organize",
                accent = SidebarAccentGreen,
                onClick = { onOpenDestination(SmartSidebarService.DEST_SCAN, null) }
            )
            SidebarActionTile(
                icon = AppIcons.Gallery,
                label = "Open Library",
                accent = PastelSkyCyan,
                onClick = { onOpenDestination(SmartSidebarService.DEST_LIBRARY, null) }
            )
            SidebarActionTile(
                icon = AppIcons.Categories,
                label = "Categories",
                accent = PastelPeriwinkle,
                onClick = { onOpenDestination(SmartSidebarService.DEST_CATEGORIES, null) }
            )
            SidebarActionTile(
                icon = AppIcons.FolderLock,
                label = "Hidden Vault",
                accent = SidebarAccentAmber,
                onClick = { onOpenDestination(SmartSidebarService.DEST_VAULT, null) }
            )
            SidebarActionTile(
                icon = AppIcons.Home,
                label = "Open Glimpse",
                accent = Color.White,
                onClick = { onOpenDestination(SmartSidebarService.DEST_HOME, null) }
            )
        }
    }
}

@Composable
private fun SidebarRecentThumbnail(
    item: ScreenshotItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val model = remember(item.id, item.thumbnailPath, item.isHidden) {
        PersistentThumbModel(
            id = item.id,
            uri = item.uri,
            filePath = item.filePath,
            isHidden = item.isHidden,
            vaultFilePath = item.vaultFilePath,
            thumbnailPath = item.thumbnailPath
        )
    }
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) PastelSkyCyan else Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(model)
                .size(200)
                .crossfade(false)
                .build(),
            imageLoader = AppImageLoader.get(context),
            contentDescription = item.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun SidebarSearchResultRow(
    item: ScreenshotItem,
    onView: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val model = remember(item.id, item.thumbnailPath) {
        PersistentThumbModel(
            id = item.id,
            uri = item.uri,
            filePath = item.filePath,
            isHidden = item.isHidden,
            vaultFilePath = item.vaultFilePath,
            thumbnailPath = item.thumbnailPath
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onView)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(model).size(128).build(),
            imageLoader = AppImageLoader.get(context),
            contentDescription = item.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.aiTitle?.takeIf { it.isNotBlank() } ?: item.filename,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val snippet = item.ocrText?.replace("\n", " ")?.trim()
            if (!snippet.isNullOrBlank()) {
                Text(
                    text = snippet,
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onCopy, modifier = Modifier.size(26.dp)) {
            Icon(
                imageVector = AppIcons.Copy,
                contentDescription = "Copy OCR",
                tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(14.dp)
            )
        }
        IconButton(onClick = onShare, modifier = Modifier.size(26.dp)) {
            Icon(
                imageVector = AppIcons.Share,
                contentDescription = "Share",
                tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun SidebarMiniChip(
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = tint,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun SidebarActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
