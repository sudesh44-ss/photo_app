package com.example.photo.engine.cloud

import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudPhotosPickerHardeningTest {

    @Test
    fun pickerUriValidation_acceptsHttpsAndRejectsMalformedOrNonHttps() {
        assertTrue(GooglePhotosPickerRepository.isValidHttpsPickerUri("https://photospicker.google.com/picker/abc123"))
        assertEquals(
            "https://photospicker.google.com/picker/abc123/autoclose",
            GooglePhotosPickerRepository.buildPickerLaunchUriString("https://photospicker.google.com/picker/abc123/")
        )
        assertEquals(
            "https://photospicker.google.com/picker/abc123/autoclose",
            GooglePhotosPickerRepository.buildPickerLaunchUriString("https://photospicker.google.com/picker/abc123/autoclose")
        )

        assertFalse(GooglePhotosPickerRepository.isValidHttpsPickerUri(null))
        assertFalse(GooglePhotosPickerRepository.isValidHttpsPickerUri(""))
        assertFalse(GooglePhotosPickerRepository.isValidHttpsPickerUri("http://insecure.example.com"))
        assertFalse(GooglePhotosPickerRepository.isValidHttpsPickerUri("javascript:alert(1)"))
        assertNull(GooglePhotosPickerRepository.buildPickerLaunchUriString("not a uri"))
    }

    @Test
    fun pickerSessionJson_handlesValidMalformedAndNullBodiesSafely() {
        val validJson = """
            {
              "id": "session-42",
              "pickerUri": "https://photospicker.google.com/s/42",
              "pollingConfig": { "pollInterval": "2.5s" }
            }
        """.trimIndent()
        val parsed = GooglePhotosPickerRepository.parsePickerSessionJson(validJson)
        assertNotNull(parsed)
        assertEquals("session-42", parsed?.sessionId)
        assertEquals("https://photospicker.google.com/s/42", parsed?.pickerUri)
        assertEquals(2500L, parsed?.pollingIntervalMs)

        // Malformed / missing / non-https URI must return null cleanly instead of throwing
        assertNull(GooglePhotosPickerRepository.parsePickerSessionJson("{not valid json"))
        assertNull(GooglePhotosPickerRepository.parsePickerSessionJson("""{"id":"only-id"}"""))
        assertNull(GooglePhotosPickerRepository.parsePickerSessionJson("""{"id":"s1","pickerUri":"http://bad"}"""))
        assertNull(GooglePhotosPickerRepository.parsePickerSessionJson(null))
    }

    @Test
    fun pickerMediaItemsUrl_encodesSessionAndPageToken() {
        val url1 = GooglePhotosPickerRepository.buildPickerMediaItemsUrl("sess/123+abc")
        assertTrue(url1.startsWith("https://photospicker.googleapis.com/v1/mediaItems?sessionId="))
        assertTrue(url1.contains("pageSize=100"))
        assertFalse(url1.contains("pageToken="))

        val url2 = GooglePhotosPickerRepository.buildPickerMediaItemsUrl("s1", pageToken = "next page=1", pageSize = 250)
        assertTrue(url2.contains("pageSize=100"))
        assertTrue(url2.contains("pageToken=next+page%3D1"))
    }

    @Test
    fun parsePickerMediaItemsJson_safelyHandlesMissingNullAndPartialEntries() {
        val raw = """
            {
              "mediaItems": [
                {
                  "id": "item-1",
                  "createTime": "2026-06-01T10:15:30Z",
                  "mediaFile": {
                    "baseUrl": "https://lh3.googleusercontent.com/abc",
                    "mimeType": null,
                    "filename": null,
                    "mediaFileMetadata": { "width": 1920, "height": 1080 }
                  }
                },
                {
                  "id": "missing-media-file"
                },
                {
                  "id": "",
                  "mediaFile": { "baseUrl": "https://lh3.googleusercontent.com/ignored" }
                }
              ],
              "nextPageToken": "page-2"
            }
        """.trimIndent()

        val (items, nextToken) = GooglePhotosPickerRepository.parsePickerMediaItemsJson(
            rawBody = raw,
            ownerSubId = "sub_1",
            sessionId = "sess_1",
            fetchedAt = 123456L
        )
        assertEquals(1, items.size)
        assertEquals("item-1", items[0].mediaItemId)
        assertEquals("image/jpeg", items[0].mimeType)
        assertEquals("IMG_item-1.jpg", items[0].filename)
        assertEquals("page-2", nextToken)

        val (emptyItems, emptyNext) = GooglePhotosPickerRepository.parsePickerMediaItemsJson(
            rawBody = "corrupt{{{json",
            ownerSubId = "sub_1",
            sessionId = "sess_1",
            fetchedAt = 123456L
        )
        assertTrue(emptyItems.isEmpty())
        assertNull(emptyNext)
    }

    @Test
    fun classifyHttpSyncFailure_maps401And403Properly() {
        assertEquals(CloudHttpFailureKind.NONE, GooglePhotosPickerRepository.classifyHttpSyncFailure(200))
        assertEquals(CloudHttpFailureKind.AUTH_EXPIRED, GooglePhotosPickerRepository.classifyHttpSyncFailure(401))
        assertEquals(CloudHttpFailureKind.PERMISSION_DENIED, GooglePhotosPickerRepository.classifyHttpSyncFailure(403))
        assertEquals(CloudHttpFailureKind.TRANSIENT_ERROR, GooglePhotosPickerRepository.classifyHttpSyncFailure(500))
    }

    @Test
    fun developmentRegistry_containsCloudSyncHardeningV8() {
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.0.0" })
    }
}
