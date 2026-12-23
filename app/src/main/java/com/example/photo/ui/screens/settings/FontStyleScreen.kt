package com.example.photo.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppFont
import com.example.photo.ui.theme.AppFontManager
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * `Settings -> Appearance -> Font Style` screen with a live 4-level typography preview,
 * search bar, and System Default + 29 downloadable Google Fonts.
 */
@Composable
fun FontStyleScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    remember(context) { AppFontManager.ensureInitialized(context); true }

    val selectedFont by AppFontManager.selectedFontFlow.collectAsState()
    val previewFamily = remember(context, selectedFont) {
        AppFontManager.resolveFontFamily(context, selectedFont)
    }

    var searchQuery by remember { mutableStateOf("") }
    val filteredFonts = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) AppFont.entries
        else AppFont.entries.filter { it.displayName.lowercase().contains(q) }
    }

    val activePreset by com.example.photo.ui.theme.ThemePresetManager.presetFlow.collectAsState()
    val accentBlue = when {
        activePreset == com.example.photo.ui.theme.ThemePreset.EDITORIAL ->
            if (colors.isDark) Color(0xFFE09F7D) else Color(0xFFA04E2B)
        colors.isDark -> Color(0xFF38BDF8)
        else -> Color(0xFF0284C7)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = "Font Style",
            onBackClick = onBackClick
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = 8.dp,
                bottom = 36.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live 4-Level Typography Preview Card
            item(key = "font_preview_card") {
                val shape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.cardFill)
                        .border(1.dp, accentBlue.copy(alpha = 0.35f), shape)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LIVE PREVIEW",
                            color = accentBlue,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Surface(
                            shape = CircleShape,
                            color = accentBlue.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = selectedFont.displayName,
                                color = accentBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = "Glimpse Gallery",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = previewFamily,
                            color = colors.textPrimary
                        )
                    )
                    Text(
                        text = "Smart Collections",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = previewFamily,
                            color = colors.textPrimary
                        )
                    )
                    Text(
                        text = "29 items • Updated today",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = previewFamily,
                            color = accentBlue
                        )
                    )
                    Text(
                        text = "Your offline-first memories, organized privately on device.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = previewFamily,
                            color = colors.textSecondary
                        )
                    )
                }
            }

            // Search Bar
            item(key = "font_search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text("Search fonts...", color = colors.textSecondary, fontSize = 13.sp)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = accentBlue,
                        unfocusedBorderColor = colors.border,
                        cursorColor = accentBlue
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Font List
            items(filteredFonts, key = { it.name }) { font ->
                val isSelected = font == selectedFont
                val itemFamily = remember(context, font) {
                    AppFontManager.resolveFontFamily(context, font)
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) accentBlue.copy(alpha = if (colors.isDark) 0.14f else 0.08f) else colors.cardFill,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) accentBlue else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { AppFontManager.selectFont(context, font) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = font.displayName,
                                fontFamily = itemFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (font == AppFont.SYSTEM_DEFAULT) {
                                    "Built-in device font"
                                } else {
                                    "Google Font • Downloadable"
                                },
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) accentBlue else Color.Transparent)
                                .border(
                                    width = if (isSelected) 0.dp else 1.5.dp,
                                    color = if (isSelected) Color.Transparent else colors.border,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
