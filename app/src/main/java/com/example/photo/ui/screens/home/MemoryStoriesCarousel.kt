package com.example.photo.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.PersonCluster
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.example.photo.engine.share.SharedMomentItem
import com.example.photo.ui.components.MomentQrShareDialog
import com.example.photo.ui.screens.viewer.HeartBurstOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class MemoryStory(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val items: List<ScreenshotItem>,
    val accentColor: Color,
    val isWatched: Boolean = false
) {
    val coverItem: ScreenshotItem? get() = items.firstOrNull()
}

private data class FestivalSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val accentColor: Color,
    val month: Int? = null,
    val days: Set<Int> = emptySet(),
    val keywords: List<String>
)

/**
 * Curates up to 10 diverse 100% local Memory Stories for the Home carousel across:
 * 1. Festivals & National Days (date + OCR/tags/filename)
 * 2. Birthdays & Celebrations
 * 3. People & Family Highlights (`People & Pets` clusters, respecting blocked preferences)
 * 4. On This Day throwbacks
 * 5. Trip & Location Highlights
 * 6. Single-Day Bursts ("A Day to Remember")
 * 7. Curated Classics (`Your Top Favorites`, `Best Video Moments`, `Recent Highlights`, Camera/Monthly Mix)
 */
object MemoryStoriesCurator {

    const val MAX_STORIES = 10
    const val MIN_ITEMS_PER_STORY = 4
    private const val MAX_ITEMS_PER_STORY = 12

    private val festivalSpecs = listOf(
        FestivalSpec(
            id = "festival_independence_day",
            title = "Independence Day",
            subtitle = "Aug 15 Highlights",
            badge = "15 AUG",
            accentColor = Color(0xFFFB923C),
            month = Calendar.AUGUST,
            days = setOf(15),
            keywords = listOf("independence day", "15 aug", "tiranga")
        ),
        FestivalSpec(
            id = "festival_republic_day",
            title = "Republic Day",
            subtitle = "Jan 26 Highlights",
            badge = "26 JAN",
            accentColor = Color(0xFF38BDF8),
            month = Calendar.JANUARY,
            days = setOf(26),
            keywords = listOf("republic day", "26 jan")
        ),
        FestivalSpec(
            id = "festival_diwali",
            title = "Diwali Lights",
            subtitle = "Festive Sparkle",
            badge = "FESTIVAL",
            accentColor = Color(0xFFFBBF24),
            keywords = listOf("diwali", "deepavali", "rangoli", "diya", "fireworks")
        ),
        FestivalSpec(
            id = "festival_holi",
            title = "Holi Colors",
            subtitle = "Colors & Smiles",
            badge = "FESTIVAL",
            accentColor = Color(0xFFF472B6),
            keywords = listOf("holi", "gulal")
        ),
        FestivalSpec(
            id = "festival_christmas",
            title = "Christmas Glow",
            subtitle = "Holiday Cheer",
            badge = "HOLIDAY",
            accentColor = Color(0xFF34D399),
            month = Calendar.DECEMBER,
            days = setOf(24, 25, 26),
            keywords = listOf("christmas", "xmas", "santa")
        ),
        FestivalSpec(
            id = "festival_new_year",
            title = "New Year Memories",
            subtitle = "Fresh Beginnings",
            badge = "NEW YEAR",
            accentColor = Color(0xFFA78BFA),
            month = Calendar.JANUARY,
            days = setOf(1),
            keywords = listOf("new year", "happy new year")
        )
    )

    private val celebrationKeywords = listOf(
        "birthday", "bday", "happy birthday", "cake", "anniversary", "celebration", "party"
    )

    private val familyTitles = setOf(
        "mom", "maa", "mother", "mummy", "dad", "papa", "father", "family", "sister", "brother"
    )

    fun effectiveTimestampMs(item: ScreenshotItem): Long {
        val taken = item.originalDateTaken ?: 0L
        if (taken > 0L) return if (taken < 10_000_000_000L) taken * 1000L else taken
        val added = item.dateAdded
        return if (added in 1L..9_999_999_999L) added * 1000L else added
    }

    private fun searchableMetadata(item: ScreenshotItem): String = buildString {
        append(item.filename).append(' ')
        item.aiTitle?.let { append(it).append(' ') }
        item.aiDescription?.let { append(it).append(' ') }
        item.topic?.let { append(it).append(' ') }
        item.subtopic?.let { append(it).append(' ') }
        item.ocrText?.let { append(it).append(' ') }
        item.locationName?.let { append(it).append(' ') }
        if (item.tags.isNotEmpty()) append(item.tags.joinToString(" "))
    }.lowercase(Locale.US)

