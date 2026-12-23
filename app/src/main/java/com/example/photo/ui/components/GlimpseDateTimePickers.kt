package com.example.photo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.ui.theme.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

private val PickerVioletAccent = Color(0xFF7C3AED)
private val PickerWeekdayLabels = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

private data class CalendarDayCell(
    val year: Int,
    val monthZeroBased: Int,
    val dayOfMonth: Int,
    val isCurrentMonth: Boolean
)

/**
 * Unified app-wide custom Calendar Date Picker matching Glimpse's Obsidian & Violet Rim-Light design.
 * Week strictly starts on Monday (`MON` -> `SUN`).
 */
@Composable
fun GlimpseDatePickerDialog(
    initialYear: Int,
    initialMonthZeroBased: Int,
    initialDayOfMonth: Int,
    confirmLabel: String = "Next",
    onDismiss: () -> Unit,
    onDateSelected: (year: Int, monthZeroBased: Int, dayOfMonth: Int) -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val cardBg = if (isDark) Color(0xFF1A1920) else Color(0xFFF6F6F9)
    val cardBorder = if (isDark) Color(0x1FFFFFFF) else Color(0x14000000)
    val primaryText = if (isDark) Color(0xFFFFFFFF) else Color(0xFF111114)
    val mutedText = if (isDark) Color(0xFF71717A) else Color(0xFF8E9199)
    val navCircleFill = if (isDark) Color(0x14FFFFFF) else Color(0x0D000000)
    val navCircleBorder = if (isDark) Color(0x22FFFFFF) else Color(0x18000000)

    var displayedYear by remember { mutableIntStateOf(initialYear) }
    var displayedMonth by remember { mutableIntStateOf(initialMonthZeroBased.coerceIn(0, 11)) }
    var selectedYear by remember { mutableIntStateOf(initialYear) }
    var selectedMonth by remember { mutableIntStateOf(initialMonthZeroBased.coerceIn(0, 11)) }
    var selectedDay by remember { mutableIntStateOf(initialDayOfMonth.coerceIn(1, 31)) }
    var monthNavDirection by remember { mutableIntStateOf(1) }

    val monthTitle = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 390.dp),
            shape = RoundedCornerShape(28.dp),
            color = cardBg,
            border = BorderStroke(1.dp, cardBorder),
            shadowElevation = 16.dp
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Soft violet radial top wash
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x267C3AED),
                                    Color.Transparent
                                )
                            )
                        )
                )
                // Top center glowing rim bar
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(0.55f)
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    PickerVioletAccent,
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    // Month navigation header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(navCircleFill)
                                .border(1.dp, navCircleBorder, CircleShape)
                                .clickable {
                                    monthNavDirection = -1
                                    if (displayedMonth == 0) {
                                        displayedMonth = 11
                                        displayedYear -= 1
                                    } else {
                                        displayedMonth -= 1
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = "Previous month",
                                tint = primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Text(
                            text = monthTitle,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(navCircleFill)
                                .border(1.dp, navCircleBorder, CircleShape)
                                .clickable {
                                    monthNavDirection = 1
                                    if (displayedMonth == 11) {
                                        displayedMonth = 0
                                        displayedYear += 1
                                    } else {
                                        displayedMonth += 1
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Next month",
                                tint = primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Weekday row (MON -> SUN)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        PickerWeekdayLabels.forEach { dayName ->
                            Text(
                                text = dayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = mutedText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Calendar day matrix with smooth month transition
                    AnimatedContent(
                        targetState = displayedYear to displayedMonth,
                        transitionSpec = {
                            if (monthNavDirection >= 0) {
                                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                                    (slideOutHorizontally { -it / 4 } + fadeOut())
                            } else {
                                (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                                    (slideOutHorizontally { it / 4 } + fadeOut())
                            }
                        },
                        label = "glimpse_calendar_month"
                    ) { (year, month) ->
                        val cells = remember(year, month) { buildMonthGridMondayStart(year, month) }
                        val rows = remember(cells) { cells.chunked(7) }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            rows.forEach { week ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    week.forEach { cell ->
                                        val isSelected = cell.year == selectedYear &&
                                            cell.monthZeroBased == selectedMonth &&
                                            cell.dayOfMonth == selectedDay
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .clickable {
                                                    selectedYear = cell.year
                                                    selectedMonth = cell.monthZeroBased
                                                    selectedDay = cell.dayOfMonth
                                                    if (!cell.isCurrentMonth) {
                                                        displayedYear = cell.year
                                                        displayedMonth = cell.monthZeroBased
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                // Soft violet glow ring behind selected day
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(PickerVioletAccent.copy(alpha = 0.25f))
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(PickerVioletAccent),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = cell.dayOfMonth.toString(),
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = cell.dayOfMonth.toString(),
                                                    fontSize = 14.sp,
                                                    fontWeight = if (cell.isCurrentMonth) FontWeight.Medium else FontWeight.Normal,
                                                    color = if (cell.isCurrentMonth) {
                                                        primaryText
                                                    } else {
                                                        mutedText.copy(alpha = 0.35f)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, navCircleBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = primaryText
                            )
                        }
                        Button(
                            onClick = { onDateSelected(selectedYear, selectedMonth, selectedDay) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PickerVioletAccent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text(
                                text = confirmLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Unified app-wide custom 3-column vertical snap-scrolling Wheel Time Picker
 * matching Glimpse's Obsidian & Violet design.
 */
@Composable
fun GlimpseTimePickerDialog(
    initialHour24: Int,
    initialMinute: Int,
    dateSubtitle: String = "",
    is24Hour: Boolean = false,
    onDismiss: () -> Unit,
    onTimeSelected: (hour24: Int, minute: Int) -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val cardBg = if (isDark) Color(0xFF1A1920) else Color(0xFFF6F6F9)
    val cardBorder = if (isDark) Color(0x1FFFFFFF) else Color(0x14000000)
    val primaryText = if (isDark) Color(0xFFFFFFFF) else Color(0xFF111114)
    val mutedText = if (isDark) Color(0xFF71717A) else Color(0xFF8E9199)
    val dividerColor = if (isDark) Color(0x14FFFFFF) else Color(0x12000000)
    val navCircleBorder = if (isDark) Color(0x22FFFFFF) else Color(0x18000000)

    val hours = remember(is24Hour) {
        if (is24Hour) (0..23).map { "%02d".format(it) }
        else (1..12).map { it.toString() }
    }
    val minutes = remember { (0..59).map { "%02d".format(it) } }
    val periods = remember { listOf("AM", "PM") }

    val initialHourIndex = remember(initialHour24, is24Hour) {
        if (is24Hour) initialHour24.coerceIn(0, 23)
        else {
            val h12 = initialHour24 % 12
            if (h12 == 0) 11 else h12 - 1
        }
    }
    val initialMinuteIndex = initialMinute.coerceIn(0, 59)
    val initialPeriodIndex = if (initialHour24 >= 12) 1 else 0

    var selectedHourIdx by remember { mutableIntStateOf(initialHourIndex) }
    var selectedMinIdx by remember { mutableIntStateOf(initialMinuteIndex) }
    var selectedPeriodIdx by remember { mutableIntStateOf(initialPeriodIndex) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 390.dp),
            shape = RoundedCornerShape(28.dp),
            color = cardBg,
            border = BorderStroke(1.dp, cardBorder),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp)
            ) {
                Text(
                    text = "Select Time",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText
                )
                if (dateSubtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = dateSubtitle,
                        fontSize = 13.sp,
                        color = mutedText
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = dividerColor)
                Spacer(modifier = Modifier.height(14.dp))

                // 3-column wheel container with center violet highlight band
                val rowHeight = 46.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight * 5),
                    contentAlignment = Alignment.Center
                ) {
                    // Center highlight band spanning full wheel width
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x267C3AED))
                            .border(1.dp, Color(0x337C3AED), RoundedCornerShape(14.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        WheelPickerColumn(
                            items = hours,
                            initialIndex = initialHourIndex,
                            primaryText = primaryText,
                            onSelectedIndexChange = { selectedHourIdx = it },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        WheelPickerColumn(
                            items = minutes,
                            initialIndex = initialMinuteIndex,
                            primaryText = primaryText,
                            onSelectedIndexChange = { selectedMinIdx = it },
                            modifier = Modifier.weight(1f)
                        )
                        if (!is24Hour) {
                            Spacer(modifier = Modifier.width(8.dp))
                            WheelPickerColumn(
                                items = periods,
                                initialIndex = initialPeriodIndex,
                                primaryText = primaryText,
                                onSelectedIndexChange = { selectedPeriodIdx = it },
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, navCircleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryText
                        )
                    }
                    Button(
                        onClick = {
                            val finalHour24 = if (is24Hour) {
                                selectedHourIdx.coerceIn(0, 23)
                            } else {
                                val hour12 = (selectedHourIdx + 1).coerceIn(1, 12)
                                val isPm = selectedPeriodIdx == 1
                                when {
                                    isPm && hour12 < 12 -> hour12 + 12
                                    !isPm && hour12 == 12 -> 0
                                    else -> hour12
                                }
                            }
                            onTimeSelected(finalHour24, selectedMinIdx.coerceIn(0, 59))
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PickerVioletAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text(
                            text = "Confirm",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WheelPickerColumn(
    items: List<String>,
    initialIndex: Int,
    primaryText: Color,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val rowHeight = 46.dp
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptic = LocalHapticFeedback.current

    val centeredIndex by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        }
    }

    var lastHapticIndex by remember { mutableIntStateOf(initialIndex) }
    LaunchedEffect(centeredIndex) {
        onSelectedIndexChange(centeredIndex)
        if (centeredIndex != lastHapticIndex) {
            lastHapticIndex = centeredIndex
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = rowHeight * 2),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.height(rowHeight * 5)
    ) {
        items(items.size) { index ->
            val distance = abs(index - centeredIndex)
            val fontSize = when (distance) {
                0 -> 22.sp
                1 -> 17.sp
                else -> 14.sp
            }
            val alpha = when (distance) {
                0 -> 1f
                1 -> 0.55f
                else -> 0.28f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = items[index],
                    fontSize = fontSize,
                    fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Normal,
                    color = primaryText.copy(alpha = alpha),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun buildMonthGridMondayStart(year: Int, monthZeroBased: Int): List<CalendarDayCell> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Calendar.SUNDAY=1..SATURDAY=7 -> convert so MONDAY=0..SUNDAY=6
    val startOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    val prevCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
    val prevMonthYear = prevCal.get(Calendar.YEAR)
    val prevMonth = prevCal.get(Calendar.MONTH)
    val prevMonthDays = prevCal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val nextCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
    val nextMonthYear = nextCal.get(Calendar.YEAR)
    val nextMonth = nextCal.get(Calendar.MONTH)

    val cells = mutableListOf<CalendarDayCell>()
    for (i in startOffset - 1 downTo 0) {
        cells.add(CalendarDayCell(prevMonthYear, prevMonth, prevMonthDays - i, isCurrentMonth = false))
    }
    for (day in 1..daysInMonth) {
        cells.add(CalendarDayCell(year, monthZeroBased, day, isCurrentMonth = true))
    }
    val totalCells = if (cells.size <= 35) 35 else 42
    var nextDay = 1
    while (cells.size < totalCells) {
        cells.add(CalendarDayCell(nextMonthYear, nextMonth, nextDay++, isCurrentMonth = false))
    }
    return cells
}
