package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.viewer.GoogleLensLaunchResult
import com.example.photo.engine.viewer.GoogleLensLauncher
import com.example.photo.engine.viewer.LensComponentCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleLensLauncherTest {

    @Test
    fun selectBestLensCandidate_prefersStandaloneLensOverGoogleAppAndOtherApps() {
        val candidates = listOf(
            LensComponentCandidate("com.whatsapp", "com.whatsapp.ShareActivity", "WhatsApp"),
            LensComponentCandidate(
                GoogleLensLauncher.PACKAGE_GOOGLE_APP,
                "com.google.android.apps.gsa.staticplugins.opa.LensShareActivity",
                "Search image"
            ),
            LensComponentCandidate(
                GoogleLensLauncher.PACKAGE_GOOGLE_LENS,
                "com.google.vr.apps.ornament.app.lens.LensActivity",
                "Lens"
            )
        )

        val selected = GoogleLensLauncher.selectBestLensCandidate(candidates)
        assertEquals(GoogleLensLauncher.PACKAGE_GOOGLE_LENS, selected?.packageName)
        assertEquals("com.google.vr.apps.ornament.app.lens.LensActivity", selected?.activityName)
    }

    @Test
    fun selectBestLensCandidate_prefersGoogleAppLensOrSearchImageActivityWhenStandaloneMissing() {
        val candidates = listOf(
            LensComponentCandidate(
                GoogleLensLauncher.PACKAGE_GOOGLE_APP,
                "com.google.android.apps.search.GenericShareActivity",
                "Google"
            ),
            LensComponentCandidate(
                GoogleLensLauncher.PACKAGE_GOOGLE_APP,
                "com.google.android.apps.search.lens.LensShareEntryActivity",
                "Search image"
            )
        )

        val selected = GoogleLensLauncher.selectBestLensCandidate(candidates)
        assertEquals(GoogleLensLauncher.PACKAGE_GOOGLE_APP, selected?.packageName)
        assertEquals("com.google.android.apps.search.lens.LensShareEntryActivity", selected?.activityName)
    }

    @Test
    fun selectBestLensCandidate_returnsNullWhenNeitherLensNorGoogleAppInstalled() {
        val candidates = listOf(
            LensComponentCandidate("com.instagram.android", "com.instagram.Share", "Instagram"),
            LensComponentCandidate("org.telegram.messenger", "org.telegram.ui.LaunchActivity", "Telegram")
        )

        assertNull(GoogleLensLauncher.selectBestLensCandidate(candidates))
        assertNull(GoogleLensLauncher.selectBestLensCandidate(emptyList()))
    }

    @Test
    fun launchResultFlagsAndRegistryEntry_matchSpec() {
        assertTrue(GoogleLensLaunchResult.LAUNCHED_DIRECT.isLaunched)
        assertTrue(GoogleLensLaunchResult.LAUNCHED_CHOOSER.isLaunched)
        assertFalse(GoogleLensLaunchResult.UNAVAILABLE.isLaunched)
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v6.8.0" && it.title.contains("Direct Google Lens Launch", ignoreCase = true)
            }
        )
    }
}
