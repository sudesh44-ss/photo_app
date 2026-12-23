package com.example.photo.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import com.example.photo.engine.update.GitHubReleaseInfo

sealed interface ChangelogBlock {
    data class Image(val url: String) : ChangelogBlock
    data class Heading(val text: String) : ChangelogBlock
    data class Bullet(val text: String) : ChangelogBlock
    data class Paragraph(val text: String) : ChangelogBlock
}

private val HTML_IMG_REGEX =
    """<img[^>]+src=["'](https?://[^"']+)["'][^>]*>""".toRegex(RegexOption.IGNORE_CASE)
private val MD_IMG_REGEX =
    """!\[.*?]\((https?://[^)\s]+)\)""".toRegex()
private val HORIZONTAL_RULE_REGEX = """^(-{3,}|\*{3,})$""".toRegex()
private val HEADING_PREFIX_REGEX = """^#+\s*""".toRegex()
private val RESIDUAL_HTML_TAG_REGEX = """<[^>]+>""".toRegex()
private val INLINE_MARKDOWN_REGEX = """\*\*(.+?)\*\*|`([^`]+)`""".toRegex()

/**
 * Converts basic inline Markdown (`**bold**` and `` `code` ``) into a Compose [AnnotatedString]
 * so update dialogs never display raw asterisks or backticks.
 */
fun formatInlineMarkdown(
    raw: String,
    boldColor: Color = Color.Unspecified,
    codeBgColor: Color = Color(0x26FFFFFF)
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_MARKDOWN_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            append(raw.substring(cursor, match.range.first))
        }
        val boldGroup = match.groups[1]?.value
        val codeGroup = match.groups[2]?.value
        when {
            boldGroup != null -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor))
                append(boldGroup)
                pop()
            }
            codeGroup != null -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor
                    )
                )
                append(codeGroup)
                pop()
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        append(raw.substring(cursor))
    }
}

/**
 * Parses GitHub Release notes into structured blocks, extracting both HTML `<img>` and
 * Markdown `![]()` image URLs while ensuring zero raw HTML tags leak as text.
 */
fun parseChangelog(rawBody: String): List<ChangelogBlock> {
    if (rawBody.isBlank()) return emptyList()
    val blocks = mutableListOf<ChangelogBlock>()
    val lines = rawBody.lines().map { it.trim() }.filter { it.isNotEmpty() }

    for (line in lines) {
        val htmlMatches = HTML_IMG_REGEX.findAll(line).map { it.groupValues[1] }.toList()
        val mdMatches = MD_IMG_REGEX.findAll(line).map { it.groupValues[1] }.toList()
        val extractedUrls = (htmlMatches + mdMatches).distinct()

        if (extractedUrls.isNotEmpty()) {
            extractedUrls.forEach { url ->
                blocks.add(ChangelogBlock.Image(url))
            }
            val remainder = line
                .replace(HTML_IMG_REGEX, "")
                .replace(MD_IMG_REGEX, "")
                .replace(RESIDUAL_HTML_TAG_REGEX, "")
                .trim()
            if (remainder.isNotEmpty() && !HORIZONTAL_RULE_REGEX.matches(remainder)) {
                blocks.add(ChangelogBlock.Paragraph(remainder))
            }
            continue
        }

        if (HORIZONTAL_RULE_REGEX.matches(line)) continue

        val cleanedLine = line.replace(RESIDUAL_HTML_TAG_REGEX, "").trim()
        if (cleanedLine.isEmpty()) continue

        when {
            cleanedLine.startsWith("#") -> {
                val headingText = cleanedLine.replace(HEADING_PREFIX_REGEX, "").trim()
                if (headingText.isNotEmpty()) {
                    blocks.add(ChangelogBlock.Heading(headingText))
                }
            }
            cleanedLine.startsWith("•") || cleanedLine.startsWith("- ") || cleanedLine.startsWith("* ") -> {
                val bulletText = cleanedLine
                    .removePrefix("•")
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .trim()
                if (bulletText.isNotEmpty()) {
                    blocks.add(ChangelogBlock.Bullet(bulletText))
                }
            }
            else -> {
                blocks.add(ChangelogBlock.Paragraph(cleanedLine))
            }
        }
    }
    return blocks
}

