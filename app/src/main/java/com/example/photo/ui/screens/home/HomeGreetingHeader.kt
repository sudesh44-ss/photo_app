package com.example.photo.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

/**
 * Process-scoped session flag so the greeting expand-to-compact animation plays ONCE per
 * fresh launch / return from background (`MainActivity.onStop`), NEVER replaying on tab switches.
 */
object GreetingAnimationSession {
    @Volatile
    var hasPlayedSinceForeground: Boolean = false
}

/**
 * Dynamic Smart Greeting Header placed above `Memories & Stories` on Home:
 * - Starts expanded (~38.sp bold title, 16.sp subtitle, 64.dp 3D icon) when `enableGreetingAnimation == true`
 *   and `!GreetingAnimationSession.hasPlayedSinceForeground`.
 * - Smoothly glides down (600ms FastOutSlowInEasing) into the compact state (18.sp / 13.sp / 34.dp)
 *   after 12 seconds OR immediately on scroll.
 * - Live-syncs `showGreetingIcon` and `enableGreetingAnimation` from `Settings -> Appearance`.
 */
@Composable
fun HomeGreetingHeader(
    greeting: GreetingItem,
    listState: LazyListState,
    userName: String = "",
    emojiMode: String? = null,
    customEmoji: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showGreetingIcon by remember {
        mutableStateOf(GreetingProvider.isShowGreetingIconEnabled(context))
    }
    var enableGreetingAnimation by remember {
        mutableStateOf(GreetingProvider.isGreetingAnimationEnabled(context))
    }
    var storedEmojiMode by remember {
        mutableStateOf(GreetingProvider.getGreetingEmojiMode(context))
    }
    var storedCustomEmoji by remember {
        mutableStateOf(GreetingProvider.getCustomGreetingEmoji(context))
    }
    var storedUserName by remember {
        mutableStateOf(GreetingProvider.getUserName(context))
    }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                showGreetingIcon = GreetingProvider.isShowGreetingIconEnabled(context)
                enableGreetingAnimation = GreetingProvider.isGreetingAnimationEnabled(context)
                storedEmojiMode = GreetingProvider.getGreetingEmojiMode(context)
                storedCustomEmoji = GreetingProvider.getCustomGreetingEmoji(context)
                storedUserName = GreetingProvider.getUserName(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val effectiveName = userName.ifBlank { storedUserName }.ifBlank { "Friend" }
    val effectiveMode = emojiMode ?: storedEmojiMode
    val effectiveCustomEmoji = customEmoji ?: storedCustomEmoji
    val resolvedEmoji = GreetingProvider.resolveGreetingEmoji(
        emojiMode = effectiveMode,
        customEmoji = effectiveCustomEmoji,
        iconType = greeting.iconType
    )
    val displayTitle = GreetingProvider.formatTitleWithEmoji(
        title = greeting.title,
        userName = effectiveName,
        emoji = resolvedEmoji
    )

    var isCollapsed by remember(enableGreetingAnimation) {
        val shouldSkipExpand = !enableGreetingAnimation || GreetingAnimationSession.hasPlayedSinceForeground
        if (!shouldSkipExpand) {
            GreetingAnimationSession.hasPlayedSinceForeground = true
        }
        mutableStateOf(shouldSkipExpand)
    }

    // 12-second auto-collapse timer (only when animation is enabled and expanded)
    LaunchedEffect(enableGreetingAnimation, isCollapsed) {
        if (enableGreetingAnimation && !isCollapsed) {
            delay(12_000L)
            isCollapsed = true
        }
    }

    // Immediate collapse on scroll
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        if (!isCollapsed && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 80)) {
            isCollapsed = true
        }
    }

    val animSpecFloat = tween<Float>(durationMillis = 600, easing = FastOutSlowInEasing)
    val animSpecDp = tween<androidx.compose.ui.unit.Dp>(durationMillis = 600, easing = FastOutSlowInEasing)

    val titleSizeSp by animateFloatAsState(
        targetValue = if (isCollapsed) 18f else 38f,
        animationSpec = animSpecFloat,
        label = "greet_title_size"
    )
    val subtitleSizeSp by animateFloatAsState(
        targetValue = if (isCollapsed) 13f else 16f,
        animationSpec = animSpecFloat,
        label = "greet_subtitle_size"
    )
    val topPadding by animateDpAsState(
        targetValue = if (isCollapsed) 6.dp else 18.dp,
        animationSpec = animSpecDp,
        label = "greet_pad_top"
    )
    val bottomPadding by animateDpAsState(
        targetValue = if (isCollapsed) 10.dp else 22.dp,
        animationSpec = animSpecDp,
        label = "greet_pad_bottom"
    )
    val iconSize by animateDpAsState(
        targetValue = if (isCollapsed) 34.dp else 64.dp,
        animationSpec = animSpecDp,
        label = "greet_icon_size"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = topPadding,
                bottom = bottomPadding
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = titleSizeSp.sp,
                    lineHeight = (titleSizeSp * 1.12f).sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(if (isCollapsed) 1.dp else 4.dp))
            Text(
                text = greeting.subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = subtitleSizeSp.sp,
                    lineHeight = (subtitleSizeSp * 1.28f).sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textSecondary
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        AnimatedVisibility(
            visible = showGreetingIcon,
            enter = fadeIn(tween(240)) + scaleIn(tween(240)),
            exit = fadeOut(tween(200)) + scaleOut(tween(200))
        ) {
            Image(
                painter = painterResource(id = greeting.iconType.drawableRes),
                contentDescription = greeting.subtitle,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(iconSize)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
    }
}
