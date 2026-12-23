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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.photo.ui.theme.AppLanguageManager
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LanguageTab
import com.example.photo.ui.theme.LocalAppColors

/**
 * `Settings -> Appearance -> Language` screen with 3 segmented pill tabs
 * (`All` | `India` | `Global`), rounded pill search bar, and live per-app locale switching.
 */
@Composable
fun LanguageScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    remember(context) { AppLanguageManager.ensureInitialized(context); true }

    val selectedLanguage by AppLanguageManager.selectedLanguageFlow.collectAsState()
    var activeTab by rememberSaveable { mutableStateOf(LanguageTab.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val filteredLanguages = remember(activeTab, searchQuery) {
        AppLanguageManager.filterLanguages(activeTab, searchQuery)
    }

    val activePreset by com.example.photo.ui.theme.ThemePresetManager.presetFlow.collectAsState()
    val accentColor = when {
        activePreset == com.example.photo.ui.theme.ThemePreset.EDITORIAL ->
            if (colors.isDark) Color(0xFFE09F7D) else Color(0xFFA04E2B)
        colors.isDark -> Color(0xFF38BDF8)
        else -> Color(0xFF0284C7)
    }
    val trackFill = colors.surfaceElevated
    val activePillFill = colors.primaryButtonFill
    val activePillText = colors.primaryButtonContent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = androidx.compose.ui.res.stringResource(com.example.photo.R.string.language_title),
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 3-Tab Segmented Pill Bar (`All` | `India` | `Global`)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(trackFill)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(50))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LanguageTab.entries.forEach { tab ->
                    val isSelected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) activePillFill else Color.Transparent)
                            .clickable { activeTab = tab }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val tabLabel = when (tab) {
                            LanguageTab.ALL -> androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_tab_all)
                            LanguageTab.INDIA -> androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_tab_india)
                            LanguageTab.GLOBAL -> androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_tab_global)
                        }
                        Text(
                            text = tabLabel,
                            color = if (isSelected) activePillText else colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            // Rounded Pill Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_search_hint),
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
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
                                contentDescription = androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_clear_search),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = colors.border,
                    cursorColor = accentColor
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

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
            if (filteredLanguages.isEmpty()) {
                item(key = "lang_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_no_match, searchQuery),
                            color = colors.textSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }
            } else {
                items(filteredLanguages, key = { it.code }) { language ->
                    val isSelected = language.code == selectedLanguage.code
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            accentColor.copy(alpha = if (colors.isDark) 0.14f else 0.08f)
                        } else {
                            colors.cardFill
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accentColor else colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { AppLanguageManager.selectLanguage(context, language) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (language.code == AppLanguageManager.SYSTEM_CODE) {
                                            androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_system_default)
                                        } else language.englishName,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    if (language.isRtl) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = colors.surfaceElevated,
                                            border = BorderStroke(1.dp, colors.borderSubtle)
                                        ) {
                                            Text(
                                                text = "RTL",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (language.code == AppLanguageManager.SYSTEM_CODE) {
                                        androidx.compose.ui.res.stringResource(com.example.photo.R.string.lang_follow_device)
                                    } else language.nativeName,
                                    fontSize = 12.5.sp,
                                    color = colors.textSecondary
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) accentColor else Color.Transparent)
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
}
