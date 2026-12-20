package com.averyanov.svitloonline.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.averyanov.svitloonline.data.model.SchedulePayload
import com.averyanov.svitloonline.data.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "svitlo_prefs")

data class CachedScheduleState(
    val payload: SchedulePayload?,
    val lastSuccessEpochMs: Long,
    val lastSyncFailed: Boolean,
    val lastErrorMessage: String,
    val shiftWarningMessage: String
)

class SettingsRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_SETTINGS_JSON]
        if (raw.isNullOrBlank()) {
            UserSettings()
        } else {
            runCatching { json.decodeFromString<UserSettings>(raw) }.getOrDefault(UserSettings())
        }
    }

    val cachedScheduleFlow: Flow<CachedScheduleState> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_CACHED_SCHEDULE]
        val payload = raw?.let {
            runCatching { json.decodeFromString<SchedulePayload>(it) }.getOrNull()
        }
        CachedScheduleState(
            payload = payload,
            lastSuccessEpochMs = prefs[KEY_LAST_SUCCESS_MS] ?: 0L,
            lastSyncFailed = prefs[KEY_LAST_SYNC_FAILED] ?: false,
            lastErrorMessage = prefs[KEY_LAST_ERROR_MSG] ?: "",
            shiftWarningMessage = prefs[KEY_SHIFT_WARNING] ?: ""
        )
    }

    suspend fun getSettings(): UserSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SETTINGS_JSON]?.let {
                runCatching { json.decodeFromString<UserSettings>(it) }.getOrNull()
            } ?: UserSettings()
            val updated = transform(current)
            prefs[KEY_SETTINGS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun saveScheduleSuccess(
        payload: SchedulePayload,
        shiftMessage: String? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_CACHED_SCHEDULE] = json.encodeToString(payload)
            prefs[KEY_LAST_SUCCESS_MS] = System.currentTimeMillis()
            prefs[KEY_LAST_SYNC_FAILED] = false
            prefs[KEY_LAST_ERROR_MSG] = ""
            if (shiftMessage != null) {
                prefs[KEY_SHIFT_WARNING] = shiftMessage
            }
        }
    }

    suspend fun saveScheduleFailure(errorMessage: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_SYNC_FAILED] = true
            prefs[KEY_LAST_ERROR_MSG] = errorMessage
        }
    }

    suspend fun clearShiftWarning() {
        context.dataStore.edit { prefs ->
            prefs[KEY_SHIFT_WARNING] = ""
        }
    }

    suspend fun getCachedState(): CachedScheduleState = cachedScheduleFlow.first()

    companion object {
        private val KEY_SETTINGS_JSON = stringPreferencesKey("settings_json")
        private val KEY_CACHED_SCHEDULE = stringPreferencesKey("cached_schedule_json")
        private val KEY_LAST_SUCCESS_MS = longPreferencesKey("last_success_ms")
        private val KEY_LAST_SYNC_FAILED = booleanPreferencesKey("last_sync_failed")
        private val KEY_LAST_ERROR_MSG = stringPreferencesKey("last_error_msg")
        private val KEY_SHIFT_WARNING = stringPreferencesKey("shift_warning")

        fun formatCacheFreshness(state: CachedScheduleState): String {
            if (state.lastSuccessEpochMs == 0L) {
                return if (state.lastSyncFailed) "помилка оновлення" else "ще не оновлювалось"
            }
            val diffMin = ((System.currentTimeMillis() - state.lastSuccessEpochMs) / 60_000L)
                .coerceAtLeast(0L)
            val timeText = when {
                diffMin < 1L -> "щойно"
                diffMin < 60L -> "$diffMin хв тому"
                else -> "${diffMin / 60} год ${diffMin % 60} хв тому"
            }
            return if (state.lastSyncFailed) {
                "помилка оновлення, показано старий графік ($timeText)"
            } else {
                "оновлено $timeText"
            }
        }
    }
}