    private fun takeDeduplicated(
        candidates: List<ScreenshotItem>,
        usedIds: MutableSet<Long>,
        minCount: Int = MIN_ITEMS_PER_STORY,
        maxCount: Int = MAX_ITEMS_PER_STORY
    ): List<ScreenshotItem> {
        if (candidates.size < minCount) return emptyList()
        val sorted = candidates.sortedWith(
            compareByDescending<ScreenshotItem> { it.isFavorite }
                .thenByDescending { effectiveTimestampMs(it) }
        )
        val unused = sorted.filter { it.id !in usedIds }
        val chosen = if (unused.size >= minCount) {
            unused.take(maxCount)
        } else {
            val topUp = sorted.filter { it.id in usedIds }.take(maxCount - unused.size)
            (unused + topUp).distinctBy { it.id }
        }
        if (chosen.size < minCount) return emptyList()
        chosen.forEach { usedIds.add(it.id) }
        return chosen
    }

    fun buildStories(
        items: List<ScreenshotItem>,
        people: List<PersonCluster> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        videos: List<VideoMediaItem> = emptyList()
    ): List<MemoryStory> {
        val eligiblePhotos = items.filter { !it.isVideo && !it.isRecycled && !it.isHidden && !it.isArchived }
        if (eligiblePhotos.isEmpty() && videos.isEmpty()) return emptyList()

        val cameraPreferred = eligiblePhotos.filter { !it.isScreenshot }.ifEmpty { eligiblePhotos }
        val stories = mutableListOf<MemoryStory>()
        val usedIds = HashSet<Long>()
        val itemCal = Calendar.getInstance()
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)
        val curDay = nowCal.get(Calendar.DAY_OF_MONTH)

        // Precompute lowercased searchable text only for items with rich text/tags or non-screenshots
        val textById = HashMap<Long, String>(eligiblePhotos.size.coerceAtMost(4096))
        for (item in eligiblePhotos) {
            val hasMeta = !item.ocrText.isNullOrBlank() ||
                !item.aiTitle.isNullOrBlank() ||
                !item.topic.isNullOrBlank() ||
                item.tags.isNotEmpty()
            if (hasMeta || !item.isScreenshot) {
                textById[item.id] = searchableMetadata(item)
            }
        }

        // 1. Festivals & National Days (max 2 decks)
        var festivalDecks = 0
        for (spec in festivalSpecs) {
            if (festivalDecks >= 2 || stories.size >= MAX_STORIES) break
            val matches = cameraPreferred.filter { item ->
                val ts = effectiveTimestampMs(item)
                val dateMatch = if (ts > 0L && spec.month != null && spec.days.isNotEmpty()) {
                    itemCal.timeInMillis = ts
                    itemCal.get(Calendar.MONTH) == spec.month &&
                        itemCal.get(Calendar.DAY_OF_MONTH) in spec.days
                } else {
                    false
                }
                val meta = textById[item.id].orEmpty()
                val keywordMatch = meta.isNotEmpty() && spec.keywords.any { kw -> meta.contains(kw) }
                dateMatch || keywordMatch
            }
            val picked = takeDeduplicated(matches, usedIds)
            if (picked.isNotEmpty()) {
                stories += MemoryStory(
                    id = spec.id,
                    title = spec.title,
                    subtitle = spec.subtitle,
                    badge = spec.badge,
                    items = picked,
                    accentColor = spec.accentColor
                )
                festivalDecks++
            }
        }

        // 2. Birthdays & Celebrations (max 1 deck)
        if (stories.size < MAX_STORIES) {
            val celebrationMatches = eligiblePhotos.filter { item ->
                val meta = textById[item.id].orEmpty()
                meta.isNotEmpty() && celebrationKeywords.any { kw -> meta.contains(kw) }
            }
            val picked = takeDeduplicated(celebrationMatches, usedIds)
            if (picked.isNotEmpty()) {
                stories += MemoryStory(
                    id = "celebration_moments",
                    title = "Celebration Moments",
                    subtitle = "Party, Cake & Cheers",
                    badge = "CELEBRATE",
                    items = picked,
                    accentColor = Color(0xFFEC4899)
                )
            }
        }

