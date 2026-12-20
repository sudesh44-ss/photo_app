package com.example.photo.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.ai.FaceModelDiagnosticStatus
import com.example.photo.engine.db.dao.FaceClusterSimilarityDiagnostics
import com.example.photo.engine.development.AiModelSpec
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.development.EngineAdditionSpec
import com.example.photo.engine.development.ExtractionPipelineSpec
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import java.util.Locale

/**
 * Extensible Developer Architecture Hub showing on-device AI models,
 * image intelligence extraction pipelines, and future engine additions.
 */
@Composable
fun DevelopmentScreen(
    onBackClick: () -> Unit,
    onHideDevelopmentOptions: () -> Unit,
    onReplaySplashClick: () -> Unit = {},
    isScanningFaces: Boolean = false,
    onLoadFaceDiagnostics: (suspend () -> Pair<FaceClusterSimilarityDiagnostics, FaceModelDiagnosticStatus>)? = null,
    onCleanRebuildFaceClusters: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = LocalAppColors.current
    val isDarkSurface = colors.textPrimary.luminance() > 0.5f
    val emeraldAccent = if (isDarkSurface) Color(0xFF34D399) else Color(0xFF16A34A)
    val blueAccent = if (isDarkSurface) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val warnAmber = if (isDarkSurface) Color(0xFFFBBF24) else Color(0xFFD97706)

    var overflowExpanded by remember { mutableStateOf(false) }
    var faceDiag by remember { mutableStateOf<FaceClusterSimilarityDiagnostics?>(null) }
    var faceModelStatus by remember { mutableStateOf<FaceModelDiagnosticStatus?>(null) }

    LaunchedEffect(isScanningFaces, onLoadFaceDiagnostics) {
        if (onLoadFaceDiagnostics != null) {
            runCatching { onLoadFaceDiagnostics() }.onSuccess { (cd, md) ->
                faceDiag = cd
                faceModelStatus = md
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Development",
            onBackClick = onBackClick,
            actions = {
                Box {
                    IconButton(onClick = { overflowExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Development options menu",
                            tint = colors.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        containerColor = if (isDarkSurface) Color(0xFF181C24) else Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text("Copy Architecture Spec", color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = colors.textPrimary
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                clipboard.setText(AnnotatedString(DevelopmentRegistry.exportTechnicalSpec()))
                                Toast.makeText(context, "Technical spec copied", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Hide Development Options", color = Color(0xFFEF4444)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.VisibilityOff,
                                    contentDescription = null,
                                    tint = Color(0xFFEF4444)
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                Toast.makeText(context, "Development option hidden", Toast.LENGTH_SHORT).show()
                                onHideDevelopmentOptions()
                            }
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.bottomScrollPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "dev_header_summary") {
                val shape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.cardFillBrush)
                        .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
                        .padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(emeraldAccent.copy(alpha = 0.14f))
                                .border(1.dp, emeraldAccent.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Code,
                                contentDescription = null,
                                tint = emeraldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Build ${DevelopmentRegistry.ENGINE_BUILD_NUMBER}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            )
                            Text(
                                text = "On-Device Intelligence Architecture",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DevSummaryBadge(
                            label = "${DevelopmentRegistry.aiModels.size} AI Models",
                            accent = emeraldAccent
                        )
                        DevSummaryBadge(
                            label = "${DevelopmentRegistry.extractionPipelines.size} Pipelines",
                            accent = blueAccent
                        )
                        DevSummaryBadge(
                            label = "100% Offline",
                            accent = emeraldAccent
                        )
                    }

                    Button(
                        onClick = onReplaySplashClick,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Replay Splash Animation",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (faceDiag != null || faceModelStatus != null) {
                item(key = "dev_face_biometric_diagnostics") {
                    val shape = RoundedCornerShape(AppRadii.cardLarge)
                    val diag = faceDiag ?: FaceClusterSimilarityDiagnostics()
                    val model = faceModelStatus
                    val warnCollapse = diag.hasCollapseWarning || (model?.collapseWarning == true)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(colors.cardFillBrush)
                            .border(
                                BorderStroke(
                                    1.dp,
                                    if (warnCollapse) warnAmber.copy(alpha = 0.55f) else colors.border
                                ),
                                shape
                            )
                            .padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Face,
                                contentDescription = null,
                                tint = if (warnCollapse) warnAmber else blueAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Face Biometric & Clustering Diagnostics",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            )
                        }
                        if (model != null) {
                            Text(
                                text = "${model.modelPath} • Shape ${model.inputShape} (${model.inputDataType}, ${if (model.isChannelsFirstNchw) "NCHW" else "NHWC"}) -> ${model.outputDim}D • Synthetic cos=${String.format(Locale.US, "%.2f", model.syntheticCosine)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DevSummaryBadge(
                                label = "Intra Avg: ${String.format(Locale.US, "%.2f", diag.avgIntraClusterSimilarity)}",
                                accent = emeraldAccent
                            )
                            DevSummaryBadge(
                                label = "Inter Avg: ${String.format(Locale.US, "%.2f", diag.avgInterClusterSimilarity)}",
                                accent = if (diag.hasCollapseWarning) warnAmber else blueAccent
                            )
                            DevSummaryBadge(
                                label = "${diag.clusterCount} People",
                                accent = colors.textSecondary
                            )
                        }
                        if (warnCollapse) {
                            Text(
                                text = "Warning: Inter-cluster similarity exceeds 0.45 or embedding variance collapsed. Run Clean Rebuild to re-extract 5-point 112x112 embeddings.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = warnAmber,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onCleanRebuildFaceClusters()
                                Toast.makeText(context, "Rebuilding face clusters with 5-point Complete-Linkage...", Toast.LENGTH_SHORT).show()
                            },
                            enabled = !isScanningFaces,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, blueAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = blueAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isScanningFaces) "Rebuilding Face Clusters..." else "Clean Rebuild Face Clusters",
                                color = blueAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item(key = "section_ai_models_header") {
                Spacer(modifier = Modifier.height(4.dp))
                DevSectionHeader(
                    title = "1. On-Device AI Models & Runtimes",
                    subtitle = "AI models & validators bundled locally inside Glimpse"
                )
            }

            items(DevelopmentRegistry.aiModels, key = { "model_${it.id}" }) { model ->
                AiModelSpecCard(model = model, accent = emeraldAccent)
            }

            item(key = "section_pipelines_header") {
                Spacer(modifier = Modifier.height(6.dp))
                DevSectionHeader(
                    title = "2. How Image Intelligence & Extraction Works",
                    subtitle = "Step-by-step on-device feature extraction flow"
                )
            }

            items(DevelopmentRegistry.extractionPipelines, key = { "pipe_${it.id}" }) { pipeline ->
                ExtractionPipelineCard(pipeline = pipeline, accent = blueAccent)
            }

            item(key = "section_additions_header") {
                Spacer(modifier = Modifier.height(6.dp))
                DevSectionHeader(
                    title = "3. Recent Engine Additions",
                    subtitle = "Extensible module log powered by DevelopmentRegistry"
                )
            }

            items(DevelopmentRegistry.recentAdditions, key = { "add_${it.title}" }) { addition ->
                EngineAdditionCard(addition = addition, accent = emeraldAccent)
            }
        }
    }
}

@Composable
private fun DevSummaryBadge(
    label: String,
    accent: Color
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.30f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun DevSectionHeader(
    title: String,
    subtitle: String
) {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                color = colors.textSecondary
            )
        )
    }
}

@Composable
private fun AiModelSpecCard(
    model: AiModelSpec,
    accent: Color
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.13f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = model.runtimeTag,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    ),
                    maxLines = 1
                )
            }
        }
        Text(
            text = model.summary,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = colors.textPrimary
            )
        )
        Text(
            text = model.technicalRole,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = colors.textSecondary
            )
        )
    }
}

@Composable
private fun ExtractionPipelineCard(
    pipeline: ExtractionPipelineSpec,
    accent: Color
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = pipeline.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.10f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = pipeline.pipelineChain,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                    color = accent
                )
            )
        }
        Text(
            text = pipeline.explanation,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 17.5.sp,
                color = colors.textSecondary
            )
        )
    }
}

@Composable
private fun EngineAdditionCard(
    addition: EngineAdditionSpec,
    accent: Color
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = addition.version,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                ),
                maxLines = 1
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = addition.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
            Text(
                text = addition.summary,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = colors.textSecondary
                )
            )
        }
    }
}
