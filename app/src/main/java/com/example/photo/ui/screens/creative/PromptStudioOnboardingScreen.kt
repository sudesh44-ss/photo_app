package com.example.photo.ui.screens.creative

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors

object PromptStudioOnboardingDefaults {
    const val HEADLINE = "Extract exact AI style prompts,\nfrom any photo"
    const val SUBTITLE =
        "Analyze photography technique, lighting, colors & atmosphere while keeping human identity 100% safe."
    const val CTA_LABEL = "Continue"
    const val DISCLAIMER =
        "Reference photos are processed directly on Google AI Studio using your local API key to extract style prompts. Your personal identity remains 100% private and offline on your device."
    val SAMPLE_TAGS = listOf(
        "85mm f/1.4 Portrait",
        "Golden Hour Rim Light",
        "Warm Cinematic Film"
    )
}

/**
 * First-Time Full-Screen Prompt Studio Welcome Screen:
 * AMOLED `#000000` / Light Mode canvas with warm radial spotlight, Frosted Liquid Glass `Reference Photo`
 * card -> Magic Wand orb -> 3 luminous cubic-bezier light streams with floating particles -> 3 frosted
 * style tag pills & `Identity-Safe Style Extract` badge, warm gradient headline highlight, and the clean
 * solid white `Continue` pill button.
 */