        // 3. People & Family Highlights (up to 3 decks)
        val rankedPeople = people
            .filter {
                (it.isNamed || it.isCurrentUser) &&
                    !it.hideFromMemories &&
                    it.memoryPreference != MemoryPreference.BLOCKED &&
                    it.items.count { img -> !img.isVideo && !img.isRecycled && !img.isHidden } >= 3
            }
            .sortedWith(
                compareByDescending<PersonCluster> { it.isCurrentUser }
                    .thenByDescending { it.displayName.trim().lowercase(Locale.US) in familyTitles }
                    .thenByDescending { it.count }
            )
            .take(3)
        for (person in rankedPeople) {
            if (stories.size >= MAX_STORIES) break
            val valid = person.items.filter { !it.isVideo && !it.isRecycled && !it.isHidden }
            val picked = takeDeduplicated(valid, usedIds, minCount = 3)
            if (picked.isNotEmpty()) {
                val firstName = person.displayName.trim().substringBefore(" ").take(14)
                val title = when {
                    person.isCurrentUser && !person.isNamed -> "Spotlight: You"
                    person.isCurrentUser -> "Spotlight: $firstName"
                    firstName.lowercase(Locale.US) in familyTitles -> "Moments with $firstName"
                    else -> "With $firstName"
                }
                val badge = if (person.isCurrentUser) "ME" else if (firstName.lowercase(Locale.US) in familyTitles) "FAMILY" else "PEOPLE"
                stories += MemoryStory(
                    id = "person_story_${person.personId}",
                    title = title,
                    subtitle = "${picked.size} favorite moments",
                    badge = badge,
                    items = picked,
                    accentColor = Color(0xFFA78BFA)
                )
            }
        }

