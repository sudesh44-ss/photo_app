package com.example.photo.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "user_preferences"
)

/**
 * DataStore-backed repository for lifecycle and onboarding persistence.
 */
class UserPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this((context.applicationContext ?: context).userPreferencesDataStore)

    companion object {
        private val HAS_COMPLETED_INITIAL_SCAN = booleanPreferencesKey("has_completed_initial_scan")

        @Volatile
        private var instance: UserPreferencesRepository? = null

        fun getInstance(context: Context): UserPreferencesRepository {
            val appCtx = context.applicationContext ?: context
            return instance ?: synchronized(this) {
                instance ?: UserPreferencesRepository(appCtx).also { instance = it }
            }
        }
    }

    val hasCompletedInitialScanFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[HAS_COMPLETED_INITIAL_SCAN] ?: false }

    suspend fun getHasCompletedInitialScan(): Boolean {
        return hasCompletedInitialScanFlow.first()
    }

    suspend fun setHasCompletedInitialScan(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[HAS_COMPLETED_INITIAL_SCAN] = completed
        }
    }
}
