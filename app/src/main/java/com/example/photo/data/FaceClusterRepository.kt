package com.example.photo.data

import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

const val NEW_FACE_BADGE_WINDOW_MS = 3L * 24L * 60L * 60L * 1000L // 259,200,000 ms (72 hours)

fun isFaceClusterWithinThreeDays(
    createdAt: Long,
    nowMillis: Long = System.currentTimeMillis()
): Boolean {
    return createdAt > 0L && (nowMillis - createdAt) in 0L until NEW_FACE_BADGE_WINDOW_MS
}

fun findDuplicateNamedCluster(
    clusters: List<PersonCluster>,
    candidateName: String?,
    excludePersonId: Long
): PersonCluster? {
    val normalized = candidateName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return clusters.firstOrNull { cand ->
        cand.personId != excludePersonId &&
            !cand.name.isNullOrBlank() &&
            cand.name.trim().lowercase() == normalized
    }
}

data class PersonCluster(
    val personId: Long,
    val name: String?,
    val avatarPath: String = "",
    val photoCount: Int = 0,
    val items: List<ScreenshotItem> = emptyList(),
    val id: String = "person_$personId",
    val customSortOrder: Int = Int.MAX_VALUE,
    val customFeatureMediaUri: String? = null,
    val hideFromMemories: Boolean = false,
    val memoryPreference: MemoryPreference = if (hideFromMemories) MemoryPreference.BLOCKED else MemoryPreference.DEFAULT,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val maleVotes: Int = 0,
    val femaleVotes: Int = 0,
    val createdAt: Long = 0L,
    val isCurrentUser: Boolean = false
) {
    fun isWithinThreeDays(nowMillis: Long = System.currentTimeMillis()): Boolean =
        isFaceClusterWithinThreeDays(createdAt = createdAt, nowMillis = nowMillis)

    val effectiveAvatarPath: String
        get() = customFeatureMediaUri?.takeIf { it.isNotBlank() } ?: avatarPath

    val displayName: String
        get() = formatPersonDisplayLabel(name, isCurrentUser)

    val isNamed: Boolean
        get() = !stripMeSuffix(name).isNullOrBlank() &&
            !stripMeSuffix(name).equals("Me", ignoreCase = true)

    val coverItem: ScreenshotItem?
        get() = items.firstOrNull()

    val count: Int
        get() = if (items.isNotEmpty()) items.size else photoCount
}

data class FaceReviewSuggestionUi(
    val suggestionId: Long,
    val sourcePerson: PersonCluster,
    val targetPerson: PersonCluster,
    val similarity: Float,
    val margin: Float
)

data class AppearanceSubCluster(
    val subClusterId: String,
    val label: String,
    val items: List<ScreenshotItem>
) {
    val count: Int get() = items.size
}

/**
 * Lightweight optional Look / Outfit session grouping inside a unified person profile.
 * Separates distinct capture/look sessions (> 4h timestamp gap or distinct scene/appearance tags)
 * into sub-clusters for quick filtering WITHOUT ever splitting the main [PersonCluster].
 */
fun computeAppearanceSubClusters(
    photos: List<ScreenshotItem>,
    sessionGapMs: Long = 4L * 60L * 60L * 1000L
): List<AppearanceSubCluster> {
    if (photos.isEmpty()) return emptyList()
    val chronological = photos.sortedBy { it.dateAdded.takeIf { ts -> ts > 0L } ?: it.dateModified }
    val groups = mutableListOf<MutableList<ScreenshotItem>>()

    for (photo in chronological) {
        val ts = photo.dateAdded.takeIf { it > 0L } ?: photo.dateModified
        val currentGroup = groups.lastOrNull()
        if (currentGroup == null) {
            groups += mutableListOf(photo)
            continue
        }
        val prev = currentGroup.last()
        val prevTs = prev.dateAdded.takeIf { it > 0L } ?: prev.dateModified
        val timeGap = kotlin.math.abs(ts - prevTs)
        val prevTopic = prev.topic?.trim()?.lowercase().orEmpty()
        val curTopic = photo.topic?.trim()?.lowercase().orEmpty()
        val clearTopicShift = prevTopic.isNotBlank() && curTopic.isNotBlank() &&
            prevTopic != curTopic && timeGap > 30L * 60L * 1000L
        if (timeGap > sessionGapMs || clearTopicShift) {
            groups += mutableListOf(photo)
        } else {
            currentGroup += photo
        }
    }

    if (groups.size <= 1) {
        return listOf(
            AppearanceSubCluster(
                subClusterId = "look_1",
                label = "Look 1",
                items = photos
            )
        )
    }

    // Order largest/most prominent looks first while keeping photo order newest-first
    return groups
        .sortedByDescending { it.size }
        .mapIndexed { idx, list ->
            val sortedItems = list.sortedByDescending { it.dateAdded.takeIf { ts -> ts > 0L } ?: it.dateModified }
            AppearanceSubCluster(
                subClusterId = "look_${idx + 1}",
                label = "Look ${idx + 1}",
                items = sortedItems
            )
        }
}