        // 4. On This Day Throwbacks (up to 2 decks)
        val byYearsAgo = linkedMapOf<Int, MutableList<ScreenshotItem>>()
        for (item in eligiblePhotos) {
            val ts = effectiveTimestampMs(item)
            if (ts <= 0L) continue
            itemCal.timeInMillis = ts
            val y = itemCal.get(Calendar.YEAR)
            val m = itemCal.get(Calendar.MONTH)
            val d = itemCal.get(Calendar.DAY_OF_MONTH)
            val diffYears = curYear - y
            if (diffYears >= 1 && m == curMonth && d == curDay) {
                byYearsAgo.getOrPut(diffYears) { mutableListOf() }.add(item)
            }
        }
        val dateTitle = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(nowMillis))
        for (yearsAgo in byYearsAgo.keys.sorted()) {
            if (stories.size >= MAX_STORIES) break
            val picked = takeDeduplicated(byYearsAgo[yearsAgo].orEmpty(), usedIds, minCount = 1)
            if (picked.isNotEmpty()) {
                val unit = if (yearsAgo == 1) "Year" else "Years"
                stories += MemoryStory(
                    id = "on_this_day_$yearsAgo",
                    title = "On This Day",
                    subtitle = "$yearsAgo $unit Ago • $dateTitle",
                    badge = "${yearsAgo}Y AGO",
                    items = picked,
                    accentColor = Color(0xFF38BDF8)
                )
            }
            if (stories.count { it.id.startsWith("on_this_day_") } >= 2) break
        }

        // 5. Trip & Location Highlights (up to 2 decks)
        val locationGroups = cameraPreferred
            .filter { !it.locationName.isNullOrBlank() }
            .groupBy { it.locationName!!.trim() }
            .entries
            .filter { it.value.size >= MIN_ITEMS_PER_STORY }
            .sortedByDescending { it.value.size }
            .take(2)
        for ((loc, list) in locationGroups) {
            if (stories.size >= MAX_STORIES) break
            val picked = takeDeduplicated(list, usedIds)
            if (picked.isNotEmpty()) {
                stories += MemoryStory(
                    id = "trip_story_${loc.lowercase(Locale.US).hashCode()}",
                    title = loc,
                    subtitle = "Trip Highlights • ${picked.size} photos",
                    badge = "TRIP",
                    items = picked,
                    accentColor = Color(0xFF34D399)
                )
            }
        }

        // 6. Single-Day Burst / Outing ("A Day to Remember", up to 2 decks)
        val dayFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayDisplayFormatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        val burstGroups = cameraPreferred
            .mapNotNull { item ->
                val ts = effectiveTimestampMs(item)
                if (ts <= 0L) null else dayFormatter.format(Date(ts)) to item
            }
            .groupBy({ it.first }, { it.second })
            .entries
            .filter { it.value.size >= 12 }
            .sortedWith(
                compareByDescending<Map.Entry<String, List<ScreenshotItem>>> { entry ->
                    entry.value.count { it.id !in usedIds }
                }.thenByDescending { it.value.size }
            )
        var burstCount = 0
        for ((dayKey, group) in burstGroups) {
            if (burstCount >= 2 || stories.size >= MAX_STORIES) break
            val picked = takeDeduplicated(group, usedIds)
            if (picked.isNotEmpty()) {
                val sample = picked.first()
                val dayLabel = dayDisplayFormatter.format(Date(effectiveTimestampMs(sample)))
                val contextTag = sample.locationName?.takeIf { it.isNotBlank() }
                    ?: sample.bucketName?.takeIf { it.isNotBlank() }
                    ?: "Outing"
                stories += MemoryStory(
                    id = "day_remember_$dayKey",
                    title = "A Day to Remember",
                    subtitle = "$dayLabel • $contextTag",
                    badge = "DAY STORY",
                    items = picked,
                    accentColor = Color(0xFF22D3EE)
                )
                burstCount++
            }
        }

        // 7. Curated Classic: Your Top Favorites
        if (stories.size < MAX_STORIES) {
            val favoriteItems = eligiblePhotos.filter { it.isFavorite }
            val pickedFavs = takeDeduplicated(favoriteItems, usedIds)
            if (pickedFavs.isNotEmpty()) {
                stories += MemoryStory(
                    id = "top_favorites",
                    title = "Your Top Favorites",
                    subtitle = "${pickedFavs.size} loved moments",
                    badge = "FAVORITES",
                    items = pickedFavs,
                    accentColor = Color(0xFFF43F5E)
                )
            }
        }

        // 8. Curated Classic: Best Video Moments
        if (stories.size < MAX_STORIES && videos.isNotEmpty()) {
            val videoStories = videos
                .sortedWith(
                    compareByDescending<VideoMediaItem> { it.durationMs in 3_000L..120_000L }
                        .thenByDescending { it.dateAdded }
                )
                .map { v ->
                    ScreenshotItem(
                        id = v.id,
                        uri = v.uri,
                        filePath = v.filePath,
                        filename = v.filename,
                        dateAdded = v.dateAdded,
                        dateModified = v.dateAdded,
                        width = v.width,
                        height = v.height,
                        sizeBytes = v.sizeBytes,
                        isScreenshot = false,
                        isVideo = true,
                        durationMs = v.durationMs,
                        bucketId = v.bucketId,
                        bucketName = v.bucketName
                    )
                }
            if (videoStories.size >= MIN_ITEMS_PER_STORY) {
                val chosenVideos = videoStories.take(MAX_ITEMS_PER_STORY)
                stories += MemoryStory(
                    id = "best_video_moments",
                    title = "Best Video Moments",
                    subtitle = "${chosenVideos.size} memorable clips",
                    badge = "VIDEOS",
                    items = chosenVideos,
                    accentColor = Color(0xFF60A5FA)
                )
            }
        }

        // 9. Curated Classic: Recent Highlights (30d window, then overall camera fallback)
        if (stories.size < MAX_STORIES) {
            val thirtyDaysAgo = nowMillis - (30L * 24L * 60L * 60L * 1000L)
            val recentWindow = cameraPreferred.filter { effectiveTimestampMs(it) >= thirtyDaysAgo }
            val minRequired = if (stories.isEmpty()) 3 else MIN_ITEMS_PER_STORY
            val recentPicked = takeDeduplicated(recentWindow, usedIds, minCount = minRequired)
                .ifEmpty { takeDeduplicated(cameraPreferred, usedIds, minCount = minRequired) }
            if (recentPicked.isNotEmpty()) {
                stories += MemoryStory(
                    id = "recent_highlights",
                    title = "Recent Highlights",
                    subtitle = "Best moments this month",
                    badge = "FOR YOU",
                    items = recentPicked,
                    accentColor = Color(0xFFF59E0B)
                )
            }
        }

        // 10. Dynamic Fillers (Camera Lens & Distinct Monthly Mixes) to reach 8–10 rich stories when library allows
        if (stories.size < 8) {
            val cameraShots = eligiblePhotos.filter {
                !it.isScreenshot && (it.hasCameraExif || it.bucketName.orEmpty().contains("camera", ignoreCase = true))
            }
            val lensPicked = takeDeduplicated(cameraShots, usedIds)
            if (lensPicked.isNotEmpty()) {
                stories += MemoryStory(
                    id = "through_your_lens",
                    title = "Through Your Lens",
                    subtitle = "${lensPicked.size} camera favorites",
                    badge = "CAMERA",
                    items = lensPicked,
                    accentColor = Color(0xFF2DD4BF)
                )
            }
        }

        if (stories.size < 8) {
            val monthKeyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val monthLabelFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            val monthlyAccents = listOf(Color(0xFF818CF8), Color(0xFFFB7185), Color(0xFF38BDF8), Color(0xFFFBBF24))
            val byMonth = cameraPreferred
                .mapNotNull { item ->
                    val ts = effectiveTimestampMs(item)
                    if (ts <= 0L) null else monthKeyFmt.format(Date(ts)) to item
                }
                .groupBy({ it.first }, { it.second })
                .entries
                .sortedByDescending { it.key }

            var mIdx = 0
            for ((monthKey, group) in byMonth) {
                if (stories.size >= MAX_STORIES) break
                val unusedInMonth = group.filter { it.id !in usedIds }
                if (unusedInMonth.size < MIN_ITEMS_PER_STORY) continue
                val picked = takeDeduplicated(unusedInMonth, usedIds)
                if (picked.isNotEmpty()) {
                    val label = monthLabelFmt.format(Date(effectiveTimestampMs(picked.first())))
                    stories += MemoryStory(
                        id = "month_mix_$monthKey",
                        title = label,
                        subtitle = "${picked.size} curated highlights",
                        badge = "MONTHLY",
                        items = picked,
                        accentColor = monthlyAccents[mIdx % monthlyAccents.size]
                    )
                    mIdx++
                }
            }
        }

        return stories.take(MAX_STORIES)
    }

    /**
     * Attaches persistent watched flags and sorts unwatched stories ahead of watched gray stories.
     */
    fun applyWatchedStateAndSort(
        stories: List<MemoryStory>,
        watchedStoryIds: Set<String>
    ): List<MemoryStory> {
        if (stories.isEmpty()) return emptyList()
        return stories
            .map { story ->
                val watched = story.id in watchedStoryIds
                if (story.isWatched == watched) story else story.copy(isWatched = watched)
            }
            .sortedBy { it.isWatched }
    }
}

