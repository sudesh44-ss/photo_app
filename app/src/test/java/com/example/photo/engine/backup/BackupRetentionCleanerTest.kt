package com.example.photo.engine.backup

import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRetentionCleanerTest {

    @Test
    fun backupRetentionPolicy_prunesOldestBeyondLimitAndProtectsNewest() {
        val b1 = RetainedBackupDescriptor("k1", "Glimpse_Backup_20261213.glimpsebackup", 1000L, 100_000L)
        val b2 = RetainedBackupDescriptor("k2", "Glimpse_Backup_20261214.glimpsebackup", 2000L, 120_000L)
        val b3 = RetainedBackupDescriptor("k3", "Glimpse_Backup_20261215.glimpsebackup", 3000L, 140_000L)
        val b4 = RetainedBackupDescriptor("k4", "Glimpse_Backup_20261216.glimpsebackup", 4000L, 160_000L)

        // Limit = 3 keeps k4, k3, k2 and marks k1 for deletion
        val plan3 = BackupRetentionPolicy.computePrunePlan(
            entries = listOf(b1, b2, b3, b4),
            retentionLimit = 3,
            protectedKey = "k4"
        )
        assertEquals(listOf("k4", "k3", "k2"), plan3.kept.map { it.key })
        assertEquals(listOf("k1"), plan3.toDelete.map { it.key })
        assertEquals(420_000L, plan3.retainedTotalBytes)
        assertEquals(100_000L, plan3.reclaimedBytes)

        // Limit = 0 ("Keep All") deletes nothing
        val planAll = BackupRetentionPolicy.computePrunePlan(
            entries = listOf(b1, b2, b3, b4),
            retentionLimit = 0,
            protectedKey = "k4"
        )
        assertEquals(4, planAll.kept.size)
        assertTrue(planAll.toDelete.isEmpty())
    }

    @Test
    fun backupRetentionPolicy_filenameMatchingAndS3XmlParsingWorkAccurately() {
        assertTrue(BackupRetentionPolicy.isBackupArchiveFilename("Glimpse_Backup_20261216.glimpsebackup"))
        assertTrue(BackupRetentionPolicy.isBackupArchiveFilename("Glimpse_Backup_20261216 (1).glimpsebackup"))
        assertFalse(BackupRetentionPolicy.isBackupArchiveFilename("random_notes.json"))

        val s3Xml = """
            <ListBucketResult>
              <Contents>
                <Key>_app_backups/Glimpse_Backup_20261214_100000.glimpsebackup</Key>
                <LastModified>2026-12-14T10:00:00.000Z</LastModified>
                <Size>45000</Size>
              </Contents>
              <Contents>
                <Key>_app_backups/Glimpse_Backup_20261216_110000.glimpsebackup</Key>
                <LastModified>2026-12-16T11:00:00.000Z</LastModified>
                <Size>52000</Size>
              </Contents>
              <Contents>
                <Key>_glimpse_catalog.json.gz</Key>
                <LastModified>2026-12-16T09:00:00.000Z</LastModified>
                <Size>18000</Size>
              </Contents>
            </ListBucketResult>
        """.trimIndent()

        val parsed = BackupRetentionPolicy.parseListObjectsV2Xml(s3Xml)
        assertEquals(2, parsed.size)
        assertEquals(
            "_app_backups/Glimpse_Backup_20261216_110000.glimpsebackup",
            BackupRetentionPolicy.computePrunePlan(parsed, 1).kept.first().key
        )
    }

    @Test
    fun backupRetentionOptions_matchSpecificationAndRegistryV8390Exists() {
        assertEquals(listOf(2, 3, 5, 0), BackupRetentionPolicy.RETENTION_OPTIONS)
        assertEquals("3 (Recommended)", BackupRetentionPolicy.optionLabel(3))
        assertEquals("All", BackupRetentionPolicy.optionLabel(0))
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue("v8.39.0" in versions)
    }
}
