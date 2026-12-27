package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.melodyImporterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "melody_importer_prefs"
)

data class LocalSeederCheckpoint(
    val currentChannelIndex: Int = 0,
    val nextPageToken: String? = null,
    val totalSynced: Int = 0,
    val completed: Boolean = false,
    val quotaExhaustedDate: String? = null,
)

/**
 * Private on-device preference store for the client-side YouTube Data API v3 key,
 * optional custom Ethiopian channel handles, and automatic seeder fallback checkpoint.
 */
class ImporterPrefs(private val context: Context) {

    private val apiKeyPref = stringPreferencesKey("youtube_api_key")
    private val extraChannelsPref = stringPreferencesKey("youtube_extra_channels")
    private val seederChannelIndexPref = intPreferencesKey("seeder_channel_index")
    private val seederNextPageTokenPref = stringPreferencesKey("seeder_next_page_token")
    private val seederTotalSyncedPref = intPreferencesKey("seeder_total_synced")
    private val seederCompletedPref = booleanPreferencesKey("seeder_completed")
    private val seederQuotaDatePref = stringPreferencesKey("seeder_quota_date")

    val youtubeApiKey: Flow<String> = context.melodyImporterDataStore.data
        .catch { err ->
            if (err is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw err
        }
        .map { prefs -> prefs[apiKeyPref].orEmpty() }

    val extraChannels: Flow<String> = context.melodyImporterDataStore.data
        .catch { err ->
            if (err is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw err
        }
        .map { prefs -> prefs[extraChannelsPref].orEmpty() }

    suspend fun saveYouTubeApiKey(key: String) {
        context.melodyImporterDataStore.edit { prefs ->
            val cleaned = key.trim()
            if (cleaned.isEmpty()) prefs.remove(apiKeyPref)
            else prefs[apiKeyPref] = cleaned
        }
    }

    suspend fun saveExtraChannels(raw: String) {
        context.melodyImporterDataStore.edit { prefs ->
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) prefs.remove(extraChannelsPref)
            else prefs[extraChannelsPref] = cleaned
        }
    }

    suspend fun readSeederCheckpoint(): LocalSeederCheckpoint {
        val prefs = context.melodyImporterDataStore.data
            .catch { err ->
                if (err is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
                else throw err
            }
            .first()
        return LocalSeederCheckpoint(
            currentChannelIndex = prefs[seederChannelIndexPref] ?: 0,
            nextPageToken = prefs[seederNextPageTokenPref]?.takeIf { it.isNotBlank() },
            totalSynced = prefs[seederTotalSyncedPref] ?: 0,
            completed = prefs[seederCompletedPref] ?: false,
            quotaExhaustedDate = prefs[seederQuotaDatePref]?.takeIf { it.isNotBlank() },
        )
    }

    suspend fun saveSeederCheckpoint(checkpoint: LocalSeederCheckpoint) {
        context.melodyImporterDataStore.edit { prefs ->
            prefs[seederChannelIndexPref] = checkpoint.currentChannelIndex.coerceAtLeast(0)
            if (checkpoint.nextPageToken.isNullOrBlank()) prefs.remove(seederNextPageTokenPref)
            else prefs[seederNextPageTokenPref] = checkpoint.nextPageToken
            prefs[seederTotalSyncedPref] = checkpoint.totalSynced.coerceAtLeast(0)
            prefs[seederCompletedPref] = checkpoint.completed
            if (checkpoint.quotaExhaustedDate.isNullOrBlank()) prefs.remove(seederQuotaDatePref)
            else prefs[seederQuotaDatePref] = checkpoint.quotaExhaustedDate
        }
    }
}
