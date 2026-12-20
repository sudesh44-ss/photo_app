package com.example.photo.ui.screens.collections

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.PersonCluster
import com.example.photo.data.sortPersonClusters
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.ui.theme.LocalAppColors

/**
 * Google Photos-style "People in memories" 3-tier preference screen:
 * 1. Show more (+2.0x Memories & Highlights boost)
 * 2. Show less (suppress solo memories; allow multi-person group photos)
 * 3. Blocked (strictly excluded from every memory including group photos)
 * Supports both Light Mode and AMOLED #000000 Frosted Liquid Glass Dark Mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleInMemoriesScreen(
    allPeople: List<PersonCluster>,
    showMorePeople: List<PersonCluster>,
    showLessPeople: List<PersonCluster>,
    blockedPeople: List<PersonCluster>,
    onAssignPreference: (List<Long>, MemoryPreference) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val screenBg = if (!isDark) Color(0xFFF4F5F7) else colors.background
    val cardBg = if (!isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF101014) else Color(0xFF17181C)
    val sheetBg = if (!isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF0E0E12) else colors.surfaceElevated
    val borderCol = if (!isDark) Color(0x1A000000) else Color(0x2BFFFFFF)
    val slotFill = if (!isDark) Color(0xFFECEFF3) else Color(0xFF191A1F)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFFA1A1AA)
    val accentBlue = if (!isDark) Color(0xFF2563EB) else Color(0xFF60A5FA)
    val primaryBtnBg = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val primaryBtnFg = if (!isDark) Color.White else Color.Black

    var activePickerTier by remember { mutableStateOf<MemoryPreference?>(null) }
    var showLearnMoreSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
    ) {
        // Top Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cardBg)
                    .border(1.dp, borderCol, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = "People in memories",
                color = textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(22.dp),
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Section 1: Show more
            MemoryTierSectionCard(
                title = "Show more",
                subtitle = null,
                learnMoreLabel = null,
                people = showMorePeople,
                cardBg = cardBg,
                borderCol = borderCol,
                slotFill = slotFill,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accentBlue = accentBlue,
                onSelectFacesClick = { activePickerTier = MemoryPreference.SHOW_MORE },
                onRemovePerson = { pid -> onAssignPreference(listOf(pid), MemoryPreference.DEFAULT) },
                onLearnMoreClick = {}
            )

            // Section 2: Show less
            MemoryTierSectionCard(
                title = "Show less",
                subtitle = "You won't get memories about them, but they may still appear in group photos",
                learnMoreLabel = null,
                people = showLessPeople,
                cardBg = cardBg,
                borderCol = borderCol,
                slotFill = slotFill,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accentBlue = accentBlue,
                onSelectFacesClick = { activePickerTier = MemoryPreference.SHOW_LESS },
                onRemovePerson = { pid -> onAssignPreference(listOf(pid), MemoryPreference.DEFAULT) },
                onLearnMoreClick = {}
            )

            // Section 3: Blocked
            MemoryTierSectionCard(
                title = "Blocked",
                subtitle = "They won't appear in memories, including group photos with others.",
                learnMoreLabel = "Learn more",
                people = blockedPeople,
                cardBg = cardBg,
                borderCol = borderCol,
                slotFill = slotFill,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accentBlue = accentBlue,
                onSelectFacesClick = { activePickerTier = MemoryPreference.BLOCKED },
                onRemovePerson = { pid -> onAssignPreference(listOf(pid), MemoryPreference.DEFAULT) },
                onLearnMoreClick = { showLearnMoreSheet = true }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Multi-Select Face Picker Bottom Sheet
    activePickerTier?.let { tier ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sortedPeople = remember(allPeople) { sortPersonClusters(allPeople) }
        var searchQuery by remember(tier) { mutableStateOf("") }
        var selectedIds by remember(tier, sortedPeople) {
            mutableStateOf(
                sortedPeople.filter { it.memoryPreference == tier }.map { it.personId }.toSet()
            )
        }
        val filteredPeople = remember(sortedPeople, searchQuery) {
            val q = searchQuery.trim()
            if (q.isEmpty()) sortedPeople
            else sortedPeople.filter { (it.name ?: "Add name").contains(q, ignoreCase = true) }
        }

        val tierHeading = when (tier) {
            MemoryPreference.SHOW_MORE -> "Select faces to show more"
            MemoryPreference.SHOW_LESS -> "Select faces to show less"
            MemoryPreference.BLOCKED -> "Select faces to block"
            MemoryPreference.DEFAULT -> "Select faces"
        }

        ModalBottomSheet(
            onDismissRequest = { activePickerTier = null },
            sheetState = sheetState,
            containerColor = sheetBg,
            contentColor = textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tierHeading,
                        color = textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val currentInTier = sortedPeople
                                .filter { it.memoryPreference == tier }
                                .map { it.personId }
                                .toSet()
                            val toAdd = (selectedIds - currentInTier).toList()
                            val toReset = (currentInTier - selectedIds).toList()
                            if (toAdd.isNotEmpty()) onAssignPreference(toAdd, tier)
                            if (toReset.isNotEmpty()) onAssignPreference(toReset, MemoryPreference.DEFAULT)
                            activePickerTier = null
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryBtnBg,
                            contentColor = primaryBtnFg
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text("Done (${selectedIds.size})", fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = textSecondary, modifier = Modifier.size(18.dp))
                    },
                    placeholder = { Text("Search by name", color = textSecondary) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textPrimary,
                        unfocusedTextColor = textPrimary,
                        focusedBorderColor = textPrimary,
                        unfocusedBorderColor = borderCol
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (filteredPeople.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        Text("No matching people found", color = textSecondary, fontSize = 13.sp)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 420.dp)
                    ) {
                        gridItems(filteredPeople, key = { it.personId }) { person ->
                            val isSelected = person.personId in selectedIds
                            val otherTierBadge = when {
                                person.memoryPreference != tier && person.memoryPreference != MemoryPreference.DEFAULT ->
                                    when (person.memoryPreference) {
                                        MemoryPreference.SHOW_MORE -> "More"
                                        MemoryPreference.SHOW_LESS -> "Less"
                                        MemoryPreference.BLOCKED -> "Blocked"
                                        MemoryPreference.DEFAULT -> null
                                    }
                                else -> null
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedIds = if (isSelected) {
                                            selectedIds - person.personId
                                        } else {
                                            selectedIds + person.personId
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    PersonCircularAvatar(
                                        avatarPath = person.effectiveAvatarPath,
                                        fallbackItem = person.coverItem,
                                        sizeDp = 76
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(76.dp)
                                                .clip(CircleShape)
                                                .background(Color(0x55000000))
                                                .border(2.dp, accentBlue, CircleShape)
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(accentBlue)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    if (otherTierBadge != null && !isSelected) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xD918181C),
                                            modifier = Modifier.align(Alignment.BottomCenter)
                                        ) {
                                            Text(
                                                text = otherTierBadge,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = person.displayName,
                                    color = textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (person.isNamed) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // "Learn more" Liquid Glass Info Bottom Sheet
    if (showLearnMoreSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLearnMoreSheet = false },
            sheetState = sheetState,
            containerColor = sheetBg,
            contentColor = textPrimary
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "How People in memories works",
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                TierExplainRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Show more",
                    desc = "Boosts photos and highlights featuring these faces (+2.0x priority weight) when curating Memories.",
                    cardBg = slotFill,
                    borderCol = borderCol,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary
                )
                TierExplainRow(
                    icon = Icons.Outlined.VisibilityOff,
                    title = "Show less",
                    desc = "Suppresses solo or dedicated memories about them, while allowing multi-person group photos with others.",
                    cardBg = slotFill,
                    borderCol = borderCol,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary
                )
                TierExplainRow(
                    icon = Icons.Outlined.Block,
                    title = "Blocked",
                    desc = "Strictly removes every photo or video containing this person from all Memories and Highlights—including group photos.",
                    cardBg = slotFill,
                    borderCol = borderCol,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary
                )
                HorizontalDivider(color = borderCol)
                Text(
                    text = "All filtering happens 100% locally on your device. Photos remain untouched in your library.",
                    color = textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun MemoryTierSectionCard(
    title: String,
    subtitle: String?,
    learnMoreLabel: String?,
    people: List<PersonCluster>,
    cardBg: Color,
    borderCol: Color,
    slotFill: Color,
    textPrimary: Color,
    textSecondary: Color,
    accentBlue: Color,
    onSelectFacesClick: () -> Unit,
    onRemovePerson: (Long) -> Unit,
    onLearnMoreClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderCol),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(
                text = title,
                color = textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                if (learnMoreLabel != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                append(subtitle)
                                append(" ")
                                withStyle(
                                    SpanStyle(
                                        color = accentBlue,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = TextDecoration.Underline
                                    )
                                ) {
                                    append(learnMoreLabel)
                                }
                            },
                            color = textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.clickable { onLearnMoreClick() }
                        )
                    }
                } else {
                    Text(
                        text = subtitle,
                        color = textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Leading "+ Select faces" circular slot (64.dp)
                item(key = "add_slot_$title") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectFacesClick() }
                            .padding(vertical = 2.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(slotFill)
                                .border(1.dp, borderCol, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Select faces",
                                tint = textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Select faces",
                            color = textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Selected person avatars (64.dp) with top-right "x" remove badge (20.dp)
                items(people, key = { it.personId }) { person ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(72.dp)
                    ) {
                        Box(modifier = Modifier.size(64.dp)) {
                            PersonCircularAvatar(
                                avatarPath = person.effectiveAvatarPath,
                                fallbackItem = person.coverItem,
                                sizeDp = 64
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xE618181C))
                                    .border(1.dp, Color(0x66FFFFFF), CircleShape)
                                    .clickable { onRemovePerson(person.personId) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove ${person.displayName}",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = person.displayName,
                            color = textPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (person.isNamed) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TierExplainRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    cardBg: Color,
    borderCol: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderCol),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = textPrimary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(desc, color = textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}
