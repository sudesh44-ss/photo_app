package com.example.photo

import android.content.Intent
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.security.RecentsStealthController
import com.example.photo.navigation.MainTab
import com.example.photo.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentsStealthControllerTest {

    @Test
    fun shouldStealthExcludeFromRecents_handlesGlobalAndVaultAutoHidePolicies() {
        assertFalse(
            RecentsStealthController.shouldStealthExcludeFromRecents(
                hideFromRecentsEnabled = false,
                autoHideVaultInRecents = true,
                isInVaultSession = false
            )
        )
        assertTrue(
            RecentsStealthController.shouldStealthExcludeFromRecents(
                hideFromRecentsEnabled = true,
                autoHideVaultInRecents = false,
                isInVaultSession = false
            )
        )
        assertTrue(
            RecentsStealthController.shouldStealthExcludeFromRecents(
                hideFromRecentsEnabled = false,
                autoHideVaultInRecents = true,
                isInVaultSession = true
            )
        )
        assertFalse(
            RecentsStealthController.shouldStealthExcludeFromRecents(
                hideFromRecentsEnabled = false,
                autoHideVaultInRecents = false,
                isInVaultSession = true
            )
        )
    }

    @Test
    fun isVaultSessionActive_detectsVaultScreensAndNestedVaultViewerOrPlayer() {
        val home = Screen.TabScreen(MainTab.HOME)
        assertFalse(RecentsStealthController.isVaultSessionActive(listOf(home), home))

        assertTrue(
            RecentsStealthController.isVaultSessionActive(
                listOf(home, Screen.HiddenPhotos),
                Screen.HiddenPhotos
            )
        )
        assertTrue(
            RecentsStealthController.isVaultSessionActive(
                listOf(home, Screen.HiddenFolders, Screen.Viewer(99L)),
                Screen.Viewer(99L)
            )
        )
        assertTrue(
            RecentsStealthController.isVaultSessionActive(
                listOf(home),
                Screen.VideoPlayer(
                    uriString = "content://media/external/video/media/7",
                    title = "secret.mp4",
                    isPrivateVaultPlayback = true
                )
            )
        )
    }

    @Test
    fun needsTaskComponentSwitch_comparesNormalAndStealthActivityComponents() {
        assertTrue(
            RecentsStealthController.needsTaskComponentSwitch(
                currentComponentClassName = RecentsStealthController.NORMAL_ACTIVITY_CLASS,
                shouldExcludeFromRecents = true
            )
        )
        assertFalse(
            RecentsStealthController.needsTaskComponentSwitch(
                currentComponentClassName = RecentsStealthController.STEALTH_ACTIVITY_CLASS,
                shouldExcludeFromRecents = true
            )
        )
        assertTrue(
            RecentsStealthController.needsTaskComponentSwitch(
                currentComponentClassName = RecentsStealthController.STEALTH_ACTIVITY_CLASS,
                shouldExcludeFromRecents = false
            )
        )
        assertFalse(
            RecentsStealthController.needsTaskComponentSwitch(
                currentComponentClassName = RecentsStealthController.NORMAL_ACTIVITY_CLASS,
                shouldExcludeFromRecents = false
            )
        )
    }

    @Test
    fun buildRelaunchFlags_includesExcludeFromRecentsOnlyWhenStealthActive() {
        val stealthFlags = RecentsStealthController.buildRelaunchFlags(shouldExcludeFromRecents = true)
        assertTrue((stealthFlags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((stealthFlags and Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0)
        assertTrue((stealthFlags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS) != 0)

        val normalFlags = RecentsStealthController.buildRelaunchFlags(shouldExcludeFromRecents = false)
        assertTrue((normalFlags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((normalFlags and Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0)
        assertTrue((normalFlags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS) == 0)
    }

    @Test
    fun mapScreenToStealthRoute_mapsPrivacyAndVaultRoutes() {
        assertEquals(
            RecentsStealthController.ROUTE_PRIVACY_SETTINGS,
            RecentsStealthController.mapScreenToStealthRoute(Screen.SettingsSectionDetail("privacy"))
        )
        assertEquals(
            RecentsStealthController.ROUTE_HIDDEN_FOLDERS,
            RecentsStealthController.mapScreenToStealthRoute(Screen.HiddenFolders)
        )
        assertEquals(
            RecentsStealthController.ROUTE_HIDDEN_PHOTOS,
            RecentsStealthController.mapScreenToStealthRoute(Screen.HiddenPhotos)
        )
        assertEquals(
            RecentsStealthController.ROUTE_HIDDEN_VIDEOS,
            RecentsStealthController.mapScreenToStealthRoute(Screen.HiddenVideos)
        )
        assertNull(
            RecentsStealthController.mapScreenToStealthRoute(Screen.SettingsSectionDetail("appearance"))
        )
    }

    @Test
    fun developmentRegistry_containsHideFromRecentsAliasFixEntry() {
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v6.3.0" && it.title.contains("Hide from Recents", ignoreCase = true)
            }
        )
    }
}