/**
 * Frosted Liquid Glass horizontal Memory Stories Carousel displayed at the top of `HomeScreen`
 * with multi-scenario story decks (max 10) and monochrome gray watched state after viewing the final slide.
 */
@Composable
fun MemoryStoriesCarousel(
    items: List<ScreenshotItem>,
    people: List<PersonCluster>,
    onOpenInViewer: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    modifier: Modifier = Modifier,
    videos: List<VideoMediaItem> = emptyList(),
    watchedStoryIds: Set<String> = emptySet(),
    onMarkStoryWatched: (String) -> Unit = {},
    onToggleFavorite: (Long) -> Unit = {},
    onOpenVideo: ((ScreenshotItem) -> Unit)? = null
) {
    val curatedStories by produceState<List<MemoryStory>>(
        initialValue = emptyList(),
        key1 = items,
        key2 = people,
        key3 = videos
    ) {
        value = withContext(Dispatchers.Default) {
            MemoryStoriesCurator.buildStories(
                items = items,
                people = people,
                videos = videos
            )
        }
    }

    val stories = remember(curatedStories, watchedStoryIds) {
        MemoryStoriesCurator.applyWatchedStateAndSort(curatedStories, watchedStoryIds)
    }
    if (stories.isEmpty()) return

    var activeSessionStories by remember { mutableStateOf<List<MemoryStory>?>(null) }
    var activeStoryIndex by remember { mutableStateOf<Int?>(null) }
    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Memories & Stories",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                )
            }
            Text(
                text = "${stories.size} stories",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textMuted,
                    fontWeight = FontWeight.Medium
                )
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val horizontalPad = 20.dp
            val gap = 12.dp
            val exactThreeCardWidth = ((maxWidth - horizontalPad * 2 - gap * 2) / 3f).coerceAtLeast(96.dp)
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                itemsIndexed(stories, key = { _, story -> story.id }) { idx, story ->
                    MemoryStoryCard(
                        story = story,
                        cardWidth = exactThreeCardWidth,
                        onClick = {
                            activeSessionStories = stories
                            activeStoryIndex = idx
                        }
                    )
                }
            }
        }
    }

    val sessionStories = activeSessionStories
    val openIndex = activeStoryIndex
    if (sessionStories != null && openIndex != null && openIndex in sessionStories.indices) {
        MemoryStoryViewerModal(
            stories = sessionStories,
            initialStoryIndex = openIndex,
            onStoryCompleted = onMarkStoryWatched,
            onToggleFavorite = onToggleFavorite,
            onOpenPhoto = { photo, list ->
                activeStoryIndex = null
                activeSessionStories = null
                if (photo.isVideo && onOpenVideo != null) {
                    onOpenVideo(photo)
                } else {
                    onOpenInViewer(photo, list)
                }
            },
            onDismiss = {
                activeStoryIndex = null
                activeSessionStories = null
            }
        )
    }
}

