package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aniGlassPrefs by preferencesDataStore(name = "aniglass_prefs")

class UserPreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("dark_mode")
    private val lastEpisodeSyncKey = longPreferencesKey("last_episode_sync_ms")
    private val alertsEnabledKey = booleanPreferencesKey("alerts_enabled")
    private val preferredProvidersKey = stringSetPreferencesKey("preferred_providers")
    private val notifiedEpisodeIdsKey = stringSetPreferencesKey("notified_episode_ids")

    companion object {
        val DEFAULT_PROVIDERS = setOf(
            "MUSE_ASIA",
            "ANI_ONE",
            "CRUNCHYROLL",
            "TUBI",
            "RETROCRUSH"
        )
        private const val MAX_NOTIFIED_IDS = 200
    }

    val isDarkMode: Flow<Boolean> = context.aniGlassPrefs.data.map { prefs ->
        prefs[darkModeKey] ?: true
    }

    val lastEpisodeSyncMs: Flow<Long> = context.aniGlassPrefs.data.map { prefs ->
        prefs[lastEpisodeSyncKey] ?: 0L
    }

    val alertsEnabled: Flow<Boolean> = context.aniGlassPrefs.data.map { prefs ->
        prefs[alertsEnabledKey] ?: true
    }

    val preferredProviders: Flow<Set<String>> = context.aniGlassPrefs.data.map { prefs ->
        prefs[preferredProvidersKey] ?: DEFAULT_PROVIDERS
    }

    val notifiedEpisodeIds: Flow<Set<String>> = context.aniGlassPrefs.data.map { prefs ->
        prefs[notifiedEpisodeIdsKey] ?: emptySet()
    }

    suspend fun getAlertsEnabledNow(): Boolean = alertsEnabled.first()

    suspend fun getNotifiedEpisodeIdsNow(): Set<String> = notifiedEpisodeIds.first()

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

    suspend fun setAlertsEnabled(enabled: Boolean) {
        context.aniGlassPrefs.edit { prefs ->
            prefs[alertsEnabledKey] = enabled
        }
    }

    suspend fun setPreferredProviders(providers: Set<String>) {
        val sanitized = if (providers.isEmpty()) DEFAULT_PROVIDERS else providers
        context.aniGlassPrefs.edit { prefs ->
            prefs[preferredProvidersKey] = sanitized
        }
    }

    suspend fun togglePreferredProvider(providerKey: String) {
        context.aniGlassPrefs.edit { prefs ->
            val current = (prefs[preferredProvidersKey] ?: DEFAULT_PROVIDERS).toMutableSet()
            if (current.contains(providerKey)) {
                if (current.size > 1) current.remove(providerKey)
            } else {
                current.add(providerKey)
            }
            prefs[preferredProvidersKey] = current
        }
    }

    suspend fun addNotifiedEpisodeIds(newIds: Collection<String>) {
        if (newIds.isEmpty()) return
        context.aniGlassPrefs.edit { prefs ->
            val current = (prefs[notifiedEpisodeIdsKey] ?: emptySet()).toMutableList()
            newIds.forEach { id ->
                current.remove(id)
                current.add(id)
            }
            val trimmed = if (current.size > MAX_NOTIFIED_IDS) {
                current.takeLast(MAX_NOTIFIED_IDS)
            } else {
                current
            }
            prefs[notifiedEpisodeIdsKey] = trimmed.toSet()
        }
    }
}