@Composable
fun PromptStudioOnboardingScreen(
    onBackClick: () -> Unit,
    onContinueClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val haptic = LocalHapticFeedback.current

    val screenBg = if (!isDark) Color(0xFFF6F8FB) else Color(0xFF000000)
    val cardBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF101218)
    val cardBorder = if (!isDark) Color(0x18000000) else Color(0x2EFFFFFF)
    val accentCyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val warmGold = Color(0xFFF59E0B)
    val peachGold = Color(0xFFFBBF24)
    val lavenderViolet = Color(0xFFC084FC)

    val glowTransition = rememberInfiniteTransition(label = "onboardingGlow")
    val pulse by glowTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val streamProgress by glowTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "streamParticles"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // 1. Header: Top-Left Back Button + Centered "Prompt Studio" Glass Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        ) {
            Surface(
                onClick = onBackClick,
                shape = CircleShape,
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (isDark) Color(0x1EFFFFFF) else Color(0xFFFFFFFF),
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(accentCyan, peachGold, lavenderViolet))
                            )
                    )
                    Text(
                        text = "Prompt Studio",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(0.32f, fill = true))
        Spacer(modifier = Modifier.height(14.dp))

        // 2. Hero Diagram: Warm Radial Spotlight + Reference Photo Card -> Magic Wand Orb -> 3 Style Pills
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp)
        ) {
            // Subtle warm radial spotlight & 3 luminous cubic-bezier light streams with particles
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.44f
                val cy = size.height * 0.48f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            warmGold.copy(alpha = 0.16f * pulse),
                            accentCyan.copy(alpha = 0.08f * pulse),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = size.minDimension * 0.85f
                    ),
                    radius = size.minDimension * 0.85f,
                    center = Offset(cx, cy)
                )

                val startX = size.width * 0.30f
                val startY = size.height * 0.48f
                val wandX = size.width * 0.47f
                val wandY = size.height * 0.48f
                val endX = size.width * 0.61f
                val branchTargets = listOf(
                    size.height * 0.23f to accentCyan,
                    size.height * 0.46f to peachGold,
                    size.height * 0.69f to lavenderViolet
                )

                val measure = PathMeasure()
                branchTargets.forEachIndexed { idx, (endY, tint) ->
                    val trail = Path().apply {
                        moveTo(startX, startY)
                        cubicTo(
                            startX + (wandX - startX) * 0.6f, startY,
                            wandX - 8.dp.toPx(), wandY,
                            wandX, wandY
                        )
                        cubicTo(
                            wandX + (endX - wandX) * 0.45f, wandY,
                            endX - 16.dp.toPx(), endY,
                            endX, endY
                        )
                    }
                    // Soft glow halo stroke
                    drawPath(
                        path = trail,
                        brush = Brush.horizontalGradient(
                            listOf(warmGold.copy(alpha = 0.18f), tint.copy(alpha = 0.32f)),
                            startX = startX,
                            endX = endX
                        ),
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Core crisp stream
                    drawPath(
                        path = trail,
                        brush = Brush.horizontalGradient(
                            listOf(warmGold.copy(alpha = 0.82f), tint.copy(alpha = 0.95f)),
                            startX = startX,
                            endX = endX
                        ),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Floating light particle animated along each bezier path
                    measure.setPath(trail, false)
                    val len = measure.length
                    if (len > 0f) {
                        val t = (streamProgress + idx * 0.31f) % 1f
                        val pt = measure.getPosition(len * t)
                        drawCircle(
                            color = tint.copy(alpha = 0.45f),
                            radius = 6.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 2.4.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }

            // Left Framed Reference Photo Card (110.dp x 145.dp, 16.dp corners, floating top badge)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(
                        1.4.dp,
                        Brush.linearGradient(
                            listOf(
                                peachGold.copy(alpha = 0.72f),
                                Color.White.copy(alpha = 0.32f),
                                accentCyan.copy(alpha = 0.55f)
                            )
                        )
                    ),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .width(110.dp)
                        .height(145.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        warmGold.copy(alpha = 0.32f),
                                        accentCyan.copy(alpha = 0.16f),
                                        if (isDark) Color(0xFF151822) else Color(0xFFE6ECF5)
                                    )
                                )
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Sample Portrait Preview",
                            tint = Color.White.copy(alpha = if (isDark) 0.85f else 0.72f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(56.dp)
                        )
                    }
                }

                // Floating top-center dark-glass tooltip pill (`Reference Photo`)
                Surface(
                    shape = CircleShape,
                    color = if (isDark) Color(0xEB14171F) else Color(0xEB1F2937),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = peachGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Reference Photo",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Center Circular Frosted Liquid Glass Magic Wand Orb (`48.dp`)
            Surface(
                shape = CircleShape,
                color = if (isDark) Color(0xF011141C) else Color(0xFFFFFFFF),
                border = BorderStroke(
                    1.5.dp,
                    Brush.linearGradient(listOf(peachGold.copy(alpha = 0.80f), accentCyan.copy(alpha = 0.80f)))
                ),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = (-10).dp, y = (-4).dp)
                    .size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = peachGold,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Right Stacked Style Tag Pills + Identity-Safe Style Extract Badge
            Column(
                verticalArrangement = Arrangement.spacedBy(9.dp),
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp)
            ) {
                val pillConfigs = listOf(
                    Triple(PromptStudioOnboardingDefaults.SAMPLE_TAGS[0], Icons.Outlined.CameraAlt, accentCyan),
                    Triple(PromptStudioOnboardingDefaults.SAMPLE_TAGS[1], Icons.Outlined.WbSunny, warmGold),
                    Triple(PromptStudioOnboardingDefaults.SAMPLE_TAGS[2], Icons.Outlined.MovieFilter, lavenderViolet)
                )
                pillConfigs.forEach { (label, icon, tint) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isDark) Color(0xCC12151C) else Color.White.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, tint.copy(alpha = 0.52f)),
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = label,
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (isDark) Color(0x16FFFFFF) else Color(0x12000000),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (isDark) 0.16f else 0.12f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = peachGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Identity-Safe Style Extract",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 3. Headline with warm peach-gold highlight on `AI style prompts`
        val styledHeadline = buildAnnotatedString {
            append("Extract exact ")
            withStyle(
                SpanStyle(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFFFED7AA), Color(0xFFFBBF24), Color(0xFFF59E0B))
                    ),
                    fontWeight = FontWeight.Bold
                )
            ) {
                append("AI style prompts")
            }
            append("\nfrom any photo")
        }
        Text(
            text = styledHeadline,
            style = TextStyle(
                color = colors.textPrimary,
                fontSize = 25.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = PromptStudioOnboardingDefaults.SUBTITLE,
            color = colors.textSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Preserve original clean solid-white pill `Continue` button (`103375.jpg`)
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onContinueClick()
            },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isDark) Color(0xFFFFFFFF) else Color(0xFF0A0A0C),
                contentColor = if (isDark) Color(0xFF0A0A0C) else Color(0xFFFFFFFF)
            ),
            contentPadding = PaddingValues(horizontal = 44.dp, vertical = 0.dp),
            modifier = Modifier.height(52.dp)
        ) {
            Text(
                text = PromptStudioOnboardingDefaults.CTA_LABEL,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))
        Spacer(modifier = Modifier.height(18.dp))

        // Bottom Privacy Footnote
        Text(
            text = PromptStudioOnboardingDefaults.DISCLAIMER,
            color = colors.textSecondary.copy(alpha = 0.85f),
            fontSize = 11.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}
