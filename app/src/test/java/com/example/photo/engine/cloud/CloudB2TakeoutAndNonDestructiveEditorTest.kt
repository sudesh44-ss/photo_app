package com.example.photo.engine.cloud

import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudProvider
import com.example.photo.engine.db.dao.CloudSourceType
import com.example.photo.engine.db.dao.ConnectedGoogleAccountEntity
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.EditSaveDestination
import com.example.photo.engine.editor.MediaEditSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudB2TakeoutAndNonDestructiveEditorTest {

    @Test
    fun dbVersionAndCloudMediaEntity_supportExtendedVaultFieldsAndStreamUrls() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 52)
        assertEquals(250L * 1024L * 1024L, CloudImageLoader.CLOUD_DISK_CACHE_MAX_BYTES)
        assertEquals(55L * 60L * 1000L, CloudImageLoader.BASE_URL_REFRESH_THRESHOLD_MS)

        val now = 1_760_000_000_000L
        assertFalse(CloudImageLoader.isBaseUrlStale(now - 30L * 60L * 1000L, now))
        assertTrue(CloudImageLoader.isBaseUrlStale(now - 56L * 60L * 1000L, now))

        val pickerPhoto = CloudMediaEntity(
            ownerSubId = "sub_1",
            mediaItemId = "item_1",
            sessionId = "sess_1",
            mimeType = "image/jpeg",
            filename = "IMG_1001.jpg",
            createTimeMs = now,
            cachedBaseUrl = "https://lh3.googleusercontent.com/abc",
            baseUrlFetchedAt = now,
            isFavorite = true
        )
        assertEquals("https://lh3.googleusercontent.com/abc=w400-h400-c", CloudImageLoader.buildStreamGridUrl(pickerPhoto))
        assertEquals("https://lh3.googleusercontent.com/abc=w2048-h2048", CloudImageLoader.buildStreamViewerUrl(pickerPhoto))

        val takeoutVideo = CloudMediaEntity(
            ownerSubId = "sub_1",
            mediaItemId = "takeout_1",
            sessionId = "takeout_import",
            mimeType = "video/mp4",
            filename = "VID_2026.mp4",
            createTimeMs = now,
            cachedBaseUrl = "file:///data/user/0/app/files/google_takeout_vault/sub_1/VID_2026.mp4",
            baseUrlFetchedAt = now,
            sourceType = CloudSourceType.TAKEOUT_VAULT,
            localVaultPath = "/data/user/0/app/files/google_takeout_vault/sub_1/VID_2026.mp4"
        )
        assertTrue(takeoutVideo.isTakeoutVault)
        assertEquals(
            "file:///data/user/0/app/files/google_takeout_vault/sub_1/VID_2026.mp4",
            CloudImageLoader.buildStreamGridUrl(takeoutVideo)
        )
    }

    @Test
    fun b2S3SignerAndCatalogCodecAndEncryptor_workDeterministically() {
        assertEquals("us-west-004", B2S3Signer.extractRegionFromEndpoint("https://s3.us-west-004.backblazeb2.com/"))
        assertEquals("eu-central-003", B2S3Signer.extractRegionFromEndpoint("s3.eu-central-003.backblazeb2.com"))

        val signed1 = B2S3Signer.signRequest(
            method = "HEAD",
            host = "s3.us-west-004.backblazeb2.com",
            canonicalUri = "/my-vault/_glimpse_catalog.json.gz",
            region = "us-west-004",
            accessKeyId = "004testkeyid",
            secretAccessKey = "K004supersecretapplicationkeyvalue",
            epochMs = 1_760_000_000_000L
        )
        val signed2 = B2S3Signer.signRequest(
            method = "HEAD",
            host = "s3.us-west-004.backblazeb2.com",
            canonicalUri = "/my-vault/_glimpse_catalog.json.gz",
            region = "us-west-004",
            accessKeyId = "004testkeyid",
            secretAccessKey = "K004supersecretapplicationkeyvalue",
            epochMs = 1_760_000_000_000L
        )
        assertEquals(signed1.authorization, signed2.authorization)
        assertTrue(signed1.authorization.startsWith("AWS4-HMAC-SHA256 Credential=004testkeyid/"))

        val items = listOf(
            CloudMediaEntity(
                ownerSubId = "b2_1",
                mediaItemId = "b2_img_1",
                sessionId = "backblaze_b2",
                mimeType = "image/webp",
                filename = "sunset.webp",
                createTimeMs = 1_760_000_000_000L,
                width = 1920,
                height = 1080,
                cachedBaseUrl = "b2://b2_1/thumbs/b2_img_1.webp",
                baseUrlFetchedAt = 1_760_000_000_000L,
                isFavorite = true,
                sourceType = CloudSourceType.BACKBLAZE_B2,
                b2ObjectKey = "media/2026/12/b2_img_1.webp",
                thumbObjectKey = "thumbs/b2_img_1.webp",
                sha256Hash = "deadbeef",
                isEncrypted = true,
                sizeBytes = 650_000L
            )
        )
        val gz = B2CatalogCodec.encodeGzip("b2_1", items)
        val decoded = B2CatalogCodec.decodeGzip("b2_1", gz)
        assertEquals(1, decoded.size)
        assertEquals("b2_img_1", decoded[0].mediaItemId)
        assertTrue(decoded[0].isFavorite)
        assertTrue(decoded[0].isEncrypted)
        assertEquals("media/2026/12/b2_img_1.webp", decoded[0].b2ObjectKey)
        assertEquals(650_000L, decoded[0].sizeBytes)

        val secretData = "private-photo-payload-bytes".toByteArray()
        val encrypted = B2PayloadEncryptor.encrypt(secretData, "StrongVaultPass#2026")
        assertTrue(B2PayloadEncryptor.isEncryptedContainer(encrypted))
        assertFalse(secretData.contentEquals(encrypted))
        val decrypted = B2PayloadEncryptor.decryptIfNeeded(encrypted, "StrongVaultPass#2026")
        assertTrue(secretData.contentEquals(decrypted))

        var failedWrongPass = false
        try {
            B2PayloadEncryptor.decryptIfNeeded(encrypted, "WrongPass")
        } catch (_: SecurityException) {
            failedWrongPass = true
        }
        assertTrue(failedWrongPass)
    }

    @Test
    fun unifiedCloudAccountSwitcher_buildsAndCyclesAcrossGoogleAndB2Buckets() {
        val g1 = ConnectedGoogleAccountEntity("g_1", "one@gmail.com", "Account One")
        val g2 = ConnectedGoogleAccountEntity("g_2", "two@gmail.com", "Account Two")
        val b1 = B2VaultAccount("b2_1", "Vault 1", "k1", "bucket-one", "s3.us-west-004.backblazeb2.com", "us-west-004")
        val b2 = B2VaultAccount("b2_2", "Vault 2", "k2", "bucket-two", "s3.eu-central-003.backblazeb2.com", "eu-central-003")

        val options = B2VaultManager.buildUnifiedCloudAccounts(
            googleAccounts = listOf(g1, g2),
            b2Buckets = listOf(b1, b2),
            activeProvider = CloudProvider.GOOGLE_PHOTOS,
            activeGoogleSubId = "g_2",
            activeB2BucketId = null
        )
        assertEquals(4, options.size)
        assertFalse(options[0].isActive)
        assertTrue(options[1].isActive)

        val nextAfterG2 = B2VaultManager.computeNextCycleAccount(options, CloudProvider.GOOGLE_PHOTOS, "g_2")
        assertEquals(CloudProvider.BACKBLAZE_B2, nextAfterG2?.provider)
        assertEquals("b2_1", nextAfterG2?.id)

        val wrapFromLastB2 = B2VaultManager.computeNextCycleAccount(options, CloudProvider.BACKBLAZE_B2, "b2_2")
        assertEquals(CloudProvider.GOOGLE_PHOTOS, wrapFromLastB2?.provider)
        assertEquals("g_1", wrapFromLastB2?.id)
    }

    @Test
    fun takeoutArchiveHelper_detectsTakeoutZipsAndTruncatedSupplementalJson() {
        assertTrue(TakeoutArchiveImporter.isTakeoutArchiveFilename("takeout-20261216T001Z-001.zip"))
        assertTrue(TakeoutArchiveImporter.isTakeoutArchiveFilename("takeout-20261216T001Z-002.ZIP"))
        assertFalse(TakeoutArchiveImporter.isTakeoutArchiveFilename("holiday_photos.zip"))

        val map = mutableMapOf<String, TakeoutSidecarMetadata>()
        val meta = TakeoutSidecarMetadata("IMG_999.jpg", 1_700_000_000_000L, 28.6139, 77.2090)
        TakeoutArchiveImporter.indexSidecarEntry(
            map,
            "Takeout/Google Photos/Trip 2026/IMG_999.jpg.suppl.json",
            meta
        )
        val resolved = TakeoutArchiveImporter.lookupSidecar(
            map,
            "Takeout/Google Photos/Trip 2026/IMG_999.jpg",
            "IMG_999.jpg"
        )
        assertNotNull(resolved)
        assertEquals(1_700_000_000_000L, resolved?.photoTakenTimeMs)
    }

    @Test
    fun mediaEditSaver_buildsCollisionFreeNamesAndRoutesDestinations() {
        val first = MediaEditSaver.buildUniqueEditedFilename("IMG_2026.jpg", emptySet(), "jpg")
        assertEquals("IMG_2026_edited.jpg", first)

        val second = MediaEditSaver.buildUniqueEditedFilename(
            "IMG_2026.jpg",
            setOf("img_2026_edited.jpg"),
            "jpg"
        )
        assertEquals("IMG_2026_edited_2.jpg", second)

        val reEdited = MediaEditSaver.buildUniqueEditedFilename(
            "IMG_2026_edited_2.jpg",
            setOf("img_2026_edited.jpg", "img_2026_edited_2.jpg"),
            "jpg"
        )
        assertEquals("IMG_2026_edited_3.jpg", reEdited)
        assertNotEquals("IMG_2026.jpg", first)

        assertEquals(
            EditSaveDestination.LOCAL_MEDIA_STORE,
            MediaEditSaver.detectDestination(null, "/storage/emulated/0/DCIM/Camera/IMG_1.jpg", null)
        )
        assertEquals(
            EditSaveDestination.TAKEOUT_VAULT,
            MediaEditSaver.detectDestination(
                null,
                "/data/user/0/com.example.photo/files/${TakeoutArchiveImporter.VAULT_ROOT_DIR_NAME}/sub_1/IMG_1.jpg",
                null
            )
        )
        val b2Entity = CloudMediaEntity(
            ownerSubId = "b2_1",
            mediaItemId = "m1",
            sessionId = "backblaze_b2",
            mimeType = "image/webp",
            filename = "shot.webp",
            createTimeMs = 1000L,
            cachedBaseUrl = "b2://b2_1/media/shot.webp",
            baseUrlFetchedAt = 1000L,
            sourceType = CloudSourceType.BACKBLAZE_B2
        )
        assertEquals(EditSaveDestination.BACKBLAZE_B2, MediaEditSaver.detectDestination(null, "", b2Entity))
    }

    @Test
    fun bandwidthSaverThresholdAndDevelopmentRegistry_areRegisteredCleanly() {
        assertEquals(800L * 1024L * 1024L, B2BandwidthGuard.BANDWIDTH_SAVER_THRESHOLD_BYTES)
        assertEquals(1024L * 1024L * 1024L, B2BandwidthGuard.DAILY_FREE_EGRESS_CAP_BYTES)
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue(versions.containsAll(listOf("v8.28.0", "v8.29.0", "v8.30.0", "v8.31.0")))
    }
}
