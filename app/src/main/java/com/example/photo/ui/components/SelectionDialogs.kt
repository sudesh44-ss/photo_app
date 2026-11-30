package com.example.photo.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

/**
 * Bulk Add / Move to Collection Dialog.
 */
@Composable
fun BulkCollectionDialog(
    selectedCount: Int,
    collections: List<CollectionItem>,
    onAddToCollection: (collectionId: String) -> Unit,
    onMoveToCollection: (collectionId: String) -> Unit,
    onCreateCollection: (name: String) -> CollectionItem = { CollectionItem(it, it) },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var isMoveMode by remember { mutableStateOf(false) }
    var isCreatingCol by remember { mutableStateOf(false) }
    var newColName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isMoveMode) AppIcons.Folder else AppIcons.Collections,
                    contentDescription = null,
                    tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .padding(end = 4.dp)
                )
                Text(
                    text = "${if (isMoveMode) "Move" else "Add"} $selectedCount Items",
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Segmented mode selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill)
                        .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                        .padding(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (!isMoveMode) colors.primaryButtonFill else Color.Transparent)
                            .clickable { isMoveMode = false }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Add / Copy",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (!isMoveMode) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                fontWeight = if (!isMoveMode) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (isMoveMode) colors.primaryButtonFill else Color.Transparent)
                            .clickable { isMoveMode = true }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Move",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (isMoveMode) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                fontWeight = if (isMoveMode) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isMoveMode) "Transfers items to destination collection." else "Keeps existing collections and adds destination membership.",
                    style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))

                if (isCreatingCol) {
                    OutlinedTextField(
                        value = newColName,
                        onValueChange = { newColName = it },
                        label = { Text("Collection Name", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(AppRadii.card),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                            focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { isCreatingCol = false }) {
                            Text("Back to list", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                        }
                        Button(
                            onClick = {
                                val trimmed = newColName.trim()
                                if (trimmed.isNotBlank()) {
                                    val created = onCreateCollection(trimmed)
                                    if (isMoveMode) {
                                        onMoveToCollection(created.id)
                                        Toast.makeText(context, "Moved $selectedCount items to '$trimmed'", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onAddToCollection(created.id)
                                        Toast.makeText(context, "Added $selectedCount items to '$trimmed'", Toast.LENGTH_SHORT).show()
                                    }
                                    onDismiss()
                                }
                            },
                            enabled = newColName.isNotBlank(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Text("Create & Apply", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    val availableCollections = collections.filterNot { it.isFavoriteCollection || it.isTaggedCollection }
                    if (availableCollections.isNotEmpty()) {
                        availableCollections.forEach { col ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(AppRadii.md))
                                    .background(if (!colors.isDark) Color(0x08000000) else colors.cardFill)
                                    .border(1.dp, if (!colors.isDark) Color(0x1A000000) else colors.border, RoundedCornerShape(AppRadii.md))
                                    .clickable {
                                        if (isMoveMode) {
                                            onMoveToCollection(col.id)
                                            Toast.makeText(context, "Moved $selectedCount items to ${col.name}", Toast.LENGTH_SHORT).show()
                                        } else {
                                            onAddToCollection(col.id)
                                            Toast.makeText(context, "Added $selectedCount items to ${col.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.Collections,
                                            contentDescription = null,
                                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = col.name,
                                            style = MaterialTheme.typography.bodyLarge.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                                        )
                                    }
                                    Text(
                                        text = "${col.imageCount} items",
                                        style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No collections created yet.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    TextButton(
                        onClick = { isCreatingCol = true },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("+ Create New Collection", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
        modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
    )
}

/**
 * Bulk Category & Tag Management Dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkCategoryTagDialog(
    selectedCount: Int,
    categories: List<CategoryItem>,
    allExistingTags: List<String> = emptyList(),
    onAssignCategory: (categoryId: String?) -> Unit,
    onCreateAndAssignCategory: (categoryName: String) -> Unit,
    onAddTags: (tags: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var activeTab by remember { mutableStateOf(0) }
    var newCategoryName by remember { mutableStateOf("") }
    var isCreatingNewCategory by remember { mutableStateOf(false) }
    var newTagInput by remember { mutableStateOf("") }
    var tagsToApply by remember { mutableStateOf(listOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Folder,
                    contentDescription = null,
                    tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .padding(end = 4.dp)
                )
                Text("Organize $selectedCount Items", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Tab Selector: Category vs Tags
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill)
                        .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                        .padding(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (activeTab == 0) colors.primaryButtonFill else Color.Transparent)
                            .clickable { activeTab = 0 }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Category",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (activeTab == 0) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                fontWeight = if (activeTab == 0) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (activeTab == 1) colors.primaryButtonFill else Color.Transparent)
                            .clickable { activeTab = 1 }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tags",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (activeTab == 1) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                fontWeight = if (activeTab == 1) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.md))

                if (activeTab == 0) {
                    // Category Assignment Tab
                    if (isCreatingNewCategory) {
                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it },
                            label = { Text("New Category Name", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(AppRadii.card),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { isCreatingNewCategory = false }) {
                                Text("Back to list", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                            }
                            Button(
                                onClick = {
                                    val trimmed = newCategoryName.trim()
                                    if (trimmed.isNotBlank()) {
                                        onCreateAndAssignCategory(trimmed)
                                        Toast.makeText(context, "Assigned '$trimmed' to $selectedCount items", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                },
                                enabled = newCategoryName.isNotBlank(),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                )
                            ) {
                                Text("Create & Assign", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        Text(
                            text = "Select a category to assign to all $selectedCount items:",
                            style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))

                        if (categories.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                categories.forEach { cat ->
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (!colors.isDark) Color(0x0A000000) else Color(0x0DFFFFFF))
                                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else Color(0x24FFFFFF), CircleShape)
                                            .clickable {
                                                onAssignCategory(cat.id)
                                                Toast.makeText(context, "Assigned '${cat.name}' to $selectedCount items", Toast.LENGTH_SHORT).show()
                                                onDismiss()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "${cat.name} (${cat.imageCount})",
                                            style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else Color.White)
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No categories available.",
                                style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = {
                                onAssignCategory(null)
                                Toast.makeText(context, "Cleared categories for $selectedCount items", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }) {
                                Text("Clear Category", color = Color(0xFFF87171))
                            }

                            TextButton(onClick = { isCreatingNewCategory = true }) {
                                Text("+ New Category", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                            }
                        }
                    }
                } else {
                    // Tags Management Tab
                    Text(
                        text = "Tags to add to all $selectedCount items:",
                        style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    if (tagsToApply.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tagsToApply.forEach { tag ->
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (!colors.isDark) Color(0x0A000000) else colors.surfaceElevated)
                                        .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                                        .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { tagsToApply = tagsToApply.filterNot { it.equals(tag, ignoreCase = true) } },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Close,
                                            contentDescription = "Remove $tag",
                                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                    }

                    // Add new tag input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newTagInput,
                            onValueChange = { newTagInput = it },
                            label = { Text("New tag", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(AppRadii.card),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Button(
                            onClick = {
                                val trimmed = newTagInput.trim()
                                if (trimmed.isNotBlank() && tagsToApply.none { it.equals(trimmed, ignoreCase = true) }) {
                                    tagsToApply = tagsToApply + trimmed
                                    newTagInput = ""
                                }
                            },
                            enabled = newTagInput.isNotBlank() && tagsToApply.none { it.equals(newTagInput.trim(), ignoreCase = true) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Text("Add", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Existing library tags suggestions
                    val suggestions = remember(allExistingTags, tagsToApply) {
                        allExistingTags.filter { existing -> tagsToApply.none { it.equals(existing, ignoreCase = true) } }
                    }
                    if (suggestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Text(
                            text = "Library Tag Suggestions",
                            style = MaterialTheme.typography.labelSmall.copy(color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestions.forEach { suggestion ->
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (!colors.isDark) Color(0x0A000000) else colors.cardFill)
                                        .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                                        .clickable {
                                            if (tagsToApply.none { it.equals(suggestion, ignoreCase = true) }) {
                                                tagsToApply = tagsToApply + suggestion
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Add,
                                        contentDescription = null,
                                        tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodySmall.copy(color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Button(
                        onClick = {
                            if (tagsToApply.isNotEmpty()) {
                                onAddTags(tagsToApply)
                                Toast.makeText(context, "Added ${tagsToApply.size} tags to $selectedCount items", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        },
                        enabled = tagsToApply.isNotEmpty(),
                        modifier = Modifier.align(Alignment.End),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        )
                    ) {
                        Text("Apply to Selected ($selectedCount)", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
        modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
    )
}