/**
 * Sorts visible face clusters strictly by:
 * 1. Named clusters first (`!name.isNullOrBlank()`)
 * 2. User's custom drag arrangement (`customSortOrder ASC`)
 * 3. Photo count descending (`photoCount DESC`)
 */
fun sortPersonClusters(clusters: List<PersonCluster>): List<PersonCluster> {
    return clusters.sortedWith(
        compareBy<PersonCluster> { if (it.isCurrentUser) 0 else 1 }
            .thenBy { if (it.isNamed) 0 else 1 }
            .thenBy { it.customSortOrder }
            .thenByDescending { it.photoCount }
    )
}

/**
 * Sorts all People clusters alphabetically by name (`A -> Z`, case-insensitive) with
 * pinned `My Face` kept first and unnamed ("Add name") clusters grouped at the bottom.
 */
fun sortPersonClustersAlphabetically(clusters: List<PersonCluster>): List<PersonCluster> {
    val sorted = clusters.sortedWith(
        compareBy<PersonCluster> { if (it.isCurrentUser) 0 else 1 }
            .thenBy { if (it.isNamed && !it.displayName.equals("Add name", ignoreCase = true)) 0 else 1 }
            .thenBy {
                if (it.isNamed) it.name!!.trim().lowercase(java.util.Locale.ROOT) else "~"
            }
            .thenByDescending { it.photoCount }
            .thenBy { it.personId }
    )
    return sorted.mapIndexed { idx, cluster ->
        cluster.copy(customSortOrder = idx)
    }
}

private val MY_FACE_SEARCH_QUERIES = setOf(
    "me",
    "my photo",
    "my photos",
    "my pic",
    "my pics",
    "meri photo",
    "meri photos"
)

fun isSelfieMyFaceSearchQuery(query: String): Boolean {
    val normalized = query.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
    return normalized in MY_FACE_SEARCH_QUERIES
}

fun resolveMyFaceCluster(
    clusters: List<PersonCluster>,
    myFaceClusterId: Long?
): PersonCluster? {
    return clusters.firstOrNull { it.isCurrentUser }
        ?: myFaceClusterId?.takeIf { it > 0L }?.let { id -> clusters.firstOrNull { it.personId == id } }
}

/**
 * Splits `clusters` into the permanently pinned `My Face` cluster (or null when unset)
 * and the remaining non-pinned clusters filtered by `filterPredicate`, guaranteeing zero duplicates
 * and preserving Slot #1 independence from active `All`/`Male`/`Female` filters.
 */
fun partitionMyFaceAndFilteredClusters(
    clusters: List<PersonCluster>,
    myFaceClusterId: Long?,
    filterPredicate: (PersonCluster) -> Boolean = { true }
): Pair<PersonCluster?, List<PersonCluster>> {
    val pinned = resolveMyFaceCluster(clusters, myFaceClusterId)
    val pinnedId = pinned?.personId
    val remaining = clusters.filter { cluster ->
        cluster.personId != pinnedId && filterPredicate(cluster)
    }
    return pinned to remaining
}

fun resolveSearchMatchingPeople(
    query: String,
    clusters: List<PersonCluster>,
    myFaceClusterId: Long?
): List<PersonCluster> {
    val q = query.trim()
    if (q.isBlank()) return emptyList()
    val myFace = if (isSelfieMyFaceSearchQuery(q)) resolveMyFaceCluster(clusters, myFaceClusterId) else null
    val namedMatches = clusters.filter { person ->
        person.personId != myFace?.personId &&
            !person.name.isNullOrBlank() &&
            person.name.contains(q, ignoreCase = true)
    }
    return if (myFace != null) listOf(myFace) + namedMatches else namedMatches
}

/**
 * Reorders a named face cluster strictly within the named prefix (`0 until namedCount`),
 * preventing any named cluster from being dropped into the unnamed ("Add name") section.
 */
fun reorderNamedPersonClusters(
    clusters: List<PersonCluster>,
    fromIndex: Int,
    toIndex: Int
): List<PersonCluster> {
    val sorted = sortPersonClusters(clusters)
    val namedCount = sorted.count { it.isNamed }
    if (namedCount <= 1 || fromIndex !in 0 until namedCount) return sorted
    val clampedTarget = toIndex.coerceIn(0, namedCount - 1)
    if (fromIndex == clampedTarget) return sorted

    val mutable = sorted.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(clampedTarget, moved)
    for (idx in 0 until namedCount) {
        mutable[idx] = mutable[idx].copy(customSortOrder = idx)
    }
    return mutable
}

/**
 * Reorders any cluster (named within named prefix, or unnamed within unnamed suffix)
 * while maintaining the named-before-unnamed invariant and contiguous `customSortOrder`.
 */
