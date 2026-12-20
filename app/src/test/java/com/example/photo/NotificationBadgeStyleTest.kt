package com.example.photo

import androidx.core.app.NotificationCompat
import com.example.photo.data.BadgeMode
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.service.NotificationHelper
import com.example.photo.ui.screens.home.formatBellBadgeCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationBadgeStyleTest {

    @Test
    fun `bell badge formatter caps at 99+`() {
        assertEquals("1", formatBellBadgeCount(1))
        assertEquals("99", formatBellBadgeCount(99))
        assertEquals("99+", formatBellBadgeCount(100))
        assertEquals("99+", formatBellBadgeCount(245))
    }

    @Test
    fun `launcher badge spec maps DOT, COUNT, and OFF accurately`() {
        val dotSpec = NotificationHelper.resolveLauncherBadgeSpec(BadgeMode.DOT, unreadCount = 7)
        assertTrue(dotSpec.showChannelBadge)
        assertEquals(0, dotSpec.notificationNumber)
        assertEquals(NotificationCompat.BADGE_ICON_SMALL, dotSpec.badgeIconType)

        val countSpec = NotificationHelper.resolveLauncherBadgeSpec(BadgeMode.COUNT, unreadCount = 12)
        assertTrue(countSpec.showChannelBadge)
        assertEquals(12, countSpec.notificationNumber)
        assertEquals(NotificationCompat.BADGE_ICON_SMALL, countSpec.badgeIconType)

        val offSpec = NotificationHelper.resolveLauncherBadgeSpec(BadgeMode.OFF, unreadCount = 12)
        assertFalse(offSpec.showChannelBadge)
        assertEquals(0, offSpec.notificationNumber)
        assertEquals(NotificationCompat.BADGE_ICON_NONE, offSpec.badgeIconType)
    }

    @Test
    fun `development registry includes Notification Badge Style entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.23.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("Notification Badge Style"))
    }
}