@Composable
private fun MemoryStoryCard(
    story: MemoryStory,
    cardWidth: Dp = 126.dp,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(20.dp)
    val cover = story.coverItem
    val watched = story.isWatched
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    val watchedBorderColor = Color(0xFF52525B).copy(alpha = 0.6f)
    val badgeTextColor = if (watched) Color(0xFFA1A1AA) else Color.White
    val subtitleColor = if (watched) Color(0xFF71717A) else Color.White.copy(alpha = 0.78f)
    val titleColor = if (watched) Color(0xFFD4D4D8).copy(alpha = 0.85f) else Color.White

    val cardModifier = Modifier
        .width(cardWidth)
        .height((cardWidth * 1.32f).coerceIn(148.dp, 210.dp))
        .clip(cardShape)
        .background(Color(0xFF14161D))
        .let { base ->
            if (watched) {
                base.border(
                    width = 1.dp,
                    color = watchedBorderColor,
                    shape = cardShape
                )
            } else {
                base.border(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            story.accentColor.copy(alpha = 0.90f),
                            Color.White.copy(alpha = 0.34f)
                        )
                    ),
                    shape = cardShape
                )
            }
        }
        .clickable(onClick = onClick)

    Box(modifier = cardModifier) {
        if (cover != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(cover.uri)
                    .crossfade(true)
                    .size(420)
                    .build(),
                contentDescription = story.title,
                contentScale = ContentScale.Crop,
                colorFilter = if (watched) grayscaleFilter else null,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (watched) 0.65f else 1f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = if (watched) 0.32f else 0.20f),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = if (watched) 0.88f else 0.84f)
                    )
                )
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (watched) 0.66f else 0.56f))
                .border(
                    width = 1.dp,
                    color = if (watched) Color(0xFF71717A).copy(alpha = 0.65f) else story.accentColor.copy(alpha = 0.65f),
                    shape = CircleShape
                )
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                text = story.badge,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = badgeTextColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = story.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = titleColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = story.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = subtitleColor,
                    fontSize = 10.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MemoryStoryViewerModal(
    stories: List<MemoryStory>,
    initialStoryIndex: Int,
    onStoryCompleted: (String) -> Unit,
    onToggleFavorite: (Long) -> Unit = {},
    onOpenPhoto: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    var storyIdx by remember { mutableIntStateOf(initialStoryIndex.coerceIn(0, stories.lastIndex)) }
    var slideIdx by remember { mutableIntStateOf(0) }
    var slideProgress by remember { mutableFloatStateOf(0f) }
    var isHoldPaused by remember { mutableStateOf(false) }
    var isPausedByThreeFinger by remember { mutableStateOf(false) }
    var threeFingerStatusBadge by remember { mutableStateOf<String?>(null) }
    var isDraggingDown by remember { mutableStateOf(false) }
    val dragOffsetY = remember { Animatable(0f) }
    val isStoryPaused = isHoldPaused || isPausedByThreeFinger || isDraggingDown

    LaunchedEffect(threeFingerStatusBadge) {
        if (threeFingerStatusBadge != null) {
            delay(1100L)
            threeFingerStatusBadge = null
        }
    }
    var showShareBundleSheet by remember { mutableStateOf(false) }
    var customShareItems by remember { mutableStateOf<List<ScreenshotItem>?>(null) }
    var heartBurstToken by remember { mutableIntStateOf(0) }
    var heartBurstOriginInRoot by remember { mutableStateOf<Offset?>(null) }
    var likeButtonCenterInRoot by remember { mutableStateOf<Offset?>(null) }
    val localFavoriteOverrides = remember { mutableStateMapOf<Long, Boolean>() }

    val activeStory = stories[storyIdx]
    val activeItems = activeStory.items
    val currentPhoto = activeItems.getOrNull(slideIdx) ?: activeItems.firstOrNull()
    val isCurrentFavorite = currentPhoto?.let { localFavoriteOverrides[it.id] ?: it.isFavorite } == true

    fun markCompletedIfAtFinalSlide() {
        if (activeItems.isNotEmpty() && slideIdx >= activeItems.lastIndex) {
            onStoryCompleted(activeStory.id)
        }
    }

    fun dismissViewer() {
        markCompletedIfAtFinalSlide()
        onDismiss()
    }

    fun goNext() {
        if (slideIdx + 1 < activeItems.size) {
            slideIdx += 1
            slideProgress = 0f
        } else {
            onStoryCompleted(activeStory.id)
            if (storyIdx + 1 < stories.size) {
                storyIdx += 1
                slideIdx = 0
                slideProgress = 0f
            } else {
                onDismiss()
            }
        }
    }

    fun goPrev() {
        if (slideIdx > 0) {
            slideIdx -= 1
            slideProgress = 0f
        } else if (storyIdx > 0) {
            storyIdx -= 1
            slideIdx = 0
            slideProgress = 0f
        } else {
            slideProgress = 0f
        }
    }

    LaunchedEffect(storyIdx, slideIdx, isStoryPaused, showShareBundleSheet, customShareItems) {
        if (isStoryPaused || showShareBundleSheet || customShareItems != null) return@LaunchedEffect
        val tickMs = 50L
        val durationMs = 4_200L
        while (slideProgress < 1f) {
            delay(tickMs)
            if (!isStoryPaused) {
                slideProgress = (slideProgress + tickMs.toFloat() / durationMs.toFloat()).coerceAtMost(1f)
            }
        }
        goNext()
    }

    val scrimAlpha = (1f - (dragOffsetY.value / 900f)).coerceIn(0.35f, 1f)
    val contentScale = (1f - (dragOffsetY.value / 2200f)).coerceIn(0.88f, 1f)

    Dialog(
        onDismissRequest = ::dismissViewer,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var hasToggledThreeFinger = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 3 && !hasToggledThreeFinger) {
                                hasToggledThreeFinger = true
                                isPausedByThreeFinger = !isPausedByThreeFinger
                                threeFingerStatusBadge = if (isPausedByThreeFinger) "Paused" else "Resumed"
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (pressedCount == 0) {
                                hasToggledThreeFinger = false
                            }
                        }
                    }
                }
                .pointerInput(storyIdx, slideIdx, activeItems.size) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            isDraggingDown = true
                        },
                        onDragEnd = {
                            val currentOffset = dragOffsetY.value
                            if (currentOffset > 220f) {
                                coroutineScope.launch {
                                    dragOffsetY.animateTo(
                                        targetValue = size.height.toFloat().coerceAtLeast(1400f),
                                        animationSpec = tween(durationMillis = 180)
                                    )
                                    isDraggingDown = false
                                    dismissViewer()
                                }
                            } else {
                                coroutineScope.launch {
                                    dragOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                    isDraggingDown = false
                                }
                            }
                        },
                        onDragCancel = {
                            coroutineScope.launch {
                                dragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                )
                                isDraggingDown = false
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (dragAmount > 0f || dragOffsetY.value > 0f) {
                                change.consume()
                                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                coroutineScope.launch {
                                    dragOffsetY.snapTo(next)
                                }
                            }
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = dragOffsetY.value
                        scaleX = contentScale
                        scaleY = contentScale
                    }
                    .pointerInput(storyIdx, slideIdx, activeItems.size) {
                        detectTapGestures(
                            onPress = {
                                isHoldPaused = true
                                tryAwaitRelease()
                                isHoldPaused = false
                            },
                            onDoubleTap = { tapOffset ->
                                val item = currentPhoto ?: return@detectTapGestures
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                heartBurstOriginInRoot = tapOffset
                                heartBurstToken++
                                if (!(localFavoriteOverrides[item.id] ?: item.isFavorite)) {
                                    localFavoriteOverrides[item.id] = true
                                    onToggleFavorite(item.id)
                                }
                            },
                            onTap = { offset ->
                                if (offset.x < size.width * 0.34f) goPrev() else goNext()
                            }
                        )
                    }
            ) {
            if (currentPhoto != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(currentPhoto.uri)
                        .crossfade(true)
                        .build(),
                    contentDescription = currentPhoto.filename,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (currentPhoto.isVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                            .clickable {
                                markCompletedIfAtFinalSlide()
                                onOpenPhoto(currentPhoto, activeItems)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleOutline,
                            contentDescription = "Play video",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !isHoldPaused,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            activeItems.forEachIndexed { idx, _ ->
                                val barProgress = when {
                                    idx < slideIdx -> 1f
                                    idx == slideIdx -> slideProgress
                                    else -> 0f
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.28f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(barProgress)
                                            .fillMaxHeight()
                                            .background(Color.White)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = activeStory.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "${activeStory.subtitle} • ${slideIdx + 1}/${activeItems.size}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .clickable { dismissViewer() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Close story",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (currentPhoto != null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 22.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Like button (toggles active slide isFavorite immediately + shared HeartBurstOverlay)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .onGloballyPositioned { coords ->
                                        val pos = coords.positionInRoot()
                                        likeButtonCenterInRoot = Offset(
                                            pos.x + coords.size.width / 2f,
                                            pos.y + coords.size.height / 2f
                                        )
                                    }
                                    .clip(CircleShape)
                                    .background(Color(0xD9111218))
                                    .border(
                                        1.dp,
                                        if (isCurrentFavorite) Color(0xFFF43F5E).copy(alpha = 0.72f)
                                        else Color.White.copy(alpha = 0.25f),
                                        CircleShape
                                    )
                                    .clickable {
                                        val nextFav = !isCurrentFavorite
                                        localFavoriteOverrides[currentPhoto.id] = nextFav
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (nextFav) {
                                            heartBurstOriginInRoot = likeButtonCenterInRoot
                                            heartBurstToken++
                                        }
                                        onToggleFavorite(currentPhoto.id)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isCurrentFavorite) {
                                        Icons.Rounded.Favorite
                                    } else {
                                        Icons.Outlined.FavoriteBorder
                                    },
                                    contentDescription = if (isCurrentFavorite) "Unlike" else "Like",
                                    tint = if (isCurrentFavorite) Color(0xFFF43F5E) else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .height(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xD9111218))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .clickable {
                                        markCompletedIfAtFinalSlide()
                                        onOpenPhoto(currentPhoto, activeItems)
                                    }
                                    .padding(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.OpenInFull,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (currentPhoto.isVideo) "Watch Video" else "Open in Viewer",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }

                            // Share button (opens reusable SmartShareBundleSheet when story has >1 item)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xD9111218))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (com.example.photo.ui.components.SmartShareBundleFormatter.shouldShowBundleChooser(activeItems)) {
                                            showShareBundleSheet = true
                                        } else {
                                            customShareItems = listOf(currentPhoto)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share Story",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    if (showShareBundleSheet && currentPhoto != null) {
                        com.example.photo.ui.components.SmartShareBundleSheet(
                            groupTitle = activeStory.title,
                            currentItem = currentPhoto,
                            bundleItems = activeItems,
                            onShareSingle = { single ->
                                showShareBundleSheet = false
                                customShareItems = listOf(single)
                            },
                            onShareBundle = { bundle ->
                                showShareBundleSheet = false
                                customShareItems = bundle
                            },
                            onDismiss = { showShareBundleSheet = false }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = threeFingerStatusBadge != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.Center)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = threeFingerStatusBadge.orEmpty(),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }

            // Shared 4-stage kinetic Heart Burst animation (same as Photo & Video Viewer)
            HeartBurstOverlay(
                burstToken = heartBurstToken,
                burstOriginInRoot = heartBurstOriginInRoot,
                isFavorite = isCurrentFavorite,
                ambientLightEffectEnabled = true,
                onToggleFavoriteFromPill = {
                    currentPhoto?.let { item ->
                        val nextFav = !isCurrentFavorite
                        localFavoriteOverrides[item.id] = nextFav
                        onToggleFavorite(item.id)
                    }
                },
                showSettledPill = false
            )

            // Custom Glimpse Share Sheet (replaces direct QR popup in Memories & Stories)
            val shareCoordinator = com.example.photo.ui.components.LocalShareCoordinator.current
            val pendingShare = customShareItems
            if (!pendingShare.isNullOrEmpty()) {
                if (shareCoordinator != null) {
                    LaunchedEffect(pendingShare) {
                        shareCoordinator.openShare(pendingShare)
                        customShareItems = null
                    }
                } else {
                    val mappedItems = remember(pendingShare) {
                        pendingShare.map { item ->
                            SharedMomentItem(
                                uri = item.uri,
                                filename = item.filename,
                                mimeType = if (item.isVideo) "video/mp4" else "image/jpeg",
                                sizeBytes = item.sizeBytes
                            )
                        }
                    }
                    MomentQrShareDialog(
                        title = if (pendingShare.size == 1) pendingShare.first().filename else activeStory.title,
                        shareItems = mappedItems,
                        onDismiss = { customShareItems = null }
                    )
                }
            }
        }
        }
    }
}
