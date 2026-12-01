package com.example.photo

import com.example.photo.engine.update.UpdatePopupPolicy
import com.example.photo.engine.update.UpdatePopupPolicyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePopupPolicyTest {

    @Test
    fun testColdLaunchesAllowUpToThreePopupsPerDayThenBlockFourth() {
        val today = "2026-12-01"
        val version = "1.2.0"

        // Cold launch 1 (0 -> 1)
        val t1 = UpdatePopupPolicy.evaluateTransition(
            currentState = UpdatePopupPolicyState(),
            latestVersion = version,
            todayDateKey = today,
            dismissedInCurrentProcess = false
        )
        assertTrue(t1.shouldShowPopup)
        assertEquals(1, t1.nextState.dailyShownCount)
        assertEquals(today, t1.nextState.popupDateKey)
        assertEquals(version, t1.nextState.trackedUpdateVersion)

        // Same process minimized/restored after clicking "Not Now" (dismissedInCurrentProcess = true) -> blocked
        val sameProcessAfterDismiss = UpdatePopupPolicy.evaluateTransition(
            currentState = t1.nextState,
            latestVersion = version,
            todayDateKey = today,
            dismissedInCurrentProcess = true
        )
        assertFalse(sameProcessAfterDismiss.shouldShowPopup)
        assertEquals(1, sameProcessAfterDismiss.nextState.dailyShownCount)

        // Cold launch 2 after process killed (1 -> 2)
        val t2 = UpdatePopupPolicy.evaluateTransition(
            currentState = sameProcessAfterDismiss.nextState,
            latestVersion = version,
            todayDateKey = today,
            dismissedInCurrentProcess = false
        )
        assertTrue(t2.shouldShowPopup)
        assertEquals(2, t2.nextState.dailyShownCount)

        // Cold launch 3 after process killed (2 -> 3)
        val t3 = UpdatePopupPolicy.evaluateTransition(
            currentState = t2.nextState,
            latestVersion = version,
            todayDateKey = today,
            dismissedInCurrentProcess = false
        )
        assertTrue(t3.shouldShowPopup)
        assertEquals(3, t3.nextState.dailyShownCount)

        // Cold launch 4 on the same day -> strictly blocked!
        val t4 = UpdatePopupPolicy.evaluateTransition(
            currentState = t3.nextState,
            latestVersion = version,
            todayDateKey = today,
            dismissedInCurrentProcess = false
        )
        assertFalse(t4.shouldShowPopup)
        assertEquals(3, t4.nextState.dailyShownCount)
    }

    @Test
    fun testNewCalendarDateResetsDailyCounter() {
        val exhaustedToday = UpdatePopupPolicyState(
            trackedUpdateVersion = "1.2.0",
            popupDateKey = "2026-12-01",
            dailyShownCount = 3
        )

        val nextDayTransition = UpdatePopupPolicy.evaluateTransition(
            currentState = exhaustedToday,
            latestVersion = "1.2.0",
            todayDateKey = "2026-12-02",
            dismissedInCurrentProcess = false
        )
        assertTrue(nextDayTransition.shouldShowPopup)
        assertEquals(1, nextDayTransition.nextState.dailyShownCount)
        assertEquals("2026-12-02", nextDayTransition.nextState.popupDateKey)
    }

    @Test
    fun testNewReleaseTagResetsDailyCounterEvenOnSameDay() {
        val exhaustedOldVersion = UpdatePopupPolicyState(
            trackedUpdateVersion = "1.2.0",
            popupDateKey = "2026-12-01",
            dailyShownCount = 3
        )

        val newerReleaseTransition = UpdatePopupPolicy.evaluateTransition(
            currentState = exhaustedOldVersion,
            latestVersion = "1.3.0",
            todayDateKey = "2026-12-01",
            dismissedInCurrentProcess = false
        )
        assertTrue(newerReleaseTransition.shouldShowPopup)
        assertEquals(1, newerReleaseTransition.nextState.dailyShownCount)
        assertEquals("1.3.0", newerReleaseTransition.nextState.trackedUpdateVersion)
    }
}
