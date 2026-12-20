package com.example.photo.ui.screens.creative

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.engine.ai.AiStudioKeyStore
import com.example.photo.engine.ai.GeminiPromptExtractorService
import com.example.photo.engine.ai.PromptExtractionResult
import com.example.photo.engine.db.dao.PromptHistoryDao
import com.example.photo.engine.db.dao.PromptHistoryEntry
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PendingPrivacyAction {
    ENTER_SCREEN,
    PICK_PHOTO,
    EXTRACT_PROMPT
}

/**
 * **Prompt Studio (`Image-to-Prompt` Extractor)**:
 * Local-only Google AI Studio BYOK Vault (`AndroidKeyStore` AES-GCM) + Privacy Notice Disclosure
 * (`DataStore` persistent "Don't Show Again") + Gemini 2.5 Flash Vision identity-locked style-transfer
 * prompt generator across AMOLED `#000000` Dark Mode and Light Mode Frosted Liquid Glass styling.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PromptStudioScreen(
    promptHistoryDao: PromptHistoryDao,
    userPrefs: UserPreferencesRepository? = null,
    initialItem: ScreenshotItem? = null,
    autoStartExtraction: Boolean = false,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    val screenBg = if (!isDark) Color(0xFFF6F8FB) else if (colors.isAmoled) Color(0xFF000000) else colors.background
    val cardBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF111216)
    val cardBorder = if (!isDark) Color(0x1A000000) else Color(0x28FFFFFF)
    val accentCyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val emeraldGreen = Color(0xFF22C55E)

    val keyStore = remember(context) { AiStudioKeyStore(context) }
    val resolvedPrefs = remember(context, userPrefs) { userPrefs ?: UserPreferencesRepository.getInstance(context) }
    val hasSeenIntroPref by resolvedPrefs.hasSeenPromptStudioIntroFlow.collectAsState(initial = null)
    val showPrivacyNoticePref by resolvedPrefs.showPromptStudioPrivacyNoticeFlow.collectAsState(initial = null)
    var sessionPrivacyDismissed by remember { mutableStateOf(false) }
    val hasStoredKeyFlow by keyStore.hasConfiguredKey.collectAsState()
    var hasKey by remember { mutableStateOf(keyStore.hasApiKey()) }
    LaunchedEffect(hasStoredKeyFlow) {
        hasKey = hasStoredKeyFlow || keyStore.hasApiKey()
    }
    var showApiKeySheet by remember { mutableStateOf(false) }
    var pendingPrivacyAction by remember { mutableStateOf<PendingPrivacyAction?>(null) }
    var pendingExtractionAfterKey by remember { mutableStateOf(false) }

    var selectedUri by remember(initialItem?.id) {
        mutableStateOf<Uri?>(initialItem?.uri)
    }
    var selectedMediaId by remember(initialItem?.id) {
        mutableStateOf(initialItem?.id ?: 0L)
    }
    var selectedDisplayName by remember(initialItem?.id) {
        mutableStateOf(initialItem?.filename ?: "")
    }

    var isExtracting by remember { mutableStateOf(false) }
    var extractError by remember { mutableStateOf<String?>(null) }
    var activePrompt by remember { mutableStateOf<PromptHistoryEntry?>(null) }
    var loadedFromCache by remember { mutableStateOf(false) }
    var transferOutfit by remember { mutableStateOf(true) }
    var transferBackground by remember { mutableStateOf(true) }
    var recentHistory by remember { mutableStateOf<List<PromptHistoryEntry>>(emptyList()) }
    var isSecondaryExpanded by remember { mutableStateOf(true) }
    var copiedTag by remember { mutableStateOf<String?>(null) }

    val effectiveApplyPrompt = remember(activePrompt, transferOutfit, transferBackground) {
        activePrompt?.let {
            GeminiPromptExtractorService.composeIdentityLockedPrompt(
                entry = it,
                transferOutfit = transferOutfit,
                transferBackground = transferBackground
            )
        }.orEmpty()
    }
    val effectiveNegativePrompt = remember(activePrompt) {
        activePrompt?.let {
            GeminiPromptExtractorService.enforceMandatoryNegatives(it.negativePrompt)
        }.orEmpty()
    }

    suspend fun refreshHistory() {
        recentHistory = withContext(Dispatchers.IO) {
            promptHistoryDao.getRecentHistory(20)
        }
    }

    fun runExtraction(forceRefresh: Boolean = false) {
        val uri = selectedUri ?: return
        if (isExtracting) return
        scope.launch {
            isExtracting = true
            extractError = null
            when (
                val res = GeminiPromptExtractorService.extractOrLoadCachedPrompt(
                    context = context,
                    keyStore = keyStore,
                    promptDao = promptHistoryDao,
                    imageUri = uri,
                    mediaStoreId = selectedMediaId,
                    displayName = selectedDisplayName.ifBlank { "Reference Image" },
                    transferOutfit = transferOutfit,
                    transferBackground = transferBackground,
                    forceRefresh = forceRefresh
                )
            ) {
                is PromptExtractionResult.Success -> {
                    activePrompt = res.entry
                    loadedFromCache = res.fromCache
                    refreshHistory()
                }
                is PromptExtractionResult.Error -> {
                    extractError = res.message
                    if (res.needsApiKey) {
                        pendingExtractionAfterKey = true
                        showApiKeySheet = true
                    }
                }
            }
            isExtracting = false
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedMediaId = 0L
            selectedDisplayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected Reference"
            activePrompt = null
            extractError = null
            loadedFromCache = false
        }
    }

    fun requestPickPhoto() {
        val shouldShowNotice = showPrivacyNoticePref == true && !sessionPrivacyDismissed
        if (shouldShowNotice) {
            pendingPrivacyAction = PendingPrivacyAction.PICK_PHOTO
        } else {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    fun requestExtractPrompt(forceRefresh: Boolean = activePrompt != null) {
        val shouldShowNotice = showPrivacyNoticePref == true && !sessionPrivacyDismissed
        if (shouldShowNotice) {
            pendingPrivacyAction = PendingPrivacyAction.EXTRACT_PROMPT
        } else if (!hasKey) {
            pendingExtractionAfterKey = true
            showApiKeySheet = true
        } else {
            runExtraction(forceRefresh = forceRefresh)
        }
    }

    LaunchedEffect(Unit) {
        refreshHistory()
    }

    // When opened from PhotoViewerScreen (`Extract AI Prompt` / Triple-Tap) or switching images,
    // restore cache first or gate behind privacy disclosure & API key before auto-extracting.
    LaunchedEffect(initialItem?.id, autoStartExtraction, hasSeenIntroPref, showPrivacyNoticePref) {
        val item = initialItem ?: return@LaunchedEffect
        val seenIntro = hasSeenIntroPref ?: return@LaunchedEffect
        val privacyFlag = showPrivacyNoticePref ?: return@LaunchedEffect
        if (!seenIntro) return@LaunchedEffect
        val cached = withContext(Dispatchers.IO) {
            promptHistoryDao.getCachedPrompt(mediaStoreId = item.id)
        }
        if (cached != null) {
            activePrompt = cached
            loadedFromCache = true
        } else if (autoStartExtraction) {
            if (privacyFlag) {
                pendingPrivacyAction = PendingPrivacyAction.EXTRACT_PROMPT
            } else if (keyStore.hasApiKey()) {
                runExtraction(forceRefresh = false)
            } else {
                pendingExtractionAfterKey = true
                showApiKeySheet = true
            }
        }
    }

    LaunchedEffect(copiedTag) {
        if (copiedTag != null) {
            delay(1800L)
            copiedTag = null
        }
    }

    fun copyToClipboard(label: String, text: String, tag: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        copiedTag = tag
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun sharePromptText(text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share AI Prompt"))
    }

    val shimmerTransition = rememberInfiniteTransition(label = "promptShimmer")
    val shimmerOffset by shimmerTransition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerX"
    )

    Crossfade(
        targetState = hasSeenIntroPref,
        animationSpec = tween(260),
        label = "promptStudioOnboarding"
    ) { seenIntro ->
        when (seenIntro) {
            null -> {
                Box(modifier = Modifier.fillMaxSize().background(screenBg))
            }
            false -> {
                PromptStudioOnboardingScreen(
                    onBackClick = onBackClick,
                    onContinueClick = {
                        scope.launch {
                            resolvedPrefs.markPromptStudioIntroSeen()
                        }
                    }
                )
            }
            true -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(screenBg)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Header: Back + Prompt Studio + Top-Right Status Pill (`● AI Studio Ready` / `+ Add API Key`)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Surface(
                            onClick = onBackClick,
                            shape = CircleShape,
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Prompt Studio",
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Identity-Safe Style Extractor",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val statusTint = if (hasKey) emeraldGreen else accentCyan
                        Surface(
                            onClick = {
                                pendingExtractionAfterKey = false
                                showApiKeySheet = true
                            },
                            shape = CircleShape,
                            color = statusTint.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, statusTint.copy(alpha = 0.42f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                if (hasKey) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(emeraldGreen)
                                    )
                                    Text(
                                        text = "AI Studio Ready",
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        tint = accentCyan,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Add API Key",
                                        color = accentCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        // Reference Image Picker (`24.dp` card + floating `Change` pill) & Scope Controls
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (isDark) Color(0xFF07080B) else Color(0xFFEFF3F8))
                                        .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                                        .clickable(enabled = !isExtracting) { requestPickPhoto() }
                                ) {
                        val uri = selectedUri
                        if (uri == null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(accentCyan.copy(alpha = 0.14f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = "Pick reference photo",
                                        tint = accentCyan,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    text = "Pick Reference Image",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Portrait, outfit, lighting, or cinematic aesthetic frame",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        } else {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(uri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Selected reference image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            Surface(
                                shape = CircleShape,
                                color = Color(0xB30B0D12),
                                border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = "Change",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }

                            if (loadedFromCache && activePrompt != null && !isExtracting) {
                                Surface(
                                    onClick = { runExtraction(forceRefresh = true) },
                                    shape = CircleShape,
                                    color = emeraldGreen.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                        Text(
                                            text = "Cached Offline • Regenerate",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (isExtracting) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color(0x88000000),
                                                accentCyan.copy(alpha = 0.25f),
                                                Color(0x88000000)
                                            ),
                                            start = Offset(shimmerOffset, 0f),
                                            end = Offset(shimmerOffset + 320f, 320f)
                                        )
                                    )
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xCC0D1017),
                                    border = BorderStroke(1.dp, Color(0x36FFFFFF))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp,
                                            color = accentCyan
                                        )
                                        Text(
                                            text = "Dissecting lighting, pose & outfit...",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Identity & Scope Control Pills (`🔒 Face & Hair Locked`, `Outfit`, `Background`)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = emeraldGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, emeraldGreen.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = emeraldGreen,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Face & Hair Locked",
                                    color = emeraldGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        TransferScopeChip(
                            label = "Outfit",
                            checked = transferOutfit,
                            icon = Icons.Outlined.Checkroom,
                            accentColor = accentCyan,
                            isDark = isDark,
                            cardBorder = cardBorder,
                            textPrimary = colors.textPrimary,
                            textSecondary = colors.textSecondary,
                            onToggle = { transferOutfit = !transferOutfit }
                        )
                        TransferScopeChip(
                            label = "Background",
                            checked = transferBackground,
                            icon = Icons.Outlined.Landscape,
                            accentColor = accentCyan,
                            isDark = isDark,
                            cardBorder = cardBorder,
                            textPrimary = colors.textPrimary,
                            textSecondary = colors.textSecondary,
                            onToggle = { transferBackground = !transferBackground }
                        )
                    }

                    Button(
                        enabled = selectedUri != null && !isExtracting,
                        onClick = { requestExtractPrompt(forceRefresh = activePrompt != null) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        ),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isExtracting) "Extracting Prompt..." else "Extract Exact Style Prompt",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!extractError.isNullOrBlank()) {
                        Text(
                            text = extractError!!,
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // 3. Extracted Prompt Output Cards
            AnimatedVisibility(visible = activePrompt != null) {
                val prompt = activePrompt ?: return@AnimatedVisibility
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Primary Card — Apply Style to My Photo (Highlighted)
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardBg,
                        border = BorderStroke(
                            1.5.dp,
                            Brush.linearGradient(listOf(accentCyan, Color(0xFF818CF8)))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Apply Style to My Photo",
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Paste with your selfie in Gemini, ChatGPT, Midjourney or Flux",
                                        color = accentCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isDark) Color(0xFF07080B) else Color(0xFFF3F6FA),
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = effectiveApplyPrompt,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 18.sp,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val isPrimaryCopied = copiedTag == "apply"
                                Button(
                                    onClick = { copyToClipboard("Style-Transfer Prompt", effectiveApplyPrompt, "apply") },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isPrimaryCopied) emeraldGreen else accentCyan,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isPrimaryCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isPrimaryCopied) "Copied!" else "Copy Prompt",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                OutlinedButton(
                                    onClick = { sharePromptText(effectiveApplyPrompt) },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, cardBorder)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Share Prompt", color = colors.textPrimary, fontSize = 12.sp)
                                }
                            }

                            if (effectiveNegativePrompt.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Negative / Avoid: $effectiveNegativePrompt",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Text(
                                        text = if (copiedTag == "neg") "Copied" else "Copy",
                                        color = accentCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                copyToClipboard("Negative Prompt", effectiveNegativePrompt, "neg")
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Secondary Card — Full Recreation Prompt + Style Breakdown Chips
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { isSecondaryExpanded = !isSecondaryExpanded }
                            ) {
                                Text(
                                    text = "Full Recreation Prompt & Style Breakdown",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (isSecondaryExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = "Toggle breakdown",
                                    tint = colors.textSecondary
                                )
                            }

                            if (prompt.styleTags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (tag in prompt.styleTags) {
                                        Surface(
                                            shape = CircleShape,
                                            color = accentCyan.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, accentCyan.copy(alpha = 0.30f))
                                        ) {
                                            Text(
                                                text = tag,
                                                color = accentCyan,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = isSecondaryExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isDark) Color(0xFF07080B) else Color(0xFFF3F6FA),
                                        border = BorderStroke(1.dp, cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                text = prompt.fullScenePrompt,
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontFamily = FontFamily.Monospace,
                                                lineHeight = 18.sp,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Exclude: ${prompt.negativePrompt}",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        TextButton(
                                            onClick = { copyToClipboard("Scene Prompt", prompt.fullScenePrompt, "scene") }
                                        ) {
                                            Icon(
                                                imageVector = if (copiedTag == "scene") Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                                contentDescription = null,
                                                tint = accentCyan,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (copiedTag == "scene") "Copied" else "Copy",
                                                color = accentCyan,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Recent Extractions Strip (Instant Offline Recall)
            if (recentHistory.isNotEmpty()) {
                var showMenuForKey by remember { mutableStateOf<String?>(null) }
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Recent Extractions (${recentHistory.size})",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(recentHistory, key = { it.cacheKey }) { entry ->
                            val isSelected = activePrompt?.cacheKey == entry.cacheKey
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = cardBg,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) accentCyan else cardBorder
                                    ),
                                    modifier = Modifier
                                        .width(116.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .combinedClickable(
                                            onClick = {
                                                selectedUri = runCatching { Uri.parse(entry.imageUri) }.getOrNull()
                                                selectedMediaId = entry.mediaStoreId
                                                selectedDisplayName = entry.displayName
                                                activePrompt = entry
                                                loadedFromCache = true
                                                extractError = null
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(
                                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                                                )
                                                showMenuForKey = entry.cacheKey
                                            }
                                        )
                                ) {
                                    Column {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(runCatching { Uri.parse(entry.imageUri) }.getOrNull())
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = entry.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(78.dp)
                                                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                        )
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = entry.displayName,
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = entry.styleTags.firstOrNull() ?: "Cached Prompt",
                                                color = colors.textSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                androidx.compose.material3.DropdownMenu(
                                    expanded = showMenuForKey == entry.cacheKey,
                                    onDismissRequest = { showMenuForKey = null },
                                    containerColor = if (colors.isDark) Color(0xFF1A1A1E) else Color.White
                                ) {
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = {
                                            Text("Copy Prompt", color = colors.textPrimary, fontSize = 13.sp)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = null,
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenuForKey = null
                                            val textToCopy = entry.applyToMyPhotoPrompt.ifBlank { entry.fullScenePrompt }
                                            if (textToCopy.isNotBlank()) {
                                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Prompt", textToCopy))
                                                Toast.makeText(context, "Prompt copied", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = {
                                            Text("Remove from Recent", color = Color(0xFFF87171), fontSize = 13.sp)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = null,
                                                tint = Color(0xFFF87171),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenuForKey = null
                                            val removedKey = entry.cacheKey
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    promptHistoryDao.deletePrompt(removedKey)
                                                }
                                                recentHistory = recentHistory.filterNot { it.cacheKey == removedKey }
                                                if (activePrompt?.cacheKey == removedKey) {
                                                    activePrompt = null
                                                }
                                                Toast.makeText(context, "Removed from Recent", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    // Mutually exclusive modal dialogs after full-screen onboarding (`Privacy Notice` -> `AI Studio Key Sheet`)
    val activePrivacyAction = pendingPrivacyAction
    if (hasSeenIntroPref == true && activePrivacyAction != null) {
        PromptStudioPrivacyDialog(
            onCancelGoBack = {
                pendingPrivacyAction = null
                if (activePrivacyAction == PendingPrivacyAction.ENTER_SCREEN) {
                    onBackClick()
                }
            },
            onContinue = { dontShowAgain ->
                if (dontShowAgain) {
                    sessionPrivacyDismissed = true
                    scope.launch {
                        withContext(kotlinx.coroutines.NonCancellable) {
                            resolvedPrefs.setShowPromptStudioPrivacyNotice(false)
                        }
                    }
                }
                pendingPrivacyAction = null
                when (activePrivacyAction) {
                    PendingPrivacyAction.ENTER_SCREEN -> {
                        if (initialItem != null && activePrompt == null) {
                            if (hasKey) {
                                runExtraction(forceRefresh = false)
                            } else {
                                pendingExtractionAfterKey = true
                                showApiKeySheet = true
                            }
                        }
                    }
                    PendingPrivacyAction.PICK_PHOTO -> {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    PendingPrivacyAction.EXTRACT_PROMPT -> {
                        if (!hasKey) {
                            pendingExtractionAfterKey = true
                            showApiKeySheet = true
                        } else {
                            runExtraction(forceRefresh = activePrompt != null)
                        }
                    }
                }
            }
        )
    } else if (hasSeenIntroPref == true && showApiKeySheet) {
        PromptStudioApiKeySheet(
            keyStore = keyStore,
            hasExistingKey = hasKey,
            onDismiss = {
                pendingExtractionAfterKey = false
                showApiKeySheet = false
            },
            onKeyVerifiedSaved = {
                hasKey = true
                showApiKeySheet = false
                if (pendingExtractionAfterKey && selectedUri != null) {
                    pendingExtractionAfterKey = false
                    runExtraction(forceRefresh = false)
                }
            },
            onKeyCleared = {
                hasKey = false
                pendingExtractionAfterKey = false
                showApiKeySheet = false
            }
        )
    }
}

@Composable
private fun TransferScopeChip(
    label: String,
    checked: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    isDark: Boolean,
    cardBorder: Color,
    textPrimary: Color,
    textSecondary: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = if (checked) accentColor.copy(alpha = 0.14f) else if (isDark) Color(0xFF0A0B0E) else Color(0xFFF3F6FA),
        border = BorderStroke(1.dp, if (checked) accentColor.copy(alpha = 0.65f) else cardBorder),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) accentColor else textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = if (checked) textPrimary else textSecondary,
                fontSize = 11.sp,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (checked) accentColor else Color.Transparent)
                    .border(1.dp, if (checked) accentColor else cardBorder, CircleShape)
            ) {
                if (checked) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}
