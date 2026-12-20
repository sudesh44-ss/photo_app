package com.example.photo

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.ui.screens.home.shouldShowOnboardingEmptyState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StartupOnboardingAndSplashRoutingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun userPreferencesDefaultsFalseAndPersistsTrueAcrossInstances() = runBlocking {
        val prefsFile = File(tempFolder.root, "user_preferences.preferences_pb")
        val job1 = Job()
        val scope1 = CoroutineScope(job1 + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(
            scope = scope1,
            produceFile = { prefsFile }
        )
        val repo1 = UserPreferencesRepository(ds1)
        assertFalse(repo1.getHasCompletedInitialScan())
        assertFalse(repo1.hasCompletedInitialScanFlow.first())

        repo1.setHasCompletedInitialScan(true)
        assertTrue(repo1.getHasCompletedInitialScan())
        assertTrue(repo1.hasCompletedInitialScanFlow.first())
        job1.cancelAndJoin()
        delay(50)

        // Reload DataStore from disk to confirm durability across cold restarts
        val job2 = Job()
        val scope2 = CoroutineScope(job2 + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(
            scope = scope2,
            produceFile = { prefsFile }
        )
        val repo2 = UserPreferencesRepository(ds2)
        assertTrue(repo2.getHasCompletedInitialScan())
        job2.cancelAndJoin()
    }

    @Test
    fun onboardingShownStrictlyForTrueFirstTimeEmptyInstallAfterLoadCompletes() {
        // Never show while initial load is incomplete (Splash Screen covers startup)
        assertFalse(
            shouldShowOnboardingEmptyState(
                isInitialLoadComplete = false,
                hasCompletedInitialScan = false,
                totalIndexedCount = 0
            )
        )

        // Fresh install, load complete, never scanned, 0 indexed images -> show Start Device Scan
        assertTrue(
            shouldShowOnboardingEmptyState(
                isInitialLoadComplete = true,
                hasCompletedInitialScan = false,
                totalIndexedCount = 0
            )
        )

        // Existing scan completed -> NEVER show Start Device Scan even if 0 visible items
        assertFalse(
            shouldShowOnboardingEmptyState(
                isInitialLoadComplete = true,
                hasCompletedInitialScan = true,
                totalIndexedCount = 0
            )
        )

        // Upgrade migration: indexed images exist (> 0) -> NEVER show Start Device Scan
        assertFalse(
            shouldShowOnboardingEmptyState(
                isInitialLoadComplete = true,
                hasCompletedInitialScan = false,
                totalIndexedCount = 42
            )
        )
    }

    @Test
    fun splashLogoAndInsetDrawableResourcesAreLinked() {
        assertTrue(R.drawable.splash_logo_custom != 0)
        assertTrue(R.drawable.splash_icon_inset != 0)
        assertTrue(R.drawable.splash_logo_custom != R.drawable.splash_icon_inset)
    }
}
