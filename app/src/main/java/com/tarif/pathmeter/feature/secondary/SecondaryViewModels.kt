package com.tarif.pathmeter.feature.secondary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.model.GpsUpdateProfile
import com.tarif.pathmeter.core.model.HistoryDateFilter
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.model.SpeedUnit
import com.tarif.pathmeter.core.model.TripSummary
import com.tarif.pathmeter.data.repository.OfflineMapRepository
import com.tarif.pathmeter.data.repository.SettingsRepository
import com.tarif.pathmeter.data.repository.TelemetryRepository
import com.tarif.pathmeter.data.repository.TripRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StatisticsUiState(
    val settings: AppSettings = AppSettings(),
    val tripCount: Int = 0,
    val totalDistanceMeters: Double? = null,
    val avgSpeedMs: Float? = null,
    val maxSpeedMs: Float? = null,
    val movingTimeMs: Long? = null,
    val stoppedTimeMs: Long? = null,
    val totalDurationMs: Long? = null,
    val elevationGainMeters: Double? = null,
    val elevationLossMeters: Double? = null,
)

class StatisticsViewModel(
    settingsRepository: SettingsRepository,
    tripRepository: TripRepository,
) : ViewModel() {
    val uiState: StateFlow<StatisticsUiState> = combine(
        settingsRepository.settings,
        tripRepository.trips,
    ) { settings, trips ->
        StatisticsUiState(
            settings = settings,
            tripCount = trips.size,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatisticsUiState(),
    )

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val tripRepository: TripRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StatisticsViewModel(settingsRepository, tripRepository) as T
        }
    }
}

data class HistoryUiState(
    val selectedDateFilter: HistoryDateFilter = HistoryDateFilter.ALL,
    val selectedModeFilter: MovementMode? = null,
    val trips: List<TripSummary> = emptyList(),
)

class HistoryViewModel(
    tripRepository: TripRepository,
) : ViewModel() {
    private val selectedDateFilter = MutableStateFlow(HistoryDateFilter.ALL)
    private val selectedModeFilter = MutableStateFlow<MovementMode?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        selectedDateFilter,
        selectedModeFilter,
        tripRepository.trips,
    ) { dateFilter, modeFilter, trips ->
        val filtered = trips.filter { trip ->
            (modeFilter == null || trip.mode == modeFilter)
        }
        HistoryUiState(
            selectedDateFilter = dateFilter,
            selectedModeFilter = modeFilter,
            trips = filtered,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState(),
    )

    fun setDateFilter(filter: HistoryDateFilter) {
        selectedDateFilter.value = filter
    }

    fun setModeFilter(mode: MovementMode?) {
        selectedModeFilter.value = mode
    }

    class Factory(
        private val tripRepository: TripRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(tripRepository) as T
        }
    }
}

data class OfflineMapsUiState(
    val packs: List<OfflineMapRegionPack> = emptyList(),
    val totalBytesUsed: Long = 0L,
)

class OfflineMapsViewModel(
    offlineMapRepository: OfflineMapRepository,
) : ViewModel() {
    val uiState: StateFlow<OfflineMapsUiState> = offlineMapRepository.regionPacks
        .combine(MutableStateFlow(Unit)) { packs, _ ->
            OfflineMapsUiState(
                packs = packs,
                totalBytesUsed = packs.sumOf { it.sizeBytes },
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = OfflineMapsUiState(),
        )

    class Factory(
        private val offlineMapRepository: OfflineMapRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OfflineMapsViewModel(offlineMapRepository) as T
        }
    }
}

class GpsInfoViewModel(
    private val telemetryRepository: TelemetryRepository,
) : ViewModel() {
    val telemetry: StateFlow<GpsTelemetrySnapshot> = telemetryRepository.telemetry

    fun refresh() {
        telemetryRepository.refreshDeviceCapabilityStatus()
    }

    class Factory(
        private val telemetryRepository: TelemetryRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GpsInfoViewModel(telemetryRepository) as T
        }
    }
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val telemetryRepository: TelemetryRepository,
) : ViewModel() {
    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    fun setSpeedUnit(unit: SpeedUnit) = viewModelScope.launch {
        settingsRepository.setSpeedUnit(unit)
    }

    fun setDefaultMode(mode: MovementMode) = viewModelScope.launch {
        settingsRepository.setDefaultMode(mode)
        telemetryRepository.setActiveMode(mode)
    }

    fun setSpeedLimitKmh(mode: MovementMode, limitKmh: Int) = viewModelScope.launch {
        settingsRepository.setSpeedLimitKmh(mode, limitKmh)
    }

    fun setSoundAlertEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setSoundAlertEnabled(enabled)
    }

    fun setVibrationAlertEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setVibrationAlertEnabled(enabled)
    }

    fun setVoiceAnnouncementEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setVoiceAnnouncementEnabled(enabled)
    }

    fun setSignalLostAlertEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setSignalLostAlertEnabled(enabled)
    }

    fun setPureAmoledDarkTheme(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setPureAmoledDarkTheme(enabled)
    }

    fun setKeepScreenAlwaysOn(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setKeepScreenAlwaysOn(enabled)
    }

    fun setGpsUpdateProfile(profile: GpsUpdateProfile) = viewModelScope.launch {
        settingsRepository.setGpsUpdateProfile(profile)
    }

    fun setIncludeAccuracyInGpx(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setIncludeAccuracyInGpx(enabled)
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val telemetryRepository: TelemetryRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(settingsRepository, telemetryRepository) as T
        }
    }
}
