package com.tarif.pathmeter.feature.speed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.SpeedUnit
import com.tarif.pathmeter.data.repository.SettingsRepository
import com.tarif.pathmeter.data.repository.TelemetryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SpeedUiState(
    val activeMode: MovementMode = MovementMode.CAR,
    val settings: AppSettings = AppSettings(),
    val telemetry: GpsTelemetrySnapshot = GpsTelemetrySnapshot(),
)

class SpeedViewModel(
    private val settingsRepository: SettingsRepository,
    private val telemetryRepository: TelemetryRepository,
) : ViewModel() {

    val uiState: StateFlow<SpeedUiState> = combine(
        telemetryRepository.activeMode,
        settingsRepository.settings,
        telemetryRepository.telemetry,
    ) { mode, settings, telemetry ->
        SpeedUiState(
            activeMode = mode,
            settings = settings,
            telemetry = telemetry,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SpeedUiState(),
    )

    fun selectMode(mode: MovementMode) {
        telemetryRepository.setActiveMode(mode)
        viewModelScope.launch {
            settingsRepository.setDefaultMode(mode)
        }
    }

    fun selectUnit(unit: SpeedUnit) {
        viewModelScope.launch {
            settingsRepository.setSpeedUnit(unit)
        }
    }

    fun refreshCapabilities() {
        telemetryRepository.refreshDeviceCapabilityStatus()
    }

    fun resetSessionStats() {
        telemetryRepository.resetSessionStats()
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val telemetryRepository: TelemetryRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SpeedViewModel(settingsRepository, telemetryRepository) as T
        }
    }
}