private val UpdateCoralAccent = Color(0xFFE65A42)
private val UpdateContainerBg = Color(0xE61E1C24)
private val UpdateContainerBorder = Color(0x26FFFFFF)
private val UpdateBadgeBg = Color(0x33E65A42)
private val UpdateBadgeBorder = Color(0x66E65A42)
private val UpdateChangelogBg = Color(0xFF16141A)
private val UpdateChangelogBorder = Color(0x1AFFFFFF)

/**
 * Liquid Glass / Material 3 modal popup shown on Home whenever a newer GitHub Release is available
 * and the user has not dismissed it during the current app session.
 */
@Composable
fun UpdateAvailablePopup(
    release: GitHubReleaseInfo,
    isForceUpdate: Boolean = false,
    onDismiss: () -> Unit,
    onUpdateClick: () -> Unit
) {
    val releaseTag = remember(release.tagName, release.versionName) {
        val raw = release.tagName.trim().ifBlank { release.versionName.trim() }
        if (raw.startsWith("v", ignoreCase = true)) raw else "v$raw"
    }
    val changelogBlocks = remember(release.releaseNotes) {
        parseChangelog(release.releaseNotes)
    }

    Dialog(
        onDismissRequest = { if (!isForceUpdate) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isForceUpdate,
            dismissOnClickOutside = !isForceUpdate,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (dialogWindow != null) {
                dialogWindow.setDimAmount(0.60f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        dialogWindow.setBackgroundBlurRadius(24)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99000000)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(UpdateContainerBg, RoundedCornerShape(28.dp))
                    .border(
                        BorderStroke(1.dp, UpdateContainerBorder),
                        RoundedCornerShape(28.dp)
                    )
                    .padding(horizontal = 20.dp, vertical = 24.dp)
            ) {
                // Top Pill Badge
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(UpdateBadgeBg, CircleShape)
                        .border(BorderStroke(1.dp, UpdateBadgeBorder), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = UpdateCoralAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Update available",
                        color = UpdateCoralAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Main Heading
                Text(
                    text = "Version $releaseTag is available",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    lineHeight = 32.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Scrollable Nested Changelog Container
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 380.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(UpdateChangelogBg, RoundedCornerShape(18.dp))
                        .border(
                            BorderStroke(1.dp, UpdateChangelogBorder),
                            RoundedCornerShape(18.dp)
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Changelog",
                        color = Color(0x99FFFFFF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    if (changelogBlocks.isEmpty()) {
                        Text(
                            text = "A newer version of Glimpse is ready to install with improvements and bug fixes.",
                            color = Color(0xCCFFFFFF),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    } else {
                        changelogBlocks.forEachIndexed { index, block ->
                            when (block) {
                                is ChangelogBlock.Image -> {
                                    ChangelogBannerImage(
                                        url = block.url,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp, bottom = 14.dp)
                                    )
                                }
                                is ChangelogBlock.Heading -> {
                                    Text(
                                        text = formatInlineMarkdown(block.text, boldColor = UpdateCoralAccent),
                                        color = UpdateCoralAccent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(
                                            top = if (index == 0) 4.dp else 14.dp,
                                            bottom = 6.dp
                                        )
                                    )
                                }
                                is ChangelogBlock.Bullet -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "•",
                                            color = Color(0xE6FFFFFF),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            modifier = Modifier.width(12.dp)
                                        )
                                        Text(
                                            text = formatInlineMarkdown(block.text, boldColor = Color.White),
                                            color = Color(0xE6FFFFFF),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                is ChangelogBlock.Paragraph -> {
                                    Text(
                                        text = formatInlineMarkdown(block.text, boldColor = Color.White),
                                        color = Color(0xCCFFFFFF),
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Bottom Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isForceUpdate) {
                        TextButton(
                            onClick = onDismiss,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = Color(0xCCFFFFFF)
                            )
                        ) {
                            Text(
                                text = "Next time",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                    }
                    Button(
                        onClick = onUpdateClick,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UpdateCoralAccent,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Update",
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
private fun ChangelogBannerImage(
    url: String,
    modifier: Modifier = Modifier
) {
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) return

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x1AFFFFFF))
    ) {
        AsyncImage(
            model = url,
            contentDescription = "Release banner",
            contentScale = ContentScale.Crop,
            onError = { failed = true },
            modifier = Modifier.fillMaxSize()
        )
    }
}
