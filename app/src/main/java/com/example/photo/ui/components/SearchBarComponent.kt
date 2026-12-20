package com.example.photo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors

/**
 * Liquid Glass Search Bar Component:
 * - CircleShape capsule container (48.dp height)
 * - Theme-aware frosted background + border
 * - Monochrome crisp line icons
 */
@Composable
fun SearchBarComponent(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholderText: String = "Search text, topics, categories...",
    isFilterActive: Boolean = false,
    onFilterClick: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    isSearchFocused: Boolean = false
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val colors = LocalAppColors.current

    val containerFill = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0x12FFFFFF)
    val containerBorder = if (!colors.isDark) Color(0x26000000) else Color(0x26FFFFFF)
    val iconTint = if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
    val textTint = if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
    val placeholderColor = if (!colors.isDark) Color(0xFF6B7280) else Color(0x8CFFFFFF)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .geminiFocusLighting(isFocused = isSearchFocused, cornerRadius = 24.dp)
            .clip(CircleShape)
            .background(containerFill)
            .border(1.dp, containerBorder, CircleShape)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppIcons.Search,
                contentDescription = "Search",
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholderText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = placeholderColor,
                            fontSize = 14.sp
                        ),
                        maxLines = 1
                    )
                }

                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = textTint,
                        fontSize = 14.sp
                    ),
                    cursorBrush = SolidColor(textTint),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            onSearch(query)
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                        .onFocusChanged { focusState ->
                            onFocusChanged?.invoke(focusState.isFocused)
                        }
                )
            }

            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Clear search",
                        tint = iconTint,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (onFilterClick != null) {
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = onFilterClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    if (isFilterActive) {
                        BadgedBox(
                            badge = {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(iconTint)
                                )
                            }
                        ) {
                            Icon(
                                imageVector = AppIcons.FilterTune,
                                contentDescription = "Active filters",
                                tint = iconTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = AppIcons.FilterTune,
                            contentDescription = "Filters",
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Convenience alias for SearchBarComponent.
 */
@Composable
fun GlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholderText: String = "Search text, topics, categories...",
    isFilterActive: Boolean = false,
    onFilterClick: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null
) {
    SearchBarComponent(
        query = query,
        onQueryChange = onQueryChange,
        onSearch = onSearch,
        modifier = modifier,
        placeholderText = placeholderText,
        isFilterActive = isFilterActive,
        onFilterClick = onFilterClick,
        onFocusChanged = onFocusChanged
    )
}
