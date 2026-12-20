package com.example.photo

import com.example.photo.engine.cloud.GoogleAccountTokenVault
import com.example.photo.ui.screens.cloud.CloudSetupGuideCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSetupGuideTest {

    @Test
    fun `CloudSetupGuideCatalog contains all 7 sequential Google Auth Platform steps`() {
        val steps = CloudSetupGuideCatalog.steps
        assertEquals(7, steps.size)
        assertEquals((1..7).toList(), steps.map { it.stepNumber })

        assertEquals("Create Google Cloud Project", steps[0].title)
        assertEquals("Open Console ↗", steps[0].actionLabel)
        assertEquals("https://console.cloud.google.com/", steps[0].actionUrl)

        assertTrue(steps[1].body.contains("Google Photos Picker API"))
        assertTrue(steps[2].consolePath.contains("Branding"))
        assertTrue(steps[3].consolePath.contains("Audience"))
        assertTrue(steps[3].body.contains("Test users"))
        assertTrue(steps[4].consolePath.contains("Data Access"))
        assertTrue(steps[4].body.contains("photospicker.mediaitems.readonly"))
        assertTrue(steps[5].consolePath.contains("Clients"))
        assertTrue(steps[5].body.contains("com.example.photo"))
        assertTrue(steps[6].body.contains("Verify & Save"))
    }

    @Test
    fun `GoogleAccountTokenVault validates OAuth client IDs accurately`() {
        assertTrue(
            GoogleAccountTokenVault.isValidOAuthClientId(
                "  1234567890-abcdef.apps.googleusercontent.com  "
            )
        )
        assertFalse(GoogleAccountTokenVault.isValidOAuthClientId(""))
        assertFalse(GoogleAccountTokenVault.isValidOAuthClientId("short.apps.googleusercontent.com"))
        assertFalse(
            GoogleAccountTokenVault.isValidOAuthClientId(
                "1234567890\tabc.apps.googleusercontent.com"
            )
        )
        assertFalse(GoogleAccountTokenVault.isValidOAuthClientId("not-a-google-client-id.com"))
    }

    @Test
    fun `GoogleAccountTokenVault saves and clears OAuth Client ID without Cloud API Key`() {
        val store = object : com.example.photo.engine.cloud.VaultBackingStore {
            private val map = linkedMapOf<String, String>()
            override fun putString(key: String, value: String?) {
                if (value == null) map.remove(key) else map[key] = value
            }
            override fun getString(key: String): String? = map[key]
            override fun remove(key: String) { map.remove(key) }
        }
        val vault = GoogleAccountTokenVault(store)
        vault.saveCustomOAuthClientId("  9988776655-client.apps.googleusercontent.com  ")
        assertEquals("9988776655-client.apps.googleusercontent.com", vault.getCustomOAuthClientId())
        assertTrue(vault.hasValidCustomClientId())

        vault.clearCustomCredentials()
        assertFalse(vault.hasValidCustomClientId())
        assertEquals(null, vault.getCustomOAuthClientId())
    }
}
