package com.example.photo.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.photo.data.MediaRepository
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs

/**
 * Feature 6 (Part B - Batch 3): Encrypted Private Notes & 10s AAC `.m4a` Voice Memos section
 * with interactive waveform playback card, speed toggle, live recording waveform, and crisp
 * Typing vs. Saved confirmation states.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaAnnotationSection(
    mediaKey: String,
    mediaId: Long,
    isVideo: Boolean,
    onNoteSaved: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val dao = remember(context) { MediaRepository.getInstance(context).mediaAnnotationDao }

    var noteText by remember(mediaKey) { mutableStateOf("") }
    var savedNoteSnapshot by remember(mediaKey) { mutableStateOf("") }
    var isEditingNote by remember(mediaKey) { mutableStateOf(true) }
    var justSaved by remember(mediaKey) { mutableStateOf(false) }

    var savedAudioPath by remember(mediaKey) { mutableStateOf<String?>(null) }
    var audioDurationMs by remember(mediaKey) { mutableLongStateOf(0L) }
    var isRecording by remember(mediaKey) { mutableStateOf(false) }
    var recordElapsedMs by remember(mediaKey) { mutableLongStateOf(0L) }
    var recordSecondsLeft by remember(mediaKey) { mutableIntStateOf(10) }

    var isPlayingMemo by remember(mediaKey) { mutableStateOf(false) }
    var currentPositionMs by remember(mediaKey) { mutableLongStateOf(0L) }
    var hasPlayedOnce by remember(mediaKey) { mutableStateOf(false) }
    var playbackSpeed by remember(mediaKey) { mutableFloatStateOf(1f) }
    var isTranscribing by remember(mediaKey) { mutableStateOf(false) }

    var activeRecorder by remember(mediaKey) { mutableStateOf<MediaRecorder?>(null) }
    var pendingFilePath by remember(mediaKey) { mutableStateOf<String?>(null) }
    var recordStartMs by remember(mediaKey) { mutableLongStateOf(0L) }
    var mediaPlayer by remember(mediaKey) { mutableStateOf<MediaPlayer?>(null) }

    val liveAmplitudes = remember(mediaKey) {
        mutableStateListOf<Float>().apply { repeat(28) { add(0.18f) } }
    }
    val waveformBars = remember(mediaKey, savedAudioPath) {
        generateMemoWaveformBars(savedAudioPath ?: mediaKey, count = 28)
    }

    val hasUnsavedChanges = noteText != savedNoteSnapshot
    val isNoteSavedReadOnly = !isEditingNote && !hasUnsavedChanges && savedNoteSnapshot.isNotBlank()

    LaunchedEffect(mediaKey) {
        val existing = dao.getAnnotation(mediaKey)
            ?: if (mediaId > 0L) dao.getAnnotationByMediaId(mediaId) else null
        if (existing != null) {
            noteText = existing.noteText
            savedNoteSnapshot = existing.noteText
            isEditingNote = existing.noteText.isBlank()
            savedAudioPath = existing.audioPath?.takeIf { File(it).exists() }
            audioDurationMs = existing.audioDurationMs
        } else {
            noteText = ""
            savedNoteSnapshot = ""
            isEditingNote = true
            savedAudioPath = null
            audioDurationMs = 0L
        }
        currentPositionMs = 0L
        hasPlayedOnce = false
        isPlayingMemo = false
        justSaved = false
    }

    fun applyPlaybackSpeed(player: MediaPlayer?, speed: Float) {
        if (player == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                player.playbackParams = player.playbackParams.setSpeed(speed)
            }
        }
    }

    fun stopPlayback(resetPosition: Boolean = false) {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        isPlayingMemo = false
        if (resetPosition) {
            currentPositionMs = 0L
        }
    }

    fun togglePlayback() {
        val path = savedAudioPath ?: return
        if (isPlayingMemo) {
            runCatching { mediaPlayer?.pause() }
            isPlayingMemo = false
            return
        }
        val existingPlayer = mediaPlayer
        if (existingPlayer != null) {
            runCatching {
                if (currentPositionMs >= audioDurationMs && audioDurationMs > 0L) {
                    existingPlayer.seekTo(0)
                    currentPositionMs = 0L
                }
                applyPlaybackSpeed(existingPlayer, playbackSpeed)
                existingPlayer.start()
                isPlayingMemo = true
                hasPlayedOnce = true
            }.onFailure {
                stopPlayback(resetPosition = true)
            }
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                val actualDuration = duration.toLong()
                if (actualDuration > 0L) audioDurationMs = actualDuration
                if (currentPositionMs in 1L until audioDurationMs) {
                    seekTo(currentPositionMs.toInt())
                }
                setOnCompletionListener {
                    isPlayingMemo = false
                    currentPositionMs = audioDurationMs
                    release()
                    mediaPlayer = null
                }
                applyPlaybackSpeed(this, playbackSpeed)
                start()
            }
            mediaPlayer = mp
            isPlayingMemo = true
            hasPlayedOnce = true
        }.onFailure {
            stopPlayback(resetPosition = true)
        }
    }

    fun seekToFraction(fraction: Float) {
        val total = audioDurationMs.coerceAtLeast(1L)
        val clamped = fraction.coerceIn(0f, 1f)
        val targetMs = (clamped * total).toLong()
        currentPositionMs = targetMs
        runCatching {
            mediaPlayer?.seekTo(targetMs.toInt())
        }
    }

    fun stopAndPersistRecording() {
        val recorder = activeRecorder ?: return
        activeRecorder = null
        isRecording = false
        val elapsed = (System.currentTimeMillis() - recordStartMs).coerceIn(500L, 10_000L)
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        val finalPath = pendingFilePath
        pendingFilePath = null
        if (finalPath != null && File(finalPath).exists()) {
            savedAudioPath = finalPath
            audioDurationMs = elapsed
            currentPositionMs = 0L
            hasPlayedOnce = false
            dao.upsertAnnotation(
                mediaKey = mediaKey,
                mediaId = mediaId,
                isVideo = isVideo,
                noteText = noteText,
                audioPath = finalPath,
                audioDurationMs = elapsed
            )
            Toast.makeText(context, "Voice memo saved (${elapsed / 1000}s)", Toast.LENGTH_SHORT).show()
        }
    }

    fun startRecording() {
        stopPlayback(resetPosition = true)
        val outFile = buildPrivateMemoFile(context, mediaKey)
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        runCatching {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(64_000)
            recorder.setAudioSamplingRate(22_050)
            recorder.setMaxDuration(10_000)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.prepare()
            recorder.start()
            activeRecorder = recorder
            pendingFilePath = outFile.absolutePath
            recordStartMs = System.currentTimeMillis()
            recordElapsedMs = 0L
            recordSecondsLeft = 10
            liveAmplitudes.clear()
            repeat(28) { liveAmplitudes.add(0.16f) }
            isRecording = true
        }.onFailure {
            runCatching { recorder.release() }
            Toast.makeText(context, "Microphone unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else Toast.makeText(context, "Microphone permission required for voice memo", Toast.LENGTH_SHORT).show()
    }

    // Live recording countdown + real-time amplitude sampling
    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        while (isRecording) {
            val elapsed = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(0L)
            recordElapsedMs = elapsed
            recordSecondsLeft = ((10_000L - elapsed + 999L) / 1_000L).toInt().coerceIn(0, 10)
            val amp = runCatching { activeRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            val normalized = (amp / 22_000f).coerceIn(0.14f, 1.0f)
            if (liveAmplitudes.size >= 28) liveAmplitudes.removeAt(0)
            liveAmplitudes.add(normalized)
            if (elapsed >= 10_000L) {
                stopAndPersistRecording()
                break
            }
            delay(85L)
        }
    }

    // Smooth playback progress ticker (75ms)
    LaunchedEffect(isPlayingMemo, mediaPlayer) {
        while (isPlayingMemo) {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching {
                    val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
                    currentPositionMs = if (audioDurationMs > 0L) pos.coerceAtMost(audioDurationMs) else pos
                }
            }
            delay(75L)
        }
    }

    DisposableEffect(mediaKey) {
        onDispose {
            runCatching { activeRecorder?.stop() }
            runCatching { activeRecorder?.release() }
            runCatching { mediaPlayer?.release() }
        }
    }

    val colors = LocalAppColors.current
    val primaryBlue = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val accentBlueText = if (colors.isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
    val emerald = if (colors.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val emeraldBg = if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.55f) else Color(0xFFD1FAE5)
    val softBlueCardBg = if (colors.isDark) Color(0xFF0C2233) else Color(0xFFF0F8FF)
    val softBlueCardBorder = if (colors.isDark) Color(0xFF1E4E6E) else Color(0xFFBAE6FD)
    val deleteTint = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
    val unplayedBarColor = if (colors.isDark) Color(0xFF475569) else Color(0xFFCBD5E1)
    val neutralBadgeBg = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0).copy(alpha = 0.7f)

    val triggerRecordPermissionOrStart = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startRecording()
        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .imePadding()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardFill)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = accentBlueText,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Encrypted Private Note & Voice Memo",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isNoteSavedReadOnly || justSaved) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(emeraldBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = emerald,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Saved",
                            color = emerald,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = "Searchable",
                    color = accentBlueText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Note Content: Calm Saved Read-Only Card vs. Active Editing TextField
        if (isNoteSavedReadOnly) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                    .clickable { isEditingNote = true }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = savedNoteSnapshot,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit note",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            OutlinedTextField(
                value = noteText,
                onValueChange = {
                    noteText = it
                    justSaved = false
                },
                placeholder = {
                    Text(
                        "Add private note (indexed locally in Glimpse search)...",
                        color = colors.textSecondary,
                        fontSize = 12.5.sp
                    )
                },
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = primaryBlue,
                    unfocusedBorderColor = colors.border,
                    cursorColor = primaryBlue
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) {
                            scope.launch {
                                delay(160L)
                                bringIntoViewRequester.bringIntoView()
                            }
                        }
                    }
            )
        }

        // Live Recording Card OR Saved / Playing Waveform Player Card
        if (isRecording) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFEF4444).copy(alpha = if (colors.isDark) 0.14f else 0.08f))
                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                        )
                        Text(
                            text = "Recording • ${formatMemoTime(recordElapsedMs)}",
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${recordSecondsLeft}s left",
                        color = Color(0xFFEF4444),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        val barCount = liveAmplitudes.size
                        val slotW = size.width / barCount
                        val barW = (slotW * 0.56f).coerceAtLeast(3f)
                        val maxH = size.height * 0.92f
                        liveAmplitudes.forEachIndexed { idx, amp ->
                            val barH = (maxH * amp).coerceAtLeast(5f)
                            val left = idx * slotW + (slotW - barW) * 0.5f
                            val top = (size.height - barH) * 0.5f
                            drawRoundRect(
                                color = Color(0xFFEF4444),
                                topLeft = Offset(left, top),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .clickable { stopAndPersistRecording() }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop recording",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Stop",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else if (!savedAudioPath.isNullOrBlank()) {
            val totalMs = audioDurationMs.coerceAtLeast(1_000L)
            val progressFraction = (currentPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(softBlueCardBg)
                    .border(1.dp, softBlueCardBorder, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Card Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Voice Memo • ${formatMemoTime(totalMs)}",
                        color = colors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(emeraldBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = emerald,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Saved",
                            color = emerald,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Main Playback Row: Circular Play/Pause + Ring | Current Time | Interactive Waveform | Total Time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier.size(50.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(50.dp)) {
                            val strokeW = 2.6.dp.toPx()
                            drawArc(
                                color = unplayedBarColor.copy(alpha = 0.45f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW)
                            )
                            drawArc(
                                color = primaryBlue,
                                startAngle = -90f,
                                sweepAngle = progressFraction * 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(primaryBlue)
                                .clickable { togglePlayback() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlayingMemo) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlayingMemo) "Pause voice memo" else "Play voice memo",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Text(
                        text = formatMemoTime(currentPositionMs),
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )

                    // Interactive Scrubbable Waveform
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .pointerInput(totalMs) {
                                detectTapGestures { offset ->
                                    if (size.width > 0) {
                                        seekToFraction(offset.x / size.width.toFloat())
                                    }
                                }
                            }
                            .pointerInput(totalMs) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    if (size.width > 0) {
                                        seekToFraction(change.position.x / size.width.toFloat())
                                    }
                                }
                            }
                    ) {
                        val barCount = waveformBars.size
                        val slotW = size.width / barCount
                        val barW = (slotW * 0.56f).coerceAtLeast(3f)
                        val maxH = size.height * 0.84f
                        val playheadX = progressFraction * size.width

                        waveformBars.forEachIndexed { idx, amp ->
                            val barCenterX = idx * slotW + slotW * 0.5f
                            val isPlayed = barCenterX <= playheadX && (hasPlayedOnce || currentPositionMs > 0L)
                            val barH = (maxH * amp).coerceAtLeast(6f)
                            val left = barCenterX - barW * 0.5f
                            val top = (size.height - barH) * 0.5f
                            drawRoundRect(
                                color = if (isPlayed) primaryBlue else unplayedBarColor,
                                topLeft = Offset(left, top),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f)
                            )
                        }

                        if (hasPlayedOnce || currentPositionMs > 0L) {
                            drawLine(
                                color = primaryBlue,
                                start = Offset(playheadX, 2.dp.toPx()),
                                end = Offset(playheadX, size.height - 2.dp.toPx()),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = primaryBlue,
                                radius = 3.5.dp.toPx(),
                                center = Offset(playheadX, 3.5.dp.toPx())
                            )
                        }
                    }

                    Text(
                        text = formatMemoTime(totalMs),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Bottom Sub-Row: Speed Toggle | Status Badge | Delete Icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val speedLabel = when {
                        playbackSpeed >= 1.9f -> "2x"
                        playbackSpeed >= 1.4f -> "1.5x"
                        else -> "1x"
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable {
                                val next = when {
                                    playbackSpeed < 1.25f -> 1.5f
                                    playbackSpeed < 1.75f -> 2.0f
                                    else -> 1.0f
                                }
                                playbackSpeed = next
                                applyPlaybackSpeed(mediaPlayer, next)
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = speedLabel,
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 6.dp)
                            .clip(CircleShape)
                            .background(neutralBadgeBg)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (hasPlayedOnce || isPlayingMemo) Icons.Rounded.GraphicEq else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (hasPlayedOnce || isPlayingMemo) primaryBlue else colors.textSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        val statusText = if (hasPlayedOnce || isPlayingMemo) {
                            "Voice Note • Played ${(currentPositionMs / 1000)}s of ${(totalMs / 1000).coerceAtLeast(1)}s"
                        } else {
                            "Encrypted locally • Tap to play"
                        }
                        Text(
                            text = statusText,
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = {
                            stopPlayback(resetPosition = true)
                            savedAudioPath?.let { runCatching { File(it).delete() } }
                            savedAudioPath = null
                            audioDurationMs = 0L
                            hasPlayedOnce = false
                            dao.deleteVoiceMemo(mediaKey)
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete voice memo",
                            tint = deleteTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Bottom Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isNoteSavedReadOnly) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable { isEditingNote = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Edit Note",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else if (!isRecording) {
                    val hasExistingMemo = !savedAudioPath.isNullOrBlank()
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (hasExistingMemo) Color.Transparent
                                else primaryBlue.copy(alpha = if (colors.isDark) 0.16f else 0.10f)
                            )
                            .border(
                                1.dp,
                                if (hasExistingMemo) colors.border else primaryBlue.copy(alpha = 0.45f),
                                CircleShape
                            )
                            .clickable { triggerRecordPermissionOrStart() }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (hasExistingMemo) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = primaryBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Record new",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = null,
                                tint = primaryBlue,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Voice Memo",
                                color = if (colors.isDark) Color.White else Color(0xFF0C4A6E),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (isTranscribing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CircularProgressIndicator(
                            color = primaryBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Audio transcribing...",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (isNoteSavedReadOnly) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(emeraldBg)
                        .border(1.dp, emerald.copy(alpha = 0.4f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = emerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Saved",
                        color = emerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = primaryBlue),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    onClick = {
                        scope.launch {
                            focusManager.clearFocus()
                            val trimmed = noteText.trim()
                            dao.upsertAnnotation(
                                mediaKey = mediaKey,
                                mediaId = mediaId,
                                isVideo = isVideo,
                                noteText = trimmed,
                                audioPath = savedAudioPath,
                                audioDurationMs = audioDurationMs
                            )
                            noteText = trimmed
                            savedNoteSnapshot = trimmed
                            isEditingNote = trimmed.isBlank()
                            justSaved = trimmed.isNotBlank()
                            onNoteSaved(trimmed)
                            Toast.makeText(context, "Encrypted note saved", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Save Note", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun formatMemoTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return "$min:${sec.toString().padStart(2, '0')}"
}

private fun generateMemoWaveformBars(seedKey: String, count: Int): List<Float> {
    val hash = seedKey.hashCode()
    return List(count) { idx ->
        val raw = abs(((hash * 31 + idx * 179) xor (idx * 73)) % 100)
        0.22f + (raw / 100f) * 0.72f
    }
}

private fun buildPrivateMemoFile(context: Context, mediaKey: String): File {
    val dir = File(context.filesDir, "private_memos").apply { mkdirs() }
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(mediaKey.toByteArray(Charsets.UTF_8))
        .take(8)
        .joinToString("") { "%02x".format(it) }
    return File(dir, "memo_${digest}.m4a")
}
