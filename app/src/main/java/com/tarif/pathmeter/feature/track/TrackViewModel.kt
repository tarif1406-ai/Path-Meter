package com.tarif.pathmeter.feature.track

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.model.MapLayerMode
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import com.tarif.pathmeter.data.repository.OfflineMapRepository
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
    val liveTrack: LiveTrackSnapshot = LiveTrackSnapshot(),
    val activeMapPack: OfflineMapRegionPack? = null,
)

class TrackViewModel(
    settingsRepository: SettingsRepository,
    private val telemetryRepository: TelemetryRepository,
    offlineMapRepository: OfflineMapRepository,
) : ViewModel() {

    private val mapLayerMode = MutableStateFlow(MapLayerMode.OFFLINE_CANVAS)

    private val activePackFlow = combine(
        offlineMapRepository.regionPacks,
        offlineMapRepository.selectedPackId,
    ) { packs, selectedId ->
        selectedId?.let { id -> packs.firstOrNull { it.id == id } } ?: packs.firstOrNull()
    }

    val uiState: StateFlow<TrackUiState> = combine(
        telemetryRepository.activeMode,
        settingsRepository.settings,
        telemetryRepository.telemetry,
        combine(mapLayerMode, activePackFlow) { layer, pack -> layer to pack },
        telemetryRepository.liveTrack,
    ) { mode, settings, telemetry, (layerMode, activePack), liveTrack ->
        TrackUiState(
            activeMode = mode,
            settings = settings,
            telemetry = telemetry,
            mapLayerMode = layerMode,
            liveTrack = liveTrack,
            activeMapPack = activePack,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrackUiState(),
    )

    fun setMapLayerMode(mode: MapLayerMode) {
        mapLayerMode.value = mode
    }

    fun startTracking() = telemetryRepository.startTracking()
    fun pauseTracking() = telemetryRepository.pauseTracking()
    fun resumeTracking() = telemetryRepository.resumeTracking()
    fun stopTracking() = telemetryRepository.stopTracking()
    fun clearTrack() = telemetryRepository.clearTrack()

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val telemetryRepository: TelemetryRepository,
        private val offlineMapRepository: OfflineMapRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TrackViewModel(settingsRepository, telemetryRepository, offlineMapRepository) as T
        }
    }
}
