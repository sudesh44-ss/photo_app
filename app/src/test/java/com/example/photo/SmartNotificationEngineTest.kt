package com.example.photo

import androidx.compose.ui.geometry.Offset
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.example.photo.data.AutoIndexSummary
import com.example.photo.data.NotificationPreferences
import com.example.photo.data.NotificationToggleKey
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.engine.db.dao.NotificationDao
import com.example.photo.engine.db.dao.NotificationEntity
import com.example.photo.engine.db.dao.NotificationType
import com.example.photo.engine.service.AppForegroundTracker
import com.example.photo.engine.service.AppNotificationRouter
import com.example.photo.engine.service.GlimpseNotificationCenter
import com.example.photo.engine.service.NotificationDeliveryChannel
import com.example.photo.engine.service.NotificationHelper
import com.example.photo.ui.components.NotificationBannerAnimationSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import sun.misc.Unsafe
import java.io.File

class SmartNotificationEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testFormatOrganizedSummary_SingleCategory() {
        val (title, body) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 4,
            updatedCategoryCounts = mapOf("UPI" to 4)
        )
        assertEquals("4 new screenshots organized", title)
        assertEquals("4 new screenshots added to UPI", body)
    }

    @Test
    fun testFormatOrganizedSummary_MultipleCategories() {
        val (title, body) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 3,
            updatedCategoryCounts = mapOf("Kotlin" to 1, "UPI" to 2)
        )
        assertEquals("3 new screenshots organized", title)
        assertEquals("Added to UPI (2) & Kotlin (1)", body)
    }

    @Test
    fun testFormatOrganizedSummary_UncategorizedFallback() {
        val (title, body) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 1,
            updatedCategoryCounts = emptyMap()
        )
        assertEquals("1 new screenshot organized", title)
        assertEquals("1 new screenshot indexed and organized", body)
    }

    @Test
    fun testChannelIdsAndDeepLinkExtras() {
        assertEquals("smart_organization", NotificationHelper.CHANNEL_SMART_ORGANIZATION)
        assertEquals("new_categories", NotificationHelper.CHANNEL_NEW_CATEGORIES)
        assertEquals("app_updates", NotificationHelper.CHANNEL_APP_UPDATES)
        assertEquals("OPEN_CATEGORY_ID", NotificationHelper.EXTRA_OPEN_CATEGORY_ID)
        assertEquals("OPEN_RECENTLY_ADDED", NotificationHelper.EXTRA_OPEN_RECENTLY_ADDED)
        assertEquals("OPEN_UPDATE_DIALOG", NotificationHelper.EXTRA_OPEN_UPDATE_DIALOG)
    }

    @Test
    fun testAutoIndexSummary_HasChangesFlags() {
        val empty = AutoIndexSummary()
        assertFalse(empty.hasChanges)

        val nonEmpty = AutoIndexSummary(
            updatedCategoryCounts = mapOf("UPI" to 2),
            newlyCreatedCategories = listOf(
                com.example.photo.model.CategoryItem(
                    id = "cat_bp",
                    name = "Boarding Pass",
                    iconName = "flight",
                    imageCount = 3,
                    isNew = true
                )
            )
        )
        assertTrue(nonEmpty.hasChanges)
    }

    @Test
    fun testNotificationBannerAnimationSpec_FiveSecondTimerAndBellTrajectory() {
        assertEquals(5_000L, NotificationBannerAnimationSpec.AUTO_DISMISS_DURATION_MS)
        assertEquals(260, NotificationBannerAnimationSpec.EXIT_ANIMATION_DURATION_MS)
        assertEquals(24f, NotificationBannerAnimationSpec.SWIPE_UP_DISMISS_THRESHOLD_DP, 0.001f)
        assertEquals(1.18f, NotificationBannerAnimationSpec.BELL_PULSE_PEAK_SCALE, 0.001f)

        // Exit alpha (1f -> 0f) and scale (1f -> 0.72f)
        assertEquals(1.0f, NotificationBannerAnimationSpec.computeExitAlpha(0f), 0.001f)
        assertEquals(0.5f, NotificationBannerAnimationSpec.computeExitAlpha(0.5f), 0.001f)
        assertEquals(0.0f, NotificationBannerAnimationSpec.computeExitAlpha(1f), 0.001f)

        assertEquals(1.0f, NotificationBannerAnimationSpec.computeExitScale(0f), 0.001f)
        assertEquals(0.72f, NotificationBannerAnimationSpec.computeExitScale(1f), 0.001f)

        // Targeted trajectory into Bell icon center when Bell coordinates are measured
        val bannerCenter = Offset(540f, 180f)
        val bellCenter = Offset(820f, 130f)
        val halfStep = NotificationBannerAnimationSpec.computeExitTranslation(
            bannerCenterInRoot = bannerCenter,
            bellCenterInRoot = bellCenter,
            containerWidthPx = 1080f,
            fallbackUpOffsetPx = -90f,
            exitFraction = 0.5f
        )
        assertEquals(140f, halfStep.x, 0.5f)
        assertEquals(-25f, halfStep.y, 0.5f)

        // Fallback top-right trajectory when user is on another tab where Bell icon isn't composed
        val fallbackStep = NotificationBannerAnimationSpec.computeExitTranslation(
            bannerCenterInRoot = bannerCenter,
            bellCenterInRoot = null,
            containerWidthPx = 1000f,
            fallbackUpOffsetPx = -100f,
            exitFraction = 1.0f
        )
        assertEquals(280f, fallbackStep.x, 0.5f)
        assertEquals(-100f, fallbackStep.y, 0.5f)
    }

    @Test
    fun testAppForegroundTrackerAndDualChannelNotificationRouter() {
        // 1. ProcessLifecycleObserver foreground/background tracking
        val owner = object : LifecycleOwner {
            private val reg = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = reg
        }
        AppForegroundTracker.onStart(owner)
        assertTrue(AppForegroundTracker.isAppInForeground.value)
        AppForegroundTracker.onStop(owner)
        assertFalse(AppForegroundTracker.isAppInForeground.value)

        // 2. Context-aware delivery channel decisions
        assertEquals("glimpse_activity_channel", AppNotificationRouter.CHANNEL_GLIMPSE_ACTIVITY)
        assertEquals(
            NotificationDeliveryChannel.IN_APP_BANNER,
            AppNotificationRouter.resolveDeliveryChannel(isAppInForeground = true, showPopup = true)
        )
        assertEquals(
            NotificationDeliveryChannel.SYSTEM_NOTIFICATION_PANEL,
            AppNotificationRouter.resolveDeliveryChannel(isAppInForeground = false, showPopup = true)
        )
        assertEquals(
            NotificationDeliveryChannel.INBOX_ONLY,
            AppNotificationRouter.resolveDeliveryChannel(isAppInForeground = true, showPopup = false)
        )
        assertEquals(
            NotificationDeliveryChannel.INBOX_ONLY,
            AppNotificationRouter.resolveDeliveryChannel(isAppInForeground = false, showPopup = false)
        )

        // 3. Foreground routes strictly to inAppBannerFlow; Background suppresses stale in-app popup
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null) as Unsafe
        val stubDb = unsafe.allocateInstance(android.database.sqlite.SQLiteDatabase::class.java) as android.database.sqlite.SQLiteDatabase
        val dao = NotificationDao(stubDb)

        val entity = NotificationEntity(
            id = 77L,
            title = "2 new screenshots organized",
            message = "Added to UPI (2)",
            type = NotificationType.SCREENSHOT_ORGANIZED,
            targetRoute = "category:cat_upi"
        )

        runBlocking {
            val receivedBanners = mutableListOf<NotificationEntity>()
            val collector = launch {
                dao.bannerEvents.first().let { receivedBanners.add(it) }
            }
            kotlinx.coroutines.yield()

            val bgChannel = AppNotificationRouter.routeNotification(
                context = null,
                dao = dao,
                entity = entity,
                showPopup = true,
                isForeground = false
            )
            assertEquals(NotificationDeliveryChannel.SYSTEM_NOTIFICATION_PANEL, bgChannel)
            assertNull(dao.latestPopupNotification.value)
            assertTrue(receivedBanners.isEmpty())

            val fgChannel = AppNotificationRouter.routeNotification(
                context = null,
                dao = dao,
                entity = entity,
                showPopup = true,
                isForeground = true
            )
            assertEquals(NotificationDeliveryChannel.IN_APP_BANNER, fgChannel)
            assertEquals(entity, dao.latestPopupNotification.value)
            collector.join()
            assertEquals(listOf(entity), receivedBanners)
        }
    }

    @Test
    fun testFormatOrganizedSummary_MixedOrNonScreenshotImagesUsesImageNoun() {
        val (title, body) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 3,
            updatedCategoryCounts = emptyMap(),
            screenshotCount = 0
        )
        assertEquals("3 new images organized", title)
        assertEquals("3 new images indexed and organized", body)

        val (catTitle, catBody) = NotificationHelper.formatOrganizedSummary(
            newlyIndexedCount = 2,
            updatedCategoryCounts = mapOf("Travel" to 2),
            screenshotCount = 1
        )
        assertEquals("2 new images organized", catTitle)
        assertEquals("2 new images added to Travel", catBody)
    }

    @Test
    fun testNotificationSettingsPersistenceAndDispatchGating() = runBlocking {
        val prefsFile = File(tempFolder.root, "notif_prefs.preferences_pb")
        val job = Job()
        val ds = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(job + Dispatchers.IO),
            produceFile = { prefsFile }
        )
        val userPrefs = UserPreferencesRepository(ds)

        // All 7 notification preferences default to true
        assertTrue(userPrefs.notificationsMasterEnabled.first())
        assertTrue(userPrefs.notifyNewPeopleEnabled.first())
        assertTrue(userPrefs.notifyScanProgressEnabled.first())
        assertTrue(userPrefs.notifyMomentsEnabled.first())
        assertTrue(userPrefs.notifyStorageTipsEnabled.first())
        assertTrue(userPrefs.notifyCloudBackupEnabled.first())
        assertTrue(userPrefs.notifyBadgeDotEnabled.first())
        assertEquals("All alerts active", userPrefs.notificationPreferencesFlow.first().settingsSummary())

        // Turn OFF New People Detected -> blocks FACES_CLUSTERED, keeps MOMENT_CURATED & SCAN_COMPLETE active
        userPrefs.setNotificationToggle(NotificationToggleKey.NEW_PEOPLE, false)
        assertFalse(userPrefs.notifyNewPeopleEnabled.first())
        val afterPeopleOff = userPrefs.notificationPreferencesFlow.first()
        assertFalse(GlimpseNotificationCenter.shouldDispatch(NotificationType.FACES_CLUSTERED, afterPeopleOff))
        assertTrue(GlimpseNotificationCenter.shouldDispatch(NotificationType.MOMENT_CURATED, afterPeopleOff))
        assertTrue(GlimpseNotificationCenter.shouldDispatch(NotificationType.SCAN_COMPLETE, afterPeopleOff))
        assertEquals("4 of 5 categories active", afterPeopleOff.settingsSummary())

        // Turn OFF Bell Indicator Dot
        userPrefs.setNotificationToggle(NotificationToggleKey.BADGE_DOT, false)
        assertFalse(userPrefs.notifyBadgeDotEnabled.first())

        // Turn OFF Master Switch -> blocks every NotificationType
        userPrefs.setNotificationToggle(NotificationToggleKey.MASTER, false)
        assertFalse(userPrefs.notificationsMasterEnabled.first())
        val afterMasterOff = userPrefs.notificationPreferencesFlow.first()
        assertEquals("Paused", afterMasterOff.settingsSummary())
        for (type in NotificationType.entries) {
            assertFalse(
                "Expected $type to be blocked when master is OFF",
                GlimpseNotificationCenter.shouldDispatch(type, afterMasterOff)
            )
        }

        // Turn Master back ON -> existing category selections remain preserved
        userPrefs.setNotificationToggle(NotificationToggleKey.MASTER, true)
        val afterMasterOn = userPrefs.notificationPreferencesFlow.first()
        assertFalse(GlimpseNotificationCenter.shouldDispatch(NotificationType.FACES_CLUSTERED, afterMasterOn))
        assertTrue(GlimpseNotificationCenter.shouldDispatch(NotificationType.SCAN_COMPLETE, afterMasterOn))

        job.cancelAndJoin()
        delay(50)
    }
}
