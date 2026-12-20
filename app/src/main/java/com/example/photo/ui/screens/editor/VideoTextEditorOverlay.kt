package com.example.photo.ui.screens.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.VideoEditorState
import com.example.photo.engine.editor.VideoFontStyle
import com.example.photo.engine.editor.VideoTextAlign
import com.example.photo.engine.editor.VideoTextBackdropMode
import com.example.photo.engine.editor.VideoTextOverlaySpec
import com.example.photo.ui.theme.LocalAppColors
import java.util.Locale
import kotlin.math.roundToInt

enum class TextEditorSubTab {
    KEYBOARD,
    TYPOGRAPHY,
    COLOR
}

internal fun VideoFontStyle.toComposeFontFamily(): FontFamily = when (androidFontFamilyName) {
    "serif" -> FontFamily.Serif
    "monospace" -> FontFamily.Monospace
    "cursive", "casual" -> FontFamily.Cursive
    else -> FontFamily.SansSerif
}

internal fun VideoFontStyle.toComposeTextStyle(): TextStyle = TextStyle(
    fontFamily = toComposeFontFamily(),
    fontWeight = FontWeight(weightValue.coerceIn(100, 900)),
    fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
    letterSpacing = letterSpacingSp.sp
)

/**
 * Interactive on-canvas video text box supporting drag, pinch-scale, two-finger rotation,
 * tap selection, and top-left Delete (trash) corner badge (100480.jpg & 100481.jpg).
 */
