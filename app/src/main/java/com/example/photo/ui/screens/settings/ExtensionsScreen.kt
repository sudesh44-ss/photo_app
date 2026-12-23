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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.extensions.ExtensionItem
import com.example.photo.engine.extensions.ExtensionManager
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * Pure, generic **Extensions & Plugins** management screen inside Glimpse Settings.
 * Supports searching, filtering (`All` / `Installed` / `Available`), enabling/disabling,
 * installing/removing, and managing storage under `filesDir/extensions/`.
 */
@Composable
fun ExtensionsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val manager = remember(context) { ExtensionManager.getInstance(context) }
    val allExtensions by manager.extensions.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=All, 1=Installed, 2=Available
    var storageBytes by remember(allExtensions) { mutableLongStateOf(manager.totalStorageBytes()) }

    val tabs = listOf("All", "Installed", "Available")
    val q = searchQuery.trim().lowercase()
    val filtered = remember(allExtensions, selectedTab, q) {
        allExtensions.filter { item ->
            val matchesTab = when (selectedTab) {
                1 -> item.isInstalled
                2 -> !item.isInstalled
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.category.lowercase().contains(q) ||
                item.description.lowercase().contains(q)
            matchesTab && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Extensions",
            onBackClick = onBackClick
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.bottomScrollPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                // Pill-shaped search bar
                item(key = "ext_search_bar") {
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
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search extensions by name or category...",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        color = colors.textSecondary.copy(alpha = 0.7f)
                                    ),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    color = colors.textPrimary
                                ),
                                cursorBrush = SolidColor(colors.textPrimary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                }

                // Segmented Filter Tabs: All | Installed | Available
                item(key = "ext_filter_tabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tabs.forEachIndexed { index, label ->
                            val isSelected = selectedTab == index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.primaryButtonFill else Color.Transparent)
                                    .clickable { selectedTab = index },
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

                if (filtered.isEmpty()) {
                    item(key = "ext_empty_state") {
                        val shape = RoundedCornerShape(AppRadii.cardLarge)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(colors.cardFillBrush)
                                .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceElevated)
                                    .border(1.dp, colors.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = when {
                                    q.isNotEmpty() -> "No matching extensions found"
                                    selectedTab == 1 -> "No extensions installed yet"
                                    else -> "No extensions available yet"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Optional add-ons & plugins stay decoupled so the core Glimpse app stays fast and lightweight.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    lineHeight = 18.sp
                                ),
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = {
                                    Toast.makeText(
                                        context,
                                        "Plugin file picker (.zip / .json) ready for future add-ons",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text(
                                    text = "Install from file (.zip / .json)",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        ExtensionCard(
                            item = item,
                            onInstallClick = { manager.install(item.id) },
                            onToggleEnabled = { enabled -> manager.toggleEnabled(item.id, enabled) },
                            onRemoveClick = { manager.uninstall(item.id) }
                        )
                    }
                }

                // Storage Summary Footer
                item(key = "ext_storage_footer") {
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(colors.cardFillBrush)
                            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Extensions Storage",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp
                                )
                            )
                            Text(
                                text = "Used: ${ExtensionManager.formatBytes(storageBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val freed = manager.clearUnusedStorage()
                                storageBytes = manager.totalStorageBytes()
                                Toast.makeText(
                                    context,
                                    if (freed > 0L) "Cleared ${ExtensionManager.formatBytes(freed)}" else "Nothing unused to clear",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Text(
                                text = "Clear Unused",
                                color = colors.textPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionCard(
    item: ExtensionItem,
    onInstallClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onRemoveClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    val (statusLabel, statusTint) = when {
        item.isInstalled && item.isEnabled -> "Installed" to Color(0xFF22C55E)
        item.isInstalled -> "Disabled" to colors.textSecondary
        else -> "Available" to Color(0xFF38BDF8)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(statusTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = statusTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "v${item.version} • ${ExtensionManager.formatBytes(item.sizeBytes)} • ${item.category}",
                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(statusTint.copy(alpha = 0.14f))
                    .border(1.dp, statusTint.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = statusTint,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
        if (item.description.isNotBlank()) {
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary,
                    lineHeight = 18.sp
                )
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!item.isInstalled) {
                Button(
                    onClick = onInstallClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text("Install", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                OutlinedButton(
                    onClick = onRemoveClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f))
                ) {
                    Text("Remove", color = Color(0xFFEF4444), fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = item.isEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }
        }
    }
}
