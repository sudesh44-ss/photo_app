package com.example.photo.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.photo.ui.components.GlassToggle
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
    advanceFeaturesEnabled: Boolean = false,
    onAdvanceFeaturesToggle: (Boolean) -> Unit = {},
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

        var selectedDevTab by rememberSaveable { mutableIntStateOf(0) }
        var devSearchQuery by rememberSaveable { mutableStateOf("") }
        val devQuery = devSearchQuery.trim().lowercase()
        val filteredModels = remember(devQuery) {
            if (devQuery.isEmpty()) DevelopmentRegistry.aiModels
            else DevelopmentRegistry.aiModels.filter {
                it.name.lowercase().contains(devQuery) ||
                    it.runtimeTag.lowercase().contains(devQuery) ||
                    it.summary.lowercase().contains(devQuery) ||
                    it.technicalRole.lowercase().contains(devQuery)
            }
        }
        val filteredPipelines = remember(devQuery) {
            if (devQuery.isEmpty()) DevelopmentRegistry.extractionPipelines
            else DevelopmentRegistry.extractionPipelines.filter {
                it.title.lowercase().contains(devQuery) ||
                    it.pipelineChain.lowercase().contains(devQuery) ||
                    it.explanation.lowercase().contains(devQuery)
            }
        }
        val filteredAdditions = remember(devQuery) {
            if (devQuery.isEmpty()) DevelopmentRegistry.recentAdditions
            else DevelopmentRegistry.recentAdditions.filter {
                it.version.lowercase().contains(devQuery) ||
                    it.title.lowercase().contains(devQuery) ||
                    it.summary.lowercase().contains(devQuery)
            }
        }
        val devTabs = listOf(
            "Models (${filteredModels.size})",
            "Pipelines (${filteredPipelines.size})",
            "Updates (${filteredAdditions.size})"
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

            // Future-ready experimental features flag (no functional side effects yet)
            item(key = "dev_advance_features_toggle") {
                val shape = RoundedCornerShape(AppRadii.cardLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.cardFillBrush)
                        .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
                        .clickable { onAdvanceFeaturesToggle(!advanceFeaturesEnabled) }
                        .padding(horizontal = AppSpacing.lg, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(blueAccent.copy(alpha = 0.14f))
                            .border(1.dp, blueAccent.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = blueAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Advance Features",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "Enable upcoming experimental features (no effect yet)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            ),
                            maxLines = 2
                        )
                    }
                    GlassToggle(
                        checked = advanceFeaturesEnabled,
                        onCheckedChange = onAdvanceFeaturesToggle
                    )
                }
            }

            // Sticky 3-Tab Segmented Switcher: Models | Pipelines | Updates
            item(key = "dev_segmented_tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    devTabs.forEachIndexed { index, label ->
                        val isSelected = selectedDevTab == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) colors.primaryButtonFill
                                    else Color.Transparent
                                )
                                .clickable { selectedDevTab = index },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) colors.primaryButtonContent else colors.textSecondary
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            item(key = "dev_search_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (devSearchQuery.isEmpty()) {
                            Text(
                                text = "Search models, pipelines, or updates...",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    color = colors.textSecondary.copy(alpha = 0.7f)
                                ),
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = devSearchQuery,
                            onValueChange = { devSearchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                color = colors.textPrimary
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.textPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (devSearchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .clickable { devSearchQuery = "" }
                        )
                    }
                }
            }

            when (selectedDevTab) {
                0 -> {
                    item(key = "section_ai_models_header") {
                        DevSectionHeader(
                            title = "On-Device AI Models & Runtimes",
                            subtitle = "Tap any card to expand technical specs"
                        )
                    }
                    if (filteredModels.isEmpty()) {
                        item(key = "empty_models") {
                            Text(
                                text = "No matching items found",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                                modifier = Modifier.padding(vertical = 24.dp, horizontal = 4.dp)
                            )
                        }
                    } else {
                        items(filteredModels, key = { "model_${it.id}" }) { model ->
                            AiModelSpecCard(model = model, accent = emeraldAccent)
                        }
                    }
                }
                1 -> {
                    item(key = "section_pipelines_header") {
                        DevSectionHeader(
                            title = "How Image Intelligence & Extraction Works",
                            subtitle = "Tap any card to inspect the full pipeline chain"
                        )
                    }
                    if (filteredPipelines.isEmpty()) {
                        item(key = "empty_pipelines") {
                            Text(
                                text = "No matching items found",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                                modifier = Modifier.padding(vertical = 24.dp, horizontal = 4.dp)
                            )
                        }
                    } else {
                        items(filteredPipelines, key = { "pipe_${it.id}" }) { pipeline ->
                            ExtractionPipelineCard(pipeline = pipeline, accent = blueAccent)
                        }
                    }
                }
                else -> {
                    item(key = "section_additions_header") {
                        DevSectionHeader(
                            title = "Recent Engine Additions",
                            subtitle = "Extensible module log powered by DevelopmentRegistry"
                        )
                    }
                    if (filteredAdditions.isEmpty()) {
                        item(key = "empty_additions") {
                            Text(
                                text = "No matching items found",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                                modifier = Modifier.padding(vertical = 24.dp, horizontal = 4.dp)
                            )
                        }
                    } else {
                        items(filteredAdditions, key = { "add_${it.title}" }) { addition ->
                            EngineAdditionCard(addition = addition, accent = emeraldAccent)
                        }
                    }
                }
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
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "model_chevron"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.85f))
            .clickable { expanded = !expanded }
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
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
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
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }
        Text(
            text = model.summary,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = colors.textSecondary
            ),
            maxLines = if (expanded) Int.MAX_VALUE else 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            Text(
                text = model.technicalRole,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 16.5.sp,
                    color = colors.textSecondary
                ),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun ExtractionPipelineCard(
    pipeline: ExtractionPipelineSpec,
    accent: Color
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "pipe_chevron"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.85f))
            .clickable { expanded = !expanded }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = pipeline.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }
        Text(
            text = pipeline.explanation,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 17.5.sp,
                color = colors.textSecondary
            ),
            maxLines = if (expanded) Int.MAX_VALUE else 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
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
        }
    }
}

@Composable
private fun EngineAdditionCard(
    addition: EngineAdditionSpec,
    accent: Color
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "add_chevron"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.85f))
            .clickable { expanded = !expanded }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            Text(
                text = addition.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            Text(
                text = addition.summary,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = colors.textSecondary
                ),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
