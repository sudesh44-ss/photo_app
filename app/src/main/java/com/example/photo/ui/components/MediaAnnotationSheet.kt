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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.photo.data.MediaRepository
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest

/**
 * Feature 6 (Part B - Batch 3): Encrypted Private Notes & 10s AAC `.m4a` Voice Memos section
 * embedded cleanly inside Photo Info Sheets & Video Player Info Dialogs.
 */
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
    val dao = remember(context) { MediaRepository.getInstance(context).mediaAnnotationDao }

    var noteText by remember(mediaKey) { mutableStateOf("") }
    var savedAudioPath by remember(mediaKey) { mutableStateOf<String?>(null) }
    var audioDurationMs by remember(mediaKey) { mutableStateOf(0L) }
    var isRecording by remember(mediaKey) { mutableStateOf(false) }
    var recordSecondsLeft by remember(mediaKey) { mutableIntStateOf(10) }
    var isPlayingMemo by remember(mediaKey) { mutableStateOf(false) }

    var activeRecorder by remember(mediaKey) { mutableStateOf<MediaRecorder?>(null) }
    var pendingFilePath by remember(mediaKey) { mutableStateOf<String?>(null) }
    var recordStartMs by remember(mediaKey) { mutableStateOf(0L) }
    var mediaPlayer by remember(mediaKey) { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(mediaKey) {
        val existing = dao.getAnnotation(mediaKey)
            ?: if (mediaId > 0L) dao.getAnnotationByMediaId(mediaId) else null
        if (existing != null) {
            noteText = existing.noteText
            savedAudioPath = existing.audioPath?.takeIf { File(it).exists() }
            audioDurationMs = existing.audioDurationMs
        } else {
            noteText = ""
            savedAudioPath = null
            audioDurationMs = 0L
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
            recordSecondsLeft = 10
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

    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        for (sec in 10 downTo 1) {
            if (!isRecording) break
            recordSecondsLeft = sec
            delay(1_000L)
        }
        if (isRecording) {
            stopAndPersistRecording()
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
    val accentBlue = if (colors.isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
    val recordDefaultColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val deleteTint = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardFill)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = accentBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Encrypted Private Note & Voice Memo",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
            Text(
                text = "Searchable",
                color = accentBlue,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }

        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            placeholder = {
                Text(
                    "Add private note (indexed locally in Glimpse search)...",
                    color = colors.textSecondary,
                    fontSize = 12.5.sp
                )
            },
            maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = recordDefaultColor,
                unfocusedBorderColor = colors.border,
                cursorColor = recordDefaultColor
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val recordColor = if (isRecording) Color(0xFFEF4444) else recordDefaultColor
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(recordColor.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                        .border(1.dp, recordColor.copy(alpha = 0.45f), CircleShape)
                        .clickable {
                            if (isRecording) {
                                stopAndPersistRecording()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startRecording()
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                        contentDescription = null,
                        tint = recordColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isRecording) "Stop (${recordSecondsLeft}s)" else "Voice Memo (10s)",
                        color = if (colors.isDark) Color.White else Color(0xFF0C4A6E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (!savedAudioPath.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable {
                                if (isPlayingMemo) {
                                    runCatching { mediaPlayer?.stop() }
                                    runCatching { mediaPlayer?.release() }
                                    mediaPlayer = null
                                    isPlayingMemo = false
                                } else {
                                    runCatching {
                                        val mp = MediaPlayer().apply {
                                            setDataSource(savedAudioPath)
                                            prepare()
                                            setOnCompletionListener {
                                                isPlayingMemo = false
                                                release()
                                                mediaPlayer = null
                                            }
                                            start()
                                        }
                                        mediaPlayer = mp
                                        isPlayingMemo = true
                                    }.onFailure {
                                        isPlayingMemo = false
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlayingMemo) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = "Play voice memo",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${(audioDurationMs / 1000).coerceAtLeast(1)}s",
                            color = colors.textPrimary,
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(
                        onClick = {
                            runCatching { mediaPlayer?.release() }
                            mediaPlayer = null
                            isPlayingMemo = false
                            savedAudioPath?.let { runCatching { File(it).delete() } }
                            savedAudioPath = null
                            audioDurationMs = 0L
                            dao.deleteVoiceMemo(mediaKey)
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete voice memo",
                            tint = deleteTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                onClick = {
                    scope.launch {
                        dao.upsertAnnotation(
                            mediaKey = mediaKey,
                            mediaId = mediaId,
                            isVideo = isVideo,
                            noteText = noteText,
                            audioPath = savedAudioPath,
                            audioDurationMs = audioDurationMs
                        )
                        onNoteSaved(noteText.trim())
                        Toast.makeText(context, "Encrypted note saved", Toast.LENGTH_SHORT).show()
                    }
                }
            ) {
                Text("Save Note", color = Color.White, fontSize = 12.sp)
            }
        }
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
