package com.example.photo.ui.screens.viewer

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.PersonCluster
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import java.io.File
import java.util.Locale

/**
 * Searchable Frosted Liquid Glass ModalBottomSheet (`Select or Create Person`) opened from
 * Slot 3 (`More / New`) inside `FaceFeedbackScreen`.
 *
 * Pinned First Item: Prominent `+ Create New Person` card with inline name input and
 * case-insensitive duplicate-name validation, followed by all existing `PersonCluster` items.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonPickerPopup(
    allPeople: List<PersonCluster>,
    currentSelectedPersonId: Long?,
    facePreviewBitmap: Bitmap?,
    onSelectExistingPerson: (PersonCluster) -> Unit,
    onCreateNewPerson: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val accentColor = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    var showCreateInput by remember { mutableStateOf(false) }
    var newPersonName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    val matchingDuplicate = remember(newPersonName, allPeople) {
        val norm = newPersonName.trim().lowercase(Locale.ROOT)
        if (norm.isEmpty()) null else allPeople.firstOrNull {
            !it.name.isNullOrBlank() && it.name.trim().lowercase(Locale.ROOT) == norm
        }
    }

    val filteredPeople = remember(allPeople, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val sorted = allPeople.sortedWith(
            compareByDescending<PersonCluster> { it.isNamed }.thenByDescending { it.photoCount }
        )
        if (q.isEmpty()) sorted else sorted.filter {
            it.displayName.lowercase(Locale.ROOT).contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = if (colors.isDark) Color(0xF60A0A0D) else Color(0xFCFFFFFF),
        scrimColor = Color.Black.copy(alpha = 0.58f),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .border(1.dp, colors.border, sheetShape)
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.textMuted.copy(alpha = 0.4f))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Select or Create Person",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                )
            }

            // PINNED FIRST ITEM: + Create New Person
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor.copy(alpha = 0.12f))
                    .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .clickable { showCreateInput = !showCreateInput }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (facePreviewBitmap != null && !facePreviewBitmap.isRecycled) {
                            Image(
                                bitmap = facePreviewBitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.30f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PersonAdd, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        } else {
                            Icon(Icons.Rounded.PersonAdd, null, tint = accentColor, modifier = Modifier.size(22.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "+ Create New Person",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        )
                        Text(
                            text = "Start a dedicated People profile with this face",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        )
                    }
                }

                AnimatedVisibility(visible = showCreateInput) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newPersonName,
                            onValueChange = { newPersonName = it },
                            singleLine = true,
                            placeholder = {
                                Text("Enter person's name", color = colors.textMuted, fontSize = 13.sp)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = accentColor,
                                unfocusedBorderColor = colors.border
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (matchingDuplicate != null) {
                            Text(
                                text = "'${matchingDuplicate.displayName}' already exists — assigning here will merge into their profile.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                                    fontSize = 11.5.sp
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = {
                                    val trimmed = newPersonName.trim()
                                    if (trimmed.isNotEmpty()) {
                                        if (matchingDuplicate != null) {
                                            onSelectExistingPerson(matchingDuplicate)
                                        } else {
                                            onCreateNewPerson(trimmed)
                                        }
                                    }
                                },
                                enabled = newPersonName.trim().isNotEmpty(),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = if (colors.isDark) Color.Black else Color.White
                                )
                            ) {
                                Text(
                                    text = if (matchingDuplicate != null) "Assign Existing" else "Create",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Search Existing People
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text("Search existing people...", color = colors.textMuted, fontSize = 13.sp)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = colors.border
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredPeople, key = { it.personId }) { person ->
                    val isSelected = person.personId == currentSelectedPersonId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadii.card))
                            .background(if (isSelected) accentColor.copy(alpha = 0.16f) else colors.surfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) accentColor else colors.border,
                                shape = RoundedCornerShape(AppRadii.card)
                            )
                            .clickable { onSelectExistingPerson(person) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PickerPersonAvatar(avatarPath = person.avatarPath, sizeDp = 42)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = person.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${person.photoCount} photo${if (person.photoCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PickerPersonAvatar(avatarPath: String?, sizeDp: Int) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val hasValidFile = !avatarPath.isNullOrBlank() &&
        (avatarPath.startsWith("content://") || File(avatarPath).exists())
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (hasValidFile) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(if (avatarPath!!.startsWith("content://")) avatarPath else File(avatarPath))
                    .size(160)
                    .build(),
                imageLoader = AppImageLoader.get(context),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size((sizeDp / 2).dp)
            )
        }
    }
}
