package com.hefner.pillo.data

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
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
        /** ux22 W1: Material You dynamic color on Android 12+ (default off: keep brand greens). */
        val dynamicColor: Boolean = false,
        /** Custom alarm sound; empty = system default alarm. */
        val alarmSoundUri: String = "",
        /** True once the user dismissed the first-run welcome card on Home. */
        val welcomeDismissed: Boolean = false,
        /** ux31 F1b: True once the user dismissed the battery-optimization warning banner. */
        val batteryOptDismissed: Boolean = false,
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
    private val KEY_WELCOME = booleanPreferencesKey("welcome_dismissed")
    private val KEY_DYNAMIC = booleanPreferencesKey("dynamic_color")
    private val KEY_BATTERY_DISMISSED = booleanPreferencesKey("battery_opt_dismissed")

    /** Loads persisted values into memory. Call once at app start. */
    suspend fun refresh() {
        val prefs = store.data.first()
        // Validate on READ too: a sound file deleted since it was picked must degrade
        // to the system default rather than keep silently silencing every alarm.
        val stored = prefs[KEY_SOUND] ?: ""
        val sound = stored.takeIf { it.isBlank() || isPlayableSound(it) } ?: ""
        _state.value = Snapshot(
            snoozeDefaultMinutes = prefs[KEY_SNOOZE] ?: 10,
            autoSnoozeInCall = prefs[KEY_IN_CALL] ?: true,
            clock24h = prefs[KEY_CLOCK24] ?: false,
            themeMode = prefs[KEY_THEME] ?: "system",
            dynamicColor = prefs[KEY_DYNAMIC] ?: false,
            alarmSoundUri = sound,
            welcomeDismissed = prefs[KEY_WELCOME] ?: false,
            batteryOptDismissed = prefs[KEY_BATTERY_DISMISSED] ?: false,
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

    suspend fun setDynamicColor(enabled: Boolean) {
        store.edit { it[KEY_DYNAMIC] = enabled }
        refresh()
    }

    /**
     * True when [uri] names a sound the device can actually play right now: the
     * system default alarm, or a ringtone whose URI resolves through
     * RingtoneManager / an openable content stream. An unvalidated, unresolvable
     * content:// URI would pin the alarm channel to a sound that plays nothing —
     * silent alarms with no fallback — so anything failing this probe is rejected.
     */
    private fun isPlayableSound(uri: String): Boolean {
        if (uri.isBlank()) return false
        val app = context.applicationContext
        val defaultAlarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (defaultAlarm != null && uri == defaultAlarm.toString()) return true
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return false
        if (parsed.scheme == null) return false
        val ringtoneOk = runCatching { RingtoneManager.getRingtone(app, parsed) != null }.getOrDefault(false)
        if (ringtoneOk) return true
        return runCatching {
            app.contentResolver.openInputStream(parsed)?.use { true } ?: false
        }.getOrDefault(false)
    }

    /**
     * Empty string resets to the system default alarm sound. A non-empty URI is only
     * persisted when it currently resolves to a playable sound; an unresolvable URI
     * resets the setting to the default instead of persisting a silently-dead sound.
     */
    suspend fun setAlarmSoundUri(uri: String) {
        val validated = if (uri.isBlank() || isPlayableSound(uri)) uri else ""
        store.edit { it[KEY_SOUND] = validated }
        refresh()
    }

    suspend fun setWelcomeDismissed(dismissed: Boolean) {
        store.edit { it[KEY_WELCOME] = dismissed }
        refresh()
    }

    suspend fun setBatteryOptDismissed(dismissed: Boolean) {
        store.edit { it[KEY_BATTERY_DISMISSED] = dismissed }
        refresh()
    }

    companion object {
        val SNOOZE_OPTIONS = listOf(5, 10, 15, 30, 60)
        val THEME_MODES = listOf("system", "dark", "light")
        val THEME_LABELS = mapOf("system" to "Follow system", "dark" to "Dark", "light" to "Light")
        val CLOCK_LABELS = mapOf(false to "12-hour", true to "24-hour")
    }
}
