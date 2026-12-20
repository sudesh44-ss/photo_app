package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.CaptionLanguageOption
import com.example.photo.engine.player.CaptionPipelineStage
import com.example.photo.engine.player.CaptionProgressState
import com.example.photo.engine.player.CaptionSpeechLanguage
import com.example.photo.engine.player.DubVoiceGender
import com.example.photo.engine.player.DubbedAudioMixer
import com.example.photo.engine.player.DubbingProgressState
import com.example.photo.engine.player.MediaTrackChoice
import com.example.photo.engine.player.SubtitleCueUtils
import com.example.photo.engine.player.SubtitleTextSize
import java.util.Locale
import kotlin.math.roundToInt

enum class AudioSubtitlesFocusSection {
    AUDIO,
    SUBTITLES
}

/**
 * VLC-Style Audio Tracks, External Subtitles Picker, On-Device Auto-Captions (English / Hindi),
 * Any->Any ML Kit Subtitle Translator, Subtitle Size & Sync Delay Sheet
 * styled in Glimpse's AMOLED #000000 Frosted Liquid Glass design system.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioSubtitlesSheet(
    audioTracks: List<MediaTrackChoice>,
    subtitleTracks: List<MediaTrackChoice>,
    externalSubtitleName: String?,
    subtitleSize: SubtitleTextSize,
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    onSelectAudioTrack: (MediaTrackChoice) -> Unit,
    onSelectSubtitleTrack: (MediaTrackChoice) -> Unit,
    onDisableSubtitles: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onSelectSubtitleSize: (SubtitleTextSize) -> Unit,
    onAdjustAudioDelayMs: (Long) -> Unit,
    onAdjustSubtitleDelayMs: (Long) -> Unit,
    onDismiss: () -> Unit,
    initialFocusSection: AudioSubtitlesFocusSection = AudioSubtitlesFocusSection.AUDIO,
    isAiCaptionsActive: Boolean = false,
    isTranslatedActive: Boolean = false,
    aiCueCount: Int = 0,
    selectedSpeechLanguage: CaptionSpeechLanguage = CaptionSpeechLanguage.ENGLISH,
    sourceTranslateLanguageCode: String = "auto",
    targetTranslateLanguageCode: String = "ja",
    captionProgress: CaptionProgressState = CaptionProgressState(),
    onAutoGenerateCaptions: (CaptionSpeechLanguage) -> Unit = {},
    onTranslateSubtitles: (sourceCode: String, targetCode: String) -> Unit = { _, _ -> },
    onCancelCaptionJob: () -> Unit = {},
    isAiDubbingActive: Boolean = false,
    dubSourceLanguageCode: String = "auto",
    dubTargetLanguageCode: String = "hi",
    dubVoiceGender: DubVoiceGender = DubVoiceGender.FEMALE,
    dubOriginalBgmVolume: Float = DubbedAudioMixer.DEFAULT_ORIGINAL_BGM_VOLUME,
    dubProgress: DubbingProgressState = DubbingProgressState(),
    dubCueCount: Int = 0,
    onStartAiDubbing: (sourceCode: String, targetCode: String, gender: DubVoiceGender) -> Unit = { _, _, _ -> },
    onChangeDubBgmVolume: (Float) -> Unit = {},
    onCancelDubbingJob: () -> Unit = {},
    autoSkipIntroOutro: Boolean = false,
    onToggleAutoSkipIntroOutro: (Boolean) -> Unit = {},
    nightModeEnabled: Boolean = false,
    onToggleNightMode: (Boolean) -> Unit = {},
    voiceBoostEnabled: Boolean = false,
    onToggleVoiceBoost: (Boolean) -> Unit = {},
    skipSilencesEnabled: Boolean = false,
    onToggleSkipSilences: (Boolean) -> Unit = {},
    autoSkipSponsors: Boolean = false,
    onToggleAutoSkipSponsors: (Boolean) -> Unit = {},
    dualSubtitlesEnabled: Boolean = false,
    onToggleDualSubtitles: (Boolean) -> Unit = {},
    secondarySubtitleLangCode: String = "hi",
    onSelectSecondaryLanguage: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScrollState = rememberScrollState()
    var subtitlesSectionTopPx by remember { mutableIntStateOf(0) }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    LaunchedEffect(initialFocusSection, subtitlesSectionTopPx) {
        if (initialFocusSection == AudioSubtitlesFocusSection.SUBTITLES && subtitlesSectionTopPx > 0) {
            sheetScrollState.animateScrollTo(subtitlesSectionTopPx)
        }
    }

    var showLanguagePicker by remember { mutableStateOf(false) }
    var showDubLanguagePicker by remember { mutableStateOf(false) }
    var draftSpeechLang by remember(selectedSpeechLanguage) { mutableStateOf(selectedSpeechLanguage) }
    var draftSourceCode by remember(sourceTranslateLanguageCode) { mutableStateOf(sourceTranslateLanguageCode) }
    var draftTargetCode by remember(targetTranslateLanguageCode) { mutableStateOf(targetTranslateLanguageCode) }
    var draftDubSourceCode by remember(dubSourceLanguageCode) { mutableStateOf(dubSourceLanguageCode) }
    var draftDubTargetCode by remember(dubTargetLanguageCode) { mutableStateOf(dubTargetLanguageCode) }
    var draftDubGender by remember(dubVoiceGender) { mutableStateOf(dubVoiceGender) }
    var searchQuery by remember { mutableStateOf("") }
    var dubSearchQuery by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(Color(0xF50B0B0E))
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f))
                    ),
                    sheetShape
                )
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .verticalScroll(sheetScrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.35f))
            )

            Text(
                text = "Audio & Subtitles",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            )

            // AUDIO TRACKS SECTION
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Outlined.Audiotrack, null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
                Text(
                    text = "Audio Tracks",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White.copy(alpha = 0.8f),
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            if (audioTracks.isEmpty()) {
                Text(
                    text = "Default audio stream",
                    style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.55f))
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    audioTracks.forEach { track ->
                        SheetSelectableTrackRow(
                            label = track.label,
                            selected = track.isSelected && !isAiDubbingActive,
                            onClick = { onSelectAudioTrack(track) }
                        )
                    }
                }
            }

            // SMART AUDIO ENHANCER (Night Mode DRC & Voice Boost 1kHz-4kHz)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x14FFFFFF))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart Audio Enhancer",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Real-time DRC compressor & dialogue clarity EQ",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                        )
                    }
                    if (nightModeEnabled || voiceBoostEnabled) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF34D399).copy(alpha = 0.22f))
                                .border(1.dp, Color(0xFF34D399).copy(alpha = 0.55f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFF6EE7B7),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerGlassFilterChip(
                        label = if (nightModeEnabled) "Night Mode • ON" else "Night Mode (DRC)",
                        selected = nightModeEnabled,
                        onClick = { onToggleNightMode(!nightModeEnabled) }
                    )
                    PlayerGlassFilterChip(
                        label = if (voiceBoostEnabled) "Voice Boost • ON" else "Voice Boost (1–4 kHz)",
                        selected = voiceBoostEnabled,
                        onClick = { onToggleVoiceBoost(!voiceBoostEnabled) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerGlassFilterChip(
                        label = if (skipSilencesEnabled) "Skip Silences (2.5x) • ON" else "Skip Silences (2.5x)",
                        selected = skipSilencesEnabled,
                        onClick = { onToggleSkipSilences(!skipSilencesEnabled) }
                    )
                    PlayerGlassFilterChip(
                        label = if (autoSkipSponsors) "Auto-Skip Sponsors • ON" else "Auto-Skip Sponsors",
                        selected = autoSkipSponsors,
                        onClick = { onToggleAutoSkipSponsors(!autoSkipSponsors) }
                    )
                }
            }

            // AI DUBBED AUDIO (ANY -> ANY LANGUAGE) CARD
            val dubSrcName = if (draftDubSourceCode == "auto") "Auto" else {
                SubtitleCueUtils.findLanguageOption(draftDubSourceCode)?.displayName ?: draftDubSourceCode.uppercase()
            }
            val dubDstName = SubtitleCueUtils.findLanguageOption(draftDubTargetCode)?.displayName ?: draftDubTargetCode.uppercase()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isAiDubbingActive) Color(0x22A855F7) else Color(0x14FFFFFF))
                    .border(
                        width = 1.dp,
                        color = if (isAiDubbingActive) Color(0xFFC084FC).copy(alpha = 0.7f) else Color.White.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { showDubLanguagePicker = !showDubLanguagePicker }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = null,
                        tint = Color(0xFFC084FC),
                        modifier = Modifier.size(19.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Dubbed Audio",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = if (isAiDubbingActive && dubCueCount > 0) {
                                "$dubSrcName → $dubDstName (${draftDubGender.label}) • $dubCueCount lines"
                            } else {
                                "On-device any-to-any voice dubbing"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (isAiDubbingActive) Color(0xFFE9D5FF) else Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x22FFFFFF))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "$dubSrcName → $dubDstName",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }

                // Voice gender pills + quick Re-dub / Activate row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DubVoiceGender.entries.forEach { g ->
                            PlayerGlassFilterChip(
                                label = g.label,
                                selected = draftDubGender == g,
                                onClick = {
                                    draftDubGender = g
                                    onStartAiDubbing(draftDubSourceCode, draftDubTargetCode, g)
                                }
                            )
                        }
                    }
                    PlayerGlassFilterChip(
                        label = if (isAiDubbingActive) "Active ✓" else "Dub Now",
                        selected = isAiDubbingActive,
                        onClick = { onStartAiDubbing(draftDubSourceCode, draftDubTargetCode, draftDubGender) }
                    )
                }

                if (dubProgress.isActive) {
                    CaptionProgressStrip(
                        progress = CaptionProgressState(
                            stage = CaptionPipelineStage.TRANSLATING,
                            progressFraction = dubProgress.progressFraction,
                            statusMessage = dubProgress.statusMessage
                        ),
                        onCancel = onCancelDubbingJob
                    )
                } else if (dubProgress.errorMessage != null) {
                    Text(
                        text = dubProgress.errorMessage,
                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5), fontSize = 11.sp)
                    )
                }

                if (isAiDubbingActive || showDubLanguagePicker) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Original BGM Volume",
                                style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.75f))
                            )
                            Text(
                                text = "${(dubOriginalBgmVolume * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFFE9D5FF),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        Slider(
                            value = dubOriginalBgmVolume.coerceIn(0f, 1f),
                            onValueChange = onChangeDubBgmVolume,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFC084FC),
                                activeTrackColor = Color(0xFFC084FC),
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            )
                        )
                    }
                }

                AnimatedVisibility(visible = showDubLanguagePicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Source Audio",
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.White.copy(alpha = 0.78f))
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                PlayerGlassFilterChip(
                                    label = "Auto-Detect",
                                    selected = draftDubSourceCode == "auto",
                                    onClick = { draftDubSourceCode = "auto" }
                                )
                            }
                            items(SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES.take(16)) { lang ->
                                PlayerGlassFilterChip(
                                    label = lang.displayName,
                                    selected = draftDubSourceCode == lang.mlKitCode,
                                    onClick = { draftDubSourceCode = lang.mlKitCode }
                                )
                            }
                        }

                        Text(
                            text = "Target Dubbed Voice",
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.White.copy(alpha = 0.78f))
                        )
                        OutlinedTextField(
                            value = dubSearchQuery,
                            onValueChange = { dubSearchQuery = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "Search target voice (Hindi, English, Japanese...)",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 12.sp
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                            },
                            trailingIcon = {
                                if (dubSearchQuery.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Clear",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp).clickable { dubSearchQuery = "" }
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFC084FC),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                focusedContainerColor = Color(0x14FFFFFF),
                                unfocusedContainerColor = Color(0x0DFFFFFF)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        val filteredDubTargets = remember(dubSearchQuery) {
                            val q = dubSearchQuery.trim().lowercase(Locale.ROOT)
                            if (q.isEmpty()) SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES
                            else SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES.filter { lang ->
                                lang.displayName.lowercase(Locale.ROOT).contains(q) ||
                                    lang.nativeName.lowercase(Locale.ROOT).contains(q) ||
                                    lang.mlKitCode.contains(q)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 175.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(filteredDubTargets, key = { it.mlKitCode }) { option ->
                                TargetLanguageOptionRow(
                                    option = option,
                                    selected = draftDubTargetCode == option.mlKitCode,
                                    onClick = {
                                        draftDubTargetCode = option.mlKitCode
                                        showDubLanguagePicker = false
                                        onStartAiDubbing(draftDubSourceCode, option.mlKitCode, draftDubGender)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            DelayStepperRow(
                label = "Audio Delay",
                delayMs = audioDelayMs,
                onMinus = { onAdjustAudioDelayMs(audioDelayMs - 50L) },
                onReset = { onAdjustAudioDelayMs(0L) },
                onPlus = { onAdjustAudioDelayMs(audioDelayMs + 50L) }
            )

            Spacer(modifier = Modifier.height(2.dp))

            // SUBTITLES / CAPTIONS SECTION
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        subtitlesSectionTopPx = coords.positionInParent().y.roundToInt()
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.ClosedCaption, null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
                    Text(
                        text = "Subtitles / Captions",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White.copy(alpha = 0.8f),
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                PlayerGlassFilterChip(
                    label = if (dualSubtitlesEnabled) "Dual Subtitles • ON" else "Dual Subtitles",
                    selected = dualSubtitlesEnabled,
                    onClick = { onToggleDualSubtitles(!dualSubtitlesEnabled) }
                )
            }
            AnimatedVisibility(visible = dualSubtitlesEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x1638BDF8))
                        .border(1.dp, Color(0x5538BDF8), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Secondary Learning Language (Stacked Below Primary)",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFBAE6FD), fontSize = 11.sp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES.take(12)) { lang ->
                            PlayerGlassFilterChip(
                                label = lang.displayName,
                                selected = secondarySubtitleLangCode == lang.mlKitCode,
                                onClick = { onSelectSecondaryLanguage(lang.mlKitCode) }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SheetSelectableTrackRow(
                    label = "Off",
                    selected = subtitleTracks.none { it.isSelected } && !isAiCaptionsActive && externalSubtitleName == null,
                    onClick = onDisableSubtitles
                )
                subtitleTracks.forEach { track ->
                    SheetSelectableTrackRow(
                        label = track.label,
                        selected = track.isSelected && !isAiCaptionsActive,
                        onClick = { onSelectSubtitleTrack(track) }
                    )
                }
            }

            // Load External Subtitle (.srt / .vtt / .ass)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x16FFFFFF))
                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onPickExternalSubtitle)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select subtitle file (.srt, .vtt, .ass)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    if (!externalSubtitleName.isNullOrBlank()) {
                        Text(
                            text = "Loaded: $externalSubtitleName",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 1. AUTO-GENERATE CAPTIONS (ENGLISH / HINDI) ROW CARD
            val isSttActive = captionProgress.isActive &&
                (captionProgress.stage == CaptionPipelineStage.EXTRACTING_AUDIO ||
                    captionProgress.stage == CaptionPipelineStage.TRANSCRIBING)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isAiCaptionsActive && !isTranslatedActive) Color(0x2238BDF8) else Color(0x14FFFFFF))
                    .border(
                        width = 1.dp,
                        color = if (isAiCaptionsActive && !isTranslatedActive) Color(0xFF38BDF8).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onAutoGenerateCaptions(draftSpeechLang) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(19.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Generate Captions",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        val sub = when {
                            isAiCaptionsActive && !isTranslatedActive && aiCueCount > 0 ->
                                "${draftSpeechLang.shortLabel} active • $aiCueCount synced cues"
                            else -> "English & Hindi • Smart vocal sync"
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (isAiCaptionsActive && !isTranslatedActive) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isAiCaptionsActive && !isTranslatedActive) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Active",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CaptionSpeechLanguage.entries.forEach { lang ->
                            PlayerGlassFilterChip(
                                label = lang.shortLabel,
                                selected = draftSpeechLang == lang,
                                onClick = {
                                    draftSpeechLang = lang
                                    onAutoGenerateCaptions(lang)
                                }
                            )
                        }
                    }
                }

                if (isSttActive) {
                    CaptionProgressStrip(
                        progress = captionProgress,
                        onCancel = onCancelCaptionJob
                    )
                }
            }

            // 2. TRANSLATE SUBTITLES (ANY -> ANY) ROW CARD + SEARCHABLE LANGUAGE PICKER
            val srcName = if (draftSourceCode == "auto") "Auto" else {
                SubtitleCueUtils.findLanguageOption(draftSourceCode)?.displayName ?: draftSourceCode.uppercase()
            }
            val dstName = SubtitleCueUtils.findLanguageOption(draftTargetCode)?.displayName ?: draftTargetCode.uppercase()
            val isTranslateActive = captionProgress.isActive &&
                (captionProgress.stage == CaptionPipelineStage.DOWNLOADING_MODEL ||
                    captionProgress.stage == CaptionPipelineStage.TRANSLATING)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isTranslatedActive && isAiCaptionsActive) Color(0x2222C55E) else Color(0x14FFFFFF))
                    .border(
                        width = 1.dp,
                        color = if (isTranslatedActive && isAiCaptionsActive) Color(0xFF34D399).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { showLanguagePicker = !showLanguagePicker }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Translate,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(19.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Translate Subtitles",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = if (isTranslatedActive && isAiCaptionsActive) {
                                "$srcName → $dstName active"
                            } else {
                                "On-device ML Kit • Preserves dialogue sync"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (isTranslatedActive && isAiCaptionsActive) Color(0xFF34D399) else Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x22FFFFFF))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "$srcName → $dstName",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }

                if (isTranslateActive) {
                    CaptionProgressStrip(
                        progress = captionProgress,
                        onCancel = onCancelCaptionJob
                    )
                } else if (captionProgress.stage == CaptionPipelineStage.ERROR && !captionProgress.errorMessage.isNullOrBlank()) {
                    Text(
                        text = captionProgress.errorMessage,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.sp
                        )
                    )
                }

                AnimatedVisibility(visible = showLanguagePicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Source Language",
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.White.copy(alpha = 0.78f))
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                PlayerGlassFilterChip(
                                    label = "Auto-Detect",
                                    selected = draftSourceCode == "auto",
                                    onClick = { draftSourceCode = "auto" }
                                )
                            }
                            items(SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES.take(16)) { lang ->
                                PlayerGlassFilterChip(
                                    label = lang.displayName,
                                    selected = draftSourceCode == lang.mlKitCode,
                                    onClick = { draftSourceCode = lang.mlKitCode }
                                )
                            }
                        }

                        Text(
                            text = "Target Language",
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.White.copy(alpha = 0.78f))
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "Search 55+ languages (Japanese, Hindi, Korean...)",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 12.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Clear",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { searchQuery = "" }
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF34D399),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                focusedContainerColor = Color(0x14FFFFFF),
                                unfocusedContainerColor = Color(0x0DFFFFFF)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        val filteredTargets = remember(searchQuery) {
                            val q = searchQuery.trim().lowercase(Locale.ROOT)
                            if (q.isEmpty()) {
                                SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES
                            } else {
                                SubtitleCueUtils.SUPPORTED_TRANSLATION_LANGUAGES.filter { lang ->
                                    lang.displayName.lowercase(Locale.ROOT).contains(q) ||
                                        lang.nativeName.lowercase(Locale.ROOT).contains(q) ||
                                        lang.mlKitCode.contains(q)
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 185.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(filteredTargets, key = { it.mlKitCode }) { option ->
                                TargetLanguageOptionRow(
                                    option = option,
                                    selected = draftTargetCode == option.mlKitCode,
                                    onClick = {
                                        draftTargetCode = option.mlKitCode
                                        showLanguagePicker = false
                                        onTranslateSubtitles(draftSourceCode, option.mlKitCode)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Subtitle Size selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Subtitle Size",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleTextSize.entries.forEach { sizeOption ->
                        PlayerGlassFilterChip(
                            label = sizeOption.label,
                            selected = subtitleSize == sizeOption,
                            onClick = { onSelectSubtitleSize(sizeOption) }
                        )
                    }
                }
            }

            DelayStepperRow(
                label = "Subtitle Delay",
                delayMs = subtitleDelayMs,
                onMinus = { onAdjustSubtitleDelayMs(subtitleDelayMs - 50L) },
                onReset = { onAdjustSubtitleDelayMs(0L) },
                onPlus = { onAdjustSubtitleDelayMs(subtitleDelayMs + 50L) }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x0DFFFFFF))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .clickable { onToggleAutoSkipIntroOutro(!autoSkipIntroOutro) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Skip Intro & Outro",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = if (autoSkipIntroOutro) {
                            "Automatically jumps past detected openings & credits"
                        } else {
                            "Show floating Skip Intro / Music / Outro pill instead"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 11.sp
                        )
                    )
                }
                androidx.compose.material3.Switch(
                    checked = autoSkipIntroOutro,
                    onCheckedChange = onToggleAutoSkipIntroOutro
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun CaptionProgressStrip(
    progress: CaptionProgressState,
    onCancel: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = progress.statusMessage.ifBlank { "Processing audio..." },
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Cancel",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color(0xFFFCA5A5),
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        LinearProgressIndicator(
            progress = { progress.progressFraction.coerceIn(0.02f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape),
            color = Color(0xFF38BDF8),
            trackColor = Color.White.copy(alpha = 0.14f)
        )
    }
}

@Composable
private fun TargetLanguageOptionRow(
    option: CaptionLanguageOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0x2834D399) else Color(0x10FFFFFF))
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFF34D399).copy(alpha = 0.7f) else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = option.displayName,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color.White,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 13.sp
                )
            )
            Text(
                text = option.nativeName,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp
                )
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = Color(0xFF34D399),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun SheetSelectableTrackRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0x28FFFFFF) else Color(0x0DFFFFFF))
            .border(
                width = 1.dp,
                color = if (selected) Color.White.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = Color.White,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun DelayStepperRow(
    label: String,
    delayMs: Long,
    onMinus: () -> Unit,
    onReset: () -> Unit,
    onPlus: () -> Unit
) {
    val sign = if (delayMs > 0L) "+" else ""
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x0DFFFFFF))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White.copy(alpha = 0.78f),
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = "${sign}${delayMs} ms",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PlayerGlassFilterChip(label = "-50ms", selected = false, onClick = onMinus)
            if (delayMs != 0L) {
                PlayerGlassFilterChip(label = "Reset", selected = false, onClick = onReset)
            }
            PlayerGlassFilterChip(label = "+50ms", selected = false, onClick = onPlus)
        }
    }
}
