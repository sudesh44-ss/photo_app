package com.example.photo.ui.screens.organizer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel

/**
 * Full-screen Frosted Liquid Glass `Delete Queue` confirmation screen (`101411.jpg`):
 * - Top Header: `←`, `Delete Queue (N)`, top-right Settings icon
 * - Explanatory notice with clickable **`Recycle Bin`** navigation link
 * - 3-column selectable thumbnail grid (all items checked red by default so users can spare items)
 * - Dual bottom pill bar: **`Remove from Delete Queue`** | **`Confirm Delete`** (Android Trash prompt -> Recycle Bin)
 */
@Composable
fun SwipeDeleteQueueScreen(
    queuedItems: List<ScreenshotItem>,
    onDismiss: () -> Unit,
    onRemoveFromQueue: (Set<Long>) -> Unit,
    onConfirmDelete: (Set<Long>) -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    // All queued items start selected by default so users can uncheck any photo they want to spare
    var selectedIds by remember(queuedItems.map { it.id }) {
        mutableStateOf(queuedItems.map { it.id }.toSet())
    }

    BackHandler { onDismiss() }

    val bgColor = if (colors.isAmoled) Color(0xFF000000) else colors.background
    val cardFill = if (isDark) Color(0xE014161D) else Color(0xFFFFFFFF)
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    val crimsonRed = Color(0xFFEF4444)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header: ← Back | Delete Queue (N) | Settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cardFill)
                    .border(1.dp, cardBorder, CircleShape)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = "Delete Queue (${queuedItems.size})",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cardFill)
                    .border(1.dp, cardBorder, CircleShape)
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Settings,
                    contentDescription = "Settings",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // Info Banner with clickable Recycle Bin link
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(cardFill)
                .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                .clickable { onOpenRecycleBin() }
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            val linkColor = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
            val note = buildAnnotatedString {
                append("After confirmation, items are moved to the system Recycle Bin and permanently removed after 30 days. To free up space now or restore items, open ")
                withStyle(
                    SpanStyle(
                        color = linkColor,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append("Recycle Bin")
                }
                append(".")
            }
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary,
                    lineHeight = 18.sp
                )
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (queuedItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = colors.textSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(42.dp)
                    )
                    Text(
                        text = "Delete Queue is empty",
                        style = MaterialTheme.typography.titleSmall.copy(color = colors.textSecondary)
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(queuedItems, key = { it.id }) { item ->
                    val isChecked = item.id in selectedIds
                    val tileShape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(tileShape)
                            .border(
                                width = if (isChecked) 2.dp else 1.dp,
                                color = if (isChecked) crimsonRed else cardBorder,
                                shape = tileShape
                            )
                            .clickable {
                                selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                            }
                    ) {
                        val req = remember(item.id) {
                            ImageRequest.Builder(context)
                                .data(
                                    PersistentThumbModel(
                                        id = item.id,
                                        uri = item.uri,
                                        filePath = item.filePath,
                                        isHidden = item.isHidden,
                                        vaultFilePath = item.vaultFilePath,
                                        thumbnailPath = item.thumbnailPath
                                    )
                                )
                                .size(360)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = item.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(7.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (isChecked) crimsonRed else Color.Black.copy(alpha = 0.52f))
                                .border(
                                    width = 1.5.dp,
                                    color = if (isChecked) crimsonRed else Color.White.copy(alpha = 0.78f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isChecked) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Selected for trash",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Dual Bottom Action Bar: Remove from Delete Queue | Confirm Delete
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    val toRestore = selectedIds
                    if (toRestore.isNotEmpty()) {
                        onRemoveFromQueue(toRestore)
                    }
                },
                enabled = selectedIds.isNotEmpty(),
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text(
                    text = "Remove from Delete Queue",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Button(
                onClick = {
                    val toTrash = selectedIds
                    if (toTrash.isNotEmpty()) {
                        onConfirmDelete(toTrash)
                    }
                },
                enabled = selectedIds.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = crimsonRed),
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text(
                    text = if (selectedIds.isNotEmpty()) "Confirm Delete (${selectedIds.size})" else "Confirm Delete",
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
