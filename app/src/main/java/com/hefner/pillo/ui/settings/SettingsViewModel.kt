package com.hefner.pillo.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.SettingsStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    val settings: StateFlow<SettingsStore.Snapshot> = container.settings.flow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.settings.snapshot)

    fun setSnoozeDefault(minutes: Int) {
        viewModelScope.launch { container.settings.setSnoozeDefault(minutes) }
    }

    fun setAutoSnoozeInCall(enabled: Boolean) {
        viewModelScope.launch { container.settings.setAutoSnoozeInCall(enabled) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { container.settings.setThemeMode(mode) }
    }

    fun setClock24h(enabled: Boolean) {
        viewModelScope.launch { container.settings.setClock24h(enabled) }
    }

    fun setAlarmSoundUri(uri: String) {
        viewModelScope.launch { container.settings.setAlarmSoundUri(uri) }
    }
}
