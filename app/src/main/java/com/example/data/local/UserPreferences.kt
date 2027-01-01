package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aniGlassPrefs by preferencesDataStore(name = "aniglass_prefs")

class UserPreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("dark_mode")
    private val lastEpisodeSyncKey = longPreferencesKey("last_episode_sync_ms")

    val isDarkMode: Flow<Boolean> = context.aniGlassPrefs.data.map { prefs ->
        prefs[darkModeKey] ?: true
    }

    val lastEpisodeSyncMs: Flow<Long> = context.aniGlassPrefs.data.map { prefs ->
        prefs[lastEpisodeSyncKey] ?: 0L
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.aniGlassPrefs.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }

    suspend fun setLastEpisodeSyncMs(timestampMs: Long) {
        context.aniGlassPrefs.edit { prefs ->
            prefs[lastEpisodeSyncKey] = timestampMs
        }
    }
}
