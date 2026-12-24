package com.example.photo.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Public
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.R
import com.example.photo.engine.extensions.ExtensionItem
import com.example.photo.engine.extensions.ExtensionManager
import com.example.photo.engine.extensions.ExtensionPackManager
import com.example.photo.engine.extensions.ImagePluginHost
import com.example.photo.engine.extensions.ImagePluginInfo
import com.example.photo.engine.extensions.InstalledExtensionPack
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val uriHandler = LocalUriHandler.current
    val colors = LocalAppColors.current
    val manager = remember(context) { ExtensionManager.getInstance(context) }
    val packManager = remember(context) { ExtensionPackManager.getInstance(context) }
    val scope = rememberCoroutineScope()
    val allExtensions by manager.extensions.collectAsState()
    val installedPacks by packManager.packs.collectAsState()
    val companionPlugins = remember(context) { ImagePluginHost.getInstalledImagePlugins(context) }

    val bundledCatalog = remember {
        listOf(
            BundledPluginEntry(
                id = "com.glimpse.video.title.tvmaze",
                name = "Clean Video Title (TVMaze)",
                version = "1.0.0",
                type = "VIDEO_TITLE",
                badgeNote = "614 Bytes",
                requiresInternet = true,
                description = "Cleans messy local filenames (like S01E01, 1080p, HEVC tags) and fetches official show titles from TVMaze, caching them locally.",
                assetPath = "extensions/video_title_tvmaze.videoexclusive",
                previewResId = R.drawable.plugin_preview_title
            ),
            BundledPluginEntry(
                id = "com.glimpse.video.episodes.local",
                name = "Local Seasons & Episodes",
                version = "1.0.0",
                type = "VIDEO_EPISODES",
                badgeNote = "100% Offline",
                requiresInternet = false,
                description = "Groups only the videos stored on your phone into Season tabs and Episode lists with local thumbnails — empty seasons stay hidden.",
                assetPath = "extensions/video_episodes_local.videoexclusive",
                previewResId = R.drawable.plugin_preview_episode
            )
        )
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=All, 1=Installed, 2=Available
    var storageBytes by remember(allExtensions, installedPacks) {
        mutableLongStateOf(manager.totalStorageBytes())
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    packManager.importExtension(uri)
                }
                result.onSuccess { pack ->
                    storageBytes = manager.totalStorageBytes()
                    Toast.makeText(
                        context,
                        "Imported ${pack.manifest.name} (v${pack.manifest.version})",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Failed to import extension pack",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val tabs = listOf("All", "Installed", "Available")
    val q = searchQuery.trim().lowercase()
    val filteredPacks = remember(installedPacks, selectedTab, q) {
        installedPacks.filter { pack ->
            val matchesTab = selectedTab != 2 // Imported packs appear in All & Installed
            val matchesQuery = q.isEmpty() ||
                pack.manifest.name.lowercase().contains(q) ||
                pack.manifest.type.lowercase().contains(q) ||
                pack.manifest.author.lowercase().contains(q) ||
                pack.manifest.id.lowercase().contains(q)
            matchesTab && matchesQuery
        }
    }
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

                // Import Extension Pack action button
                item(key = "ext_import_pack_row") {
                    Button(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Import Extension (.videoexclusive / .imgexclusive)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (filteredPacks.isNotEmpty()) {
                    item(key = "ext_packs_header") {
                        Text(
                            text = "Installed Packs (.videoexclusive / .imgexclusive)",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                        )
                    }
                    items(filteredPacks, key = { "pack_${it.id}" }) { pack ->
                        InstalledExtensionPackCard(
                            pack = pack,
                            onToggleEnabled = { enabled ->
                                packManager.setExtensionEnabled(pack.id, enabled)
                            },
                            onUninstallClick = {
                                packManager.uninstallExtension(pack.id)
                                storageBytes = manager.totalStorageBytes()
                                Toast.makeText(
                                    context,
                                    "Uninstalled ${pack.manifest.name}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }

                if (filtered.isEmpty() && filteredPacks.isEmpty()) {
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
                                onClick = { importLauncher.launch(arrayOf("*/*")) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text(
                                    text = "Install from file (.videoexclusive / .imgexclusive)",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                } else if (filtered.isNotEmpty()) {
                    items(filtered, key = { it.id }) { item ->
                        ExtensionCard(
                            item = item,
                            onInstallClick = { manager.install(item.id) },
                            onToggleEnabled = { enabled -> manager.toggleEnabled(item.id, enabled) },
                            onRemoveClick = { manager.uninstall(item.id) }
                        )
                    }
                }

                // Companion Image Plugins (Apps discovered via com.glimpse.action.IMAGE_PLUGIN)
                val installedPackIds = installedPacks.map { it.id }.toSet()
                val availableBundled = bundledCatalog.filter { entry ->
                    val matchesTab = selectedTab != 1 // Show in All & Available
                    val matchesSearch = q.isEmpty() ||
                        entry.name.lowercase().contains(q) ||
                        entry.type.lowercase().contains(q) ||
                        entry.description.lowercase().contains(q)
                    entry.id !in installedPackIds && matchesTab && matchesSearch
                }
                if (availableBundled.isNotEmpty()) {
                    item(key = "ext_bundled_header") {
                        Text(
                            text = "Available Official Extensions",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                        )
                    }
                    items(availableBundled, key = { "bundled_${it.id}" }) { entry ->
                        BundledExtensionPreviewCard(
                            entry = entry,
                            onInstallClick = {
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        packManager.importExtensionFromAsset(entry.assetPath)
                                    }
                                    result.onSuccess { pack ->
                                        storageBytes = manager.totalStorageBytes()
                                        Toast.makeText(
                                            context,
                                            "Installed ${pack.manifest.name}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Failed to install extension",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }

                item(key = "ext_companion_header") {
                    Text(
                        text = "Companion Image Plugins (Apps)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = colors.textSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                    )
                }

                if (companionPlugins.isEmpty()) {
                    item(key = "ext_companion_empty") {
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(colors.cardFillBrush)
                                .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "No companion image plugin apps installed. Apps supporting Glimpse Image Plugins appear here and in the Photo Viewer More menu automatically.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    lineHeight = 17.sp
                                )
                            )
                        }
                    }
                } else {
                    items(
                        companionPlugins,
                        key = { "companion_${it.packageName}_${it.activityName}" }
                    ) { plugin ->
                        CompanionImagePluginCard(plugin = plugin)
                    }
                }

                // Direct Website Link Card
                item(key = "ext_explore_online") {
                    val shape = RoundedCornerShape(16.dp)
                    val openCd = stringResource(R.string.extensions_explore_online_cd)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(colors.cardFillBrush)
                            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
                            .clickable {
                                runCatching {
                                    uriHandler.openUri("https://glimpse.sudeshcreation.shop/extensions/")
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.extensions_explore_online_title),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.extensions_explore_online_subtitle),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = colors.textSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = openCd,
                            tint = colors.textSecondary.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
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

@Composable
private fun InstalledExtensionPackCard(
    pack: InstalledExtensionPack,
    onToggleEnabled: (Boolean) -> Unit,
    onUninstallClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    val manifest = pack.manifest
    val statusTint = if (pack.isEnabled) Color(0xFF22C55E) else colors.textSecondary
    val metaLine = buildString {
        append("v${manifest.version}")
        if (manifest.author.isNotBlank()) append(" • ${manifest.author}")
        append(" • ${ExtensionManager.formatBytes(pack.sizeBytes)}")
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
                    text = manifest.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLine,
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
                    text = manifest.type,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = statusTint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        if (manifest.requiresInternet) {
            val internetTint = Color(0xFFF59E0B)
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(internetTint.copy(alpha = 0.12f))
                    .border(1.dp, internetTint.copy(alpha = 0.30f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = internetTint,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Uses Internet when enabled",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = internetTint,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onUninstallClick,
                shape = CircleShape,
                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Delete", color = Color(0xFFEF4444), fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = pack.isEnabled,
                onCheckedChange = onToggleEnabled
            )
        }
    }
}

@Composable
private fun CompanionImagePluginCard(plugin: ImagePluginInfo) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    val iconBitmap = remember(plugin.packageName, plugin.activityName) {
        runCatching { plugin.icon?.toBitmap(width = 96, height = 96)?.asImageBitmap() }.getOrNull()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = plugin.label,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = plugin.label,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = plugin.packageName,
                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF38BDF8).copy(alpha = 0.14f))
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), CircleShape)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text(
                text = "IMAGE_PLUGIN",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color(0xFF38BDF8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

private data class BundledPluginEntry(
    val id: String,
    val name: String,
    val version: String,
    val type: String,
    val badgeNote: String,
    val requiresInternet: Boolean,
    val description: String,
    val assetPath: String,
    val previewResId: Int
)

@Composable
private fun BundledExtensionPreviewCard(
    entry: BundledPluginEntry,
    onInstallClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    val accentTint = if (entry.requiresInternet) Color(0xFFF59E0B) else Color(0xFF22C55E)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(BorderStroke(1.dp, colors.cardBorderBrush), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(id = entry.previewResId),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "v${entry.version} • ${entry.badgeNote}",
                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accentTint.copy(alpha = 0.14f))
                    .border(1.dp, accentTint.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = entry.type,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = accentTint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        Text(
            text = entry.description,
            style = MaterialTheme.typography.bodySmall.copy(
                color = colors.textSecondary,
                lineHeight = 17.sp
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (entry.requiresInternet) "Uses Internet when enabled" else "100% Offline",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = accentTint,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            )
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
        }
    }
}
