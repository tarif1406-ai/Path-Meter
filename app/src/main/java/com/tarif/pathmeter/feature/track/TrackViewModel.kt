package com.tarif.pathmeter.feature.track

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.model.MapLayerMode
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.data.repository.SettingsRepository
import com.tarif.pathmeter.data.repository.TelemetryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class TrackUiState(
    val activeMode: MovementMode = MovementMode.CAR,
    val settings: AppSettings = AppSettings(),
    val telemetry: GpsTelemetrySnapshot = GpsTelemetrySnapshot(),
    val mapLayerMode: MapLayerMode = MapLayerMode.OFFLINE_CANVAS,
    val recordingState: RecordingState = RecordingState.IDLE,
    val recordedDistanceMeters: Double? = null,
    val elapsedTimeMs: Long? = null,
    val movingTimeMs: Long? = null,
)

class TrackViewModel(
    settingsRepository: SettingsRepository,
    telemetryRepository: TelemetryRepository,
) : ViewModel() {

    private val mapLayerMode = MutableStateFlow(MapLayerMode.OFFLINE_CANVAS)

    val uiState: StateFlow<TrackUiState> = combine(
        telemetryRepository.activeMode,
        settingsRepository.settings,
        telemetryRepository.telemetry,
        mapLayerMode,
    ) { mode, settings, telemetry, layerMode ->
        TrackUiState(
            activeMode = mode,
            settings = settings,
            telemetry = telemetry,
            mapLayerMode = layerMode,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrackUiState(),
    )

    fun setMapLayerMode(mode: MapLayerMode) {
        mapLayerMode.value = mode
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val telemetryRepository: TelemetryRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TrackViewModel(settingsRepository, telemetryRepository) as T
        }
    }
}
