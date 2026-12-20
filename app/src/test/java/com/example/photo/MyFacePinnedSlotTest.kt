package com.example.photo

import com.example.photo.data.PersonCluster
import com.example.photo.data.isSelfieMyFaceSearchQuery
import com.example.photo.data.partitionMyFaceAndFilteredClusters
import com.example.photo.data.resolveMyFaceCluster
import com.example.photo.data.resolveSearchMatchingPeople
import com.example.photo.data.sortPersonClusters
import com.example.photo.data.sortPersonClustersAlphabetically
import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyFacePinnedSlotTest {

    private val alice = PersonCluster(
        personId = 1L,
        name = "Alice",
        photoCount = 80,
        customSortOrder = 0,
        gender = FaceGender.FEMALE
    )
    private val bob = PersonCluster(
        personId = 2L,
        name = "Bob",
        photoCount = 60,
        customSortOrder = 1,
        gender = FaceGender.MALE
    )
    private val meUnNamed = PersonCluster(
        personId = 3L,
        name = null,
        photoCount = 25,
        customSortOrder = Int.MAX_VALUE,
        gender = FaceGender.MALE,
        isCurrentUser = true
    )
    private val unnamedOther = PersonCluster(
        personId = 4L,
        name = null,
        photoCount = 12,
        customSortOrder = Int.MAX_VALUE,
        gender = FaceGender.FEMALE
    )

    @Test
    fun `database version is bumped to v49 for lossless is_current_user migration`() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 49)
    }

    @Test
    fun `sortPersonClusters and sortPersonClustersAlphabetically pin current user first`() {
        val sorted = sortPersonClusters(listOf(alice, bob, meUnNamed, unnamedOther))
        assertEquals(3L, sorted.first().personId)
        assertEquals("Me", sorted.first().displayName)

        val alpha = sortPersonClustersAlphabetically(listOf(alice, bob, meUnNamed, unnamedOther))
        assertEquals(3L, alpha.first().personId)
    }

    @Test
    fun `partitionMyFaceAndFilteredClusters stays pinned across gender filters and avoids duplicates`() {
        val clusters = listOf(alice, bob, meUnNamed, unnamedOther)

        val (pinnedFemaleFilter, femaleRemaining) = partitionMyFaceAndFilteredClusters(
            clusters = clusters,
            myFaceClusterId = 3L,
            filterPredicate = { it.gender == FaceGender.FEMALE }
        )
        assertNotNull(pinnedFemaleFilter)
        assertEquals(3L, pinnedFemaleFilter!!.personId)
        assertFalse(femaleRemaining.any { it.personId == 3L })
        assertEquals(listOf(1L, 4L), femaleRemaining.map { it.personId })

        val (pinnedMaleFilter, maleRemaining) = partitionMyFaceAndFilteredClusters(
            clusters = clusters,
            myFaceClusterId = 3L,
            filterPredicate = { it.gender == FaceGender.MALE }
        )
        assertEquals(3L, pinnedMaleFilter!!.personId)
        assertEquals(listOf(2L), maleRemaining.map { it.personId })
    }

    @Test
    fun `unpinned state returns null myFaceCluster and keeps all people in grid`() {
        val plainMe = meUnNamed.copy(isCurrentUser = false)
        val (pinned, remaining) = partitionMyFaceAndFilteredClusters(
            clusters = listOf(alice, bob, plainMe),
            myFaceClusterId = null
        )
        assertNull(pinned)
        assertEquals(listOf(1L, 2L, 3L), remaining.map { it.personId })
    }

    @Test
    fun `resolveSearchMatchingPeople resolves me, my photos, my pics, and meri photos to My Face`() {
        assertTrue(isSelfieMyFaceSearchQuery("me"))
        assertTrue(isSelfieMyFaceSearchQuery("  MY PHOTOS "))
        assertTrue(isSelfieMyFaceSearchQuery("My Pics"))
        assertTrue(isSelfieMyFaceSearchQuery("meri photos"))
        assertFalse(isSelfieMyFaceSearchQuery("alice"))

        val clusters = listOf(alice, bob, meUnNamed)
        assertEquals(listOf(3L), resolveSearchMatchingPeople("me", clusters, 3L).map { it.personId })
        assertEquals(listOf(3L), resolveSearchMatchingPeople("my photos", clusters, 3L).map { it.personId })
        assertEquals(listOf(3L), resolveSearchMatchingPeople("my pics", clusters, 3L).map { it.personId })
        assertEquals(listOf(3L), resolveSearchMatchingPeople("meri photos", clusters, 3L).map { it.personId })
        assertEquals(listOf(1L), resolveSearchMatchingPeople("ali", clusters, 3L).map { it.personId })

        val namedMe = meUnNamed.copy(name = "Sudesh", isCurrentUser = false)
        assertNotNull(resolveMyFaceCluster(listOf(alice, namedMe), 3L))
        assertEquals("Sudesh", resolveMyFaceCluster(listOf(alice, namedMe), 3L)?.displayName)
    }

    @Test
    fun `development registry records v8_6_0 My Face entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.6.0" }
        assertNotNull(entry)
    }
}