fun reorderPersonClustersWithinSection(
    clusters: List<PersonCluster>,
    fromIndex: Int,
    toIndex: Int
): List<PersonCluster> {
    if (fromIndex !in clusters.indices || toIndex !in clusters.indices || fromIndex == toIndex) {
        return clusters
    }
    val namedCount = clusters.count { it.isNamed }
    val movingNamed = clusters[fromIndex].isNamed
    val sectionRange = if (movingNamed) {
        0 until namedCount
    } else {
        namedCount until clusters.size
    }
    if (fromIndex !in sectionRange) return clusters
    val clampedTarget = toIndex.coerceIn(sectionRange.first, sectionRange.last)
    if (fromIndex == clampedTarget) return clusters

    val mutable = clusters.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(clampedTarget, moved)
    for (idx in mutable.indices) {
        mutable[idx] = mutable[idx].copy(customSortOrder = idx)
    }
    return mutable
}

/**
 * Merges a potentially filtered subset reorder (e.g. Male-only view in People screen)
 * back into the full cluster list without colliding `customSortOrder` across hidden items.
 */
fun mergeFilteredReorderIntoAllClusters(
    allSortedClusters: List<PersonCluster>,
    reorderedSubset: List<PersonCluster>
): List<Long> {
    if (reorderedSubset.isEmpty()) return emptyList()
    if (reorderedSubset.size == allSortedClusters.size) {
        return reorderedSubset.map { it.personId }
    }
    val subsetIds = reorderedSubset.map { it.personId }.toSet()
    val iterator = reorderedSubset.iterator()
    return allSortedClusters.map { item ->
        if (item.personId in subsetIds && iterator.hasNext()) {
            iterator.next().personId
        } else {
            item.personId
        }
    }
}

/**
 * Reactive repository holding on-device detected & named People clusters.
 */
class FaceClusterRepository {
    private val _clusters = MutableStateFlow<List<PersonCluster>>(emptyList())
    val clusters: StateFlow<List<PersonCluster>> = _clusters.asStateFlow()

    private val _reviewSuggestions = MutableStateFlow<List<FaceReviewSuggestionUi>>(emptyList())
    val reviewSuggestions: StateFlow<List<FaceReviewSuggestionUi>> = _reviewSuggestions.asStateFlow()

    fun updateClusters(clusters: List<PersonCluster>) {
        _clusters.value = sortPersonClusters(clusters)
    }

    fun updateReviewSuggestions(suggestions: List<FaceReviewSuggestionUi>) {
        _reviewSuggestions.value = suggestions
    }

    /**
     * Optimistically updates cluster custom sort order synchronously on the caller's thread
     * before SQLite writes finish, eliminating any UI snap-back frame on drag release.
     */
    fun applyCustomSortOrder(orderedPersonIds: List<Long>) {
        if (orderedPersonIds.isEmpty()) return
        val orderMap = HashMap<Long, Int>(orderedPersonIds.size)
        orderedPersonIds.forEachIndexed { index, id -> orderMap[id] = index }
        val updated = _clusters.value.map { cluster ->
            val newOrder = orderMap[cluster.personId]
            if (newOrder != null) {
                cluster.copy(customSortOrder = newOrder)
            } else {
                cluster
            }
        }
        _clusters.value = sortPersonClusters(updated)
    }

    fun observeClustersByMemoryPreference(pref: MemoryPreference): Flow<List<PersonCluster>> =
        clusters.map { list -> list.filter { it.memoryPreference == pref } }

    fun renamePerson(personId: Long, newName: String?) {
        val clean = newName?.trim()?.takeIf { it.isNotEmpty() }
        val maxOrder = _clusters.value
            .filter { it.isNamed && it.customSortOrder < Int.MAX_VALUE }
            .maxOfOrNull { it.customSortOrder } ?: -1
        val updated = _clusters.value.map { cluster ->
            if (cluster.personId == personId) {
                val nextOrder = when {
                    clean == null -> Int.MAX_VALUE
                    !cluster.isNamed || cluster.customSortOrder == Int.MAX_VALUE -> maxOrder + 1
                    else -> cluster.customSortOrder
                }
                cluster.copy(name = clean, customSortOrder = nextOrder)
            } else {
                cluster
            }
        }
        _clusters.value = sortPersonClusters(updated)
    }
}

/**
 * Strips any accidental trailing `"(Me)"` suffix before saving or re-formatting a cluster name.
 */
fun stripMeSuffix(rawName: String?): String {
    if (rawName.isNullOrBlank()) return ""
    return rawName.trim()
        .replace(Regex("""(?i)(?:\s*\(me\))+$"""), "")
        .trim()
}

/**
 * Formats person labels cleanly across Collections, People & Pets, and PersonDetail:
 * - Self (`isCurrentUser == true`) + custom name -> `"Sudesh (Me)"`
 * - Self (`isCurrentUser == true`) without custom name -> `"Me"`
 * - Others -> raw name or `"Add name"`
 */
fun formatPersonDisplayLabel(rawName: String?, isCurrentUser: Boolean): String {
    val clean = stripMeSuffix(rawName)
    if (isCurrentUser) {
        return if (clean.isNotEmpty() && !clean.equals("Me", ignoreCase = true)) {
            "$clean (Me)"
        } else {
            "Me"
        }
    }
    return clean.ifBlank { "Add name" }
}
