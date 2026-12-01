package com.example.photo.engine.update

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.updatePopupDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "update_popup_policy"
)

/**
 * In-memory process-scoped tracker.
 *
 * Resets automatically to `false` ONLY when the Android OS process is completely killed
 * (e.g., swiped away from Recents). Minimizing/backgrounding retains `true`.
 */
object UpdateSessionTracker {
    @Volatile
    var dismissedInCurrentProcess: Boolean = false
}

data class UpdatePopupPolicyState(
    val trackedUpdateVersion: String = "",
    val popupDateKey: String = "",
    val dailyShownCount: Int = 0
)

data class AutoPopupTransition(
    val shouldShowPopup: Boolean,
    val nextState: UpdatePopupPolicyState
)

object UpdatePopupPolicy {
    const val MAX_DAILY_POPUPS = 3

    fun currentLocalDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(Date(nowMs))
    }

    /**
     * Pure state transition enforcing:
     * 1. Reset daily counter when calendar date changes or a newer version tag appears.
     * 2. Only auto-show when `!dismissedInCurrentProcess && dailyShownCount < 3`.
     * 3. Increment `dailyShownCount` immediately when auto-popup is granted.
     */
    fun evaluateTransition(
        currentState: UpdatePopupPolicyState,
        latestVersion: String,
        todayDateKey: String,
        dismissedInCurrentProcess: Boolean
    ): AutoPopupTransition {
        val isSameVersion = currentState.trackedUpdateVersion.equals(latestVersion, ignoreCase = true)
        val isSameDate = currentState.popupDateKey == todayDateKey

        val normalizedCount = if (isSameVersion && isSameDate) {
            currentState.dailyShownCount.coerceAtLeast(0)
        } else {
            0
        }

        val shouldShow = !dismissedInCurrentProcess && normalizedCount < MAX_DAILY_POPUPS
        val nextCount = if (shouldShow) normalizedCount + 1 else normalizedCount

        return AutoPopupTransition(
            shouldShowPopup = shouldShow,
            nextState = UpdatePopupPolicyState(
                trackedUpdateVersion = latestVersion,
                popupDateKey = todayDateKey,
                dailyShownCount = nextCount
            )
        )
    }
}

/**
 * Persistent DataStore wrapper storing update version tag, local date key, and daily auto-popup count.
 */
class UpdatePopupDataStore(context: Context) {
    private val dataStore = context.applicationContext.updatePopupDataStore

    companion object {
        val KEY_TRACKED_UPDATE_VERSION = stringPreferencesKey("tracked_update_version")
        val KEY_POPUP_DATE_KEY = stringPreferencesKey("popup_date_key")
        val KEY_DAILY_SHOWN_COUNT = intPreferencesKey("daily_shown_count")
    }

    suspend fun evaluateAndConsumeAutoPopupIfAllowed(
        latestVersion: String,
        todayDateKey: String = UpdatePopupPolicy.currentLocalDateKey()
    ): Boolean {
        var allowPopup = false
        dataStore.edit { prefs ->
            val currentState = UpdatePopupPolicyState(
                trackedUpdateVersion = prefs[KEY_TRACKED_UPDATE_VERSION] ?: "",
                popupDateKey = prefs[KEY_POPUP_DATE_KEY] ?: "",
                dailyShownCount = prefs[KEY_DAILY_SHOWN_COUNT] ?: 0
            )
            val transition = UpdatePopupPolicy.evaluateTransition(
                currentState = currentState,
                latestVersion = latestVersion,
                todayDateKey = todayDateKey,
                dismissedInCurrentProcess = UpdateSessionTracker.dismissedInCurrentProcess
            )
            prefs[KEY_TRACKED_UPDATE_VERSION] = transition.nextState.trackedUpdateVersion
            prefs[KEY_POPUP_DATE_KEY] = transition.nextState.popupDateKey
            prefs[KEY_DAILY_SHOWN_COUNT] = transition.nextState.dailyShownCount
            allowPopup = transition.shouldShowPopup
        }
        return allowPopup
    }
}