@Composable
fun InteractiveVideoTextBox(
    overlay: VideoTextOverlaySpec,
    boxWidthPx: Float,
    boxHeightPx: Float,
    isEditingTextTool: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTransform: (dxFrac: Float, dyFrac: Float, scaleDelta: Float, rotDelta: Float) -> Unit,
    onDelete: () -> Unit
) {
    val shownText = if (overlay.fontStyle.allCaps) {
        overlay.text.uppercase(Locale.ROOT)
    } else {
        overlay.text
    }.ifBlank { "Type something" }

    val textColor = Color(overlay.colorArgb)
    val baseStyle = overlay.fontStyle.toComposeTextStyle().copy(
        fontSize = 18.sp,
        textAlign = when (overlay.alignment) {
            VideoTextAlign.LEFT -> TextAlign.Start
            VideoTextAlign.CENTER -> TextAlign.Center
            VideoTextAlign.RIGHT -> TextAlign.End
        }
    )

    val bgColor = when (overlay.backdropMode) {
        VideoTextBackdropMode.FROSTED_PILL -> Color(0xB0101218)
        VideoTextBackdropMode.SOLID_PILL -> {
            if (textColor.luminance() < 0.45f) Color.White else Color(0xFF101218)
        }
        VideoTextBackdropMode.OUTLINE, VideoTextBackdropMode.NONE -> Color.Transparent
    }

    val centerX = (overlay.xFraction * boxWidthPx).roundToInt()
    val centerY = (overlay.yFraction * boxHeightPx).roundToInt()

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (centerX - 90).coerceIn(0, (boxWidthPx - 140).roundToInt().coerceAtLeast(0)),
                    y = (centerY - 30).coerceIn(0, (boxHeightPx - 64).roundToInt().coerceAtLeast(0))
                )
            }
            .graphicsLayer {
                scaleX = overlay.scale
                scaleY = overlay.scale
                rotationZ = overlay.rotationDegrees
            }
            .pointerInput(overlay.id, boxWidthPx, boxHeightPx) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    onTransform(
                        pan.x / boxWidthPx.coerceAtLeast(1f),
                        pan.y / boxHeightPx.coerceAtLeast(1f),
                        zoom,
                        rotation
                    )
                }
            }
            .clickable { onSelect() }
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp, start = 8.dp)
                .then(
                    if (isEditingTextTool && isSelected) {
                        Modifier.border(
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                            RoundedCornerShape(12.dp)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (overlay.backdropMode == VideoTextBackdropMode.OUTLINE) {
                val strokeColor = if (textColor.luminance() < 0.25f) Color.White else Color.Black
                Text(
                    text = shownText,
                    style = baseStyle.copy(
                        color = strokeColor,
                        drawStyle = Stroke(width = 5f, join = StrokeJoin.Round)
                    )
                )
            }
            Text(
                text = shownText,
                style = baseStyle.copy(
                    color = if (overlay.text.isBlank()) textColor.copy(alpha = 0.55f) else textColor
                )
            )
        }

        // Circular Delete badge anchored at top-left corner when selected in Text mode (100481.jpg)
        if (isEditingTextTool && isSelected) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.TopStart)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                    .border(1.5.dp, Color.White, CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete text overlay",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * 3-Tab Bottom Text Editor Bar (100478.jpg – 100484.jpg):
 * - Tab 1: Keyboard Input ("Type something")
 * - Tab 2: Circular Alignment Toggle + 17 Preview Typography Font Pills
 * - Tab 3: Color Swatches + Backdrop Mode Toggle
 * Flanked by circular Cancel (X) & Commit (Check) buttons with centered 3-icon switcher.
 */
@Composable
fun VideoTextEditorBottomBar(
    activeTab: TextEditorSubTab,
    onSelectTab: (TextEditorSubTab) -> Unit,
    activeOverlay: VideoTextOverlaySpec,
    overlayCount: Int,
    accentColor: Color,
    onTextChange: (String) -> Unit,
    onCycleAlignment: () -> Unit,
    onSelectFontStyle: (VideoFontStyle) -> Unit,
    onSelectColor: (Long) -> Unit,
    onCycleBackdrop: () -> Unit,
    onAddNewOverlay: () -> Unit,
    onCancel: () -> Unit,
    onCommit: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (activeTab) {
            TextEditorSubTab.KEYBOARD -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = activeOverlay.text,
                        onValueChange = onTextChange,
                        placeholder = { Text("Type something", fontSize = 13.5.sp) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (overlayCount > 0 && activeOverlay.text.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f))
                                .border(1.dp, accentColor, CircleShape)
                                .clickable(onClick = onAddNewOverlay),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add another text box",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            TextEditorSubTab.TYPOGRAPHY -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Circular Text Alignment Toggle (100480.jpg)
                    val alignIcon = when (activeOverlay.alignment) {
                        VideoTextAlign.CENTER -> Icons.Rounded.FormatAlignCenter
                        VideoTextAlign.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                        VideoTextAlign.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable(onClick = onCycleAlignment),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = alignIcon,
                            contentDescription = "Cycle text alignment",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // 17 Distinct Typography Font Pills styled in their own preview typeface (100479.jpg - 100483.jpg)
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(VideoFontStyle.entries, key = { it.name }) { font ->
                            val selected = font == activeOverlay.fontStyle
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) accentColor.copy(alpha = 0.18f) else colors.cardFill)
                                    .border(1.dp, if (selected) accentColor else colors.border, RoundedCornerShape(14.dp))
                                    .clickable { onSelectFontStyle(font) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = font.label,
                                    style = font.toComposeTextStyle().copy(
                                        fontSize = 13.5.sp,
                                        color = if (selected) accentColor else colors.textPrimary
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            TextEditorSubTab.COLOR -> {
                val haptic = LocalHapticFeedback.current
                val badgeBg = when (activeOverlay.backdropMode) {
                    VideoTextBackdropMode.NONE -> Color.Transparent
                    VideoTextBackdropMode.SOLID_PILL -> colors.textPrimary
                    VideoTextBackdropMode.FROSTED_PILL -> colors.textPrimary.copy(alpha = 0.22f)
                    VideoTextBackdropMode.OUTLINE -> Color.Transparent
                }
                val badgeTextColor = when (activeOverlay.backdropMode) {
                    VideoTextBackdropMode.SOLID_PILL -> colors.background
                    VideoTextBackdropMode.OUTLINE -> accentColor
                    else -> colors.textPrimary
                }
                val badgeBorderColor = when (activeOverlay.backdropMode) {
                    VideoTextBackdropMode.OUTLINE -> accentColor
                    else -> colors.border
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Leading [A] circular backdrop toggle (100487.jpg)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(badgeBg)
                            .border(1.5.dp, badgeBorderColor, CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCycleBackdrop()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "A",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeTextColor
                            )
                        )
                    }

                    // Scrollable 36.dp circular Primary + Pastel swatches with 2.dp white selection ring (100487.jpg & 100488.jpg)
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(VideoEditorState.textColorSwatches, key = { it }) { swatchArgb ->
                            val isSelected = activeOverlay.colorArgb == swatchArgb
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) Color.White else colors.border,
                                        shape = CircleShape
                                    )
                                    .padding(if (isSelected) 3.dp else 1.dp)
                                    .clip(CircleShape)
                                    .background(Color(swatchArgb))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectColor(swatchArgb)
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Bottom Cancel (X) / 3-Icon Segmented Pill / Commit (Check) Row (100478.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel text edit", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextModeSegmentedIcon(
                    icon = Icons.Rounded.Keyboard,
                    selected = activeTab == TextEditorSubTab.KEYBOARD,
                    accent = accentColor,
                    contentDescription = "Keyboard input",
                    onClick = { onSelectTab(TextEditorSubTab.KEYBOARD) }
                )
                TextModeSegmentedIcon(
                    icon = Icons.Rounded.TextFields,
                    selected = activeTab == TextEditorSubTab.TYPOGRAPHY,
                    accent = accentColor,
                    contentDescription = "Fonts and alignment",
                    onClick = { onSelectTab(TextEditorSubTab.TYPOGRAPHY) }
                )
                TextModeSegmentedIcon(
                    icon = Icons.Rounded.Palette,
                    selected = activeTab == TextEditorSubTab.COLOR,
                    accent = accentColor,
                    contentDescription = "Colors and backdrop",
                    onClick = { onSelectTab(TextEditorSubTab.COLOR) }
                )
            }

            IconButton(
                onClick = onCommit,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Commit text", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun TextModeSegmentedIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .size(width = 46.dp, height = 34.dp)
            .clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) Color.White else colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}
