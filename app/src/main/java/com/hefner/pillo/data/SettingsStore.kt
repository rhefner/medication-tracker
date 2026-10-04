package com.hefner.pillo.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

private val Context.pilloDataStore by preferencesDataStore(name = "pillo_settings")

/** User-configurable app settings, persisted in DataStore. */
class SettingsStore(@Suppress("unused") private val dao: PilloDao, private val context: Context) {

    data class Snapshot(
        val snoozeDefaultMinutes: Int = 10,
        val autoSnoozeInCall: Boolean = true,
        /** false = 12-hour clock (h:mm a), true = 24-hour (HH:mm). */
        val clock24h: Boolean = false,
        /** "system" | "dark" | "light". */
        val themeMode: String = "system",
        /** Custom alarm sound; empty = system default alarm. */
        val alarmSoundUri: String = "",
    )

    private val _state = MutableStateFlow(Snapshot())

    /** Last-known snapshot, updated on every change. Safe to read from any thread. */
    val snapshot: Snapshot get() = _state.value

    /** Observable settings stream. */
    val flow: StateFlow<Snapshot> = _state.asStateFlow()

    private val store get() = context.applicationContext.pilloDataStore

    private val KEY_SNOOZE = intPreferencesKey("snooze_default_min")
    private val KEY_IN_CALL = booleanPreferencesKey("auto_snooze_in_call")
    private val KEY_CLOCK24 = booleanPreferencesKey("clock_24h")
    private val KEY_THEME = stringPreferencesKey("theme_mode")
    private val KEY_SOUND = stringPreferencesKey("alarm_sound_uri")

    /** Loads persisted values into memory. Call once at app start. */
    suspend fun refresh() {
        val prefs = store.data.first()
        _state.value = Snapshot(
            snoozeDefaultMinutes = prefs[KEY_SNOOZE] ?: 10,
            autoSnoozeInCall = prefs[KEY_IN_CALL] ?: true,
            clock24h = prefs[KEY_CLOCK24] ?: false,
            themeMode = prefs[KEY_THEME] ?: "system",
            alarmSoundUri = prefs[KEY_SOUND] ?: "",
        )
    }

    suspend fun setSnoozeDefault(minutes: Int) {
        val v = minutes.coerceIn(5, 60)
        store.edit { it[KEY_SNOOZE] = v }
        refresh()
    }

    suspend fun setAutoSnoozeInCall(enabled: Boolean) {
        store.edit { it[KEY_IN_CALL] = enabled }
        refresh()
    }

    suspend fun setClock24h(enabled: Boolean) {
        store.edit { it[KEY_CLOCK24] = enabled }
        refresh()
    }

    suspend fun setThemeMode(mode: String) {
        require(mode in THEME_MODES) { "unknown theme mode: $mode" }
        store.edit { it[KEY_THEME] = mode }
        refresh()
    }

    /** Empty string resets to the system default alarm sound. */
    suspend fun setAlarmSoundUri(uri: String) {
        store.edit { it[KEY_SOUND] = uri }
        refresh()
    }

    companion object {
        val SNOOZE_OPTIONS = listOf(5, 10, 15, 30, 60)
        val THEME_MODES = listOf("system", "dark", "light")
        val THEME_LABELS = mapOf("system" to "Follow system", "dark" to "Dark", "light" to "Light")
        val CLOCK_LABELS = mapOf(false to "12-hour", true to "24-hour")
    }
}
