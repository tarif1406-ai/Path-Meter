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

import com.tarif.pathmeter.core.export.GpxExporter
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import com.tarif.pathmeter.core.tracking.TrackedPoint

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
    val latestTripTitle: String? = null,
    val speedSeriesMs: List<Float> = emptyList(),
    val elevationSeriesM: List<Double> = emptyList(),
)

class StatisticsViewModel(
    settingsRepository: SettingsRepository,
    private val tripRepository: TripRepository,
) : ViewModel() {

    private val latestPoints = MutableStateFlow<List<TrackedPoint>>(emptyList())

    init {
        viewModelScope.launch {
            tripRepository.trips.collect { trips ->
                val newest = trips.firstOrNull()
                latestPoints.value = if (newest != null) {
                    runCatching { tripRepository.getPointsForTrip(newest.id) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
        }
    }

    val uiState: StateFlow<StatisticsUiState> = combine(
        settingsRepository.settings,
        tripRepository.trips,
        latestPoints,
    ) { settings, trips, points ->
        if (trips.isEmpty()) {
            StatisticsUiState(settings = settings)
        } else {
            val totalDist = trips.sumOf { it.totalDistanceMeters }
            val totalMoving = trips.sumOf { it.movingTimeMs }
            val totalStopped = trips.sumOf { it.stoppedTimeMs }
            val totalDuration = trips.sumOf { it.totalDurationMs }
            val avgMs = if (totalMoving >= 1_000L && totalDist > 0.0) {
                (totalDist / (totalMoving / 1000.0)).toFloat()
            } else {
                trips.map { it.avgSpeedMs }.filter { it > 0f }.average().takeIf { !it.isNaN() }?.toFloat()
            }
            val maxMs = trips.maxOfOrNull { it.maxSpeedMs }
            val gainValues = trips.mapNotNull { it.elevationGainMeters }
            val lossValues = trips.mapNotNull { it.elevationLossMeters }

            StatisticsUiState(
                settings = settings,
                tripCount = trips.size,
                totalDistanceMeters = totalDist,
                avgSpeedMs = avgMs,
                maxSpeedMs = maxMs,
                movingTimeMs = totalMoving,
                stoppedTimeMs = totalStopped,
                totalDurationMs = totalDuration,
                elevationGainMeters = if (gainValues.isNotEmpty()) gainValues.sum() else null,
                elevationLossMeters = if (lossValues.isNotEmpty()) lossValues.sum() else null,
                latestTripTitle = trips.firstOrNull()?.title,
                speedSeriesMs = points.mapNotNull { it.routePoint.speedMs },
                elevationSeriesM = points.mapNotNull { it.routePoint.altitudeMeters },
            )
        }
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
    val settings: AppSettings = AppSettings(),
    val selectedDateFilter: HistoryDateFilter = HistoryDateFilter.ALL,
    val selectedModeFilter: MovementMode? = null,
    val trips: List<TripSummary> = emptyList(),
    val selectedTrip: TripSummary? = null,
    val selectedTripPoints: List<TrackedPoint> = emptyList(),
) {
    fun selectedTripTrackSnapshot(): LiveTrackSnapshot {
        val trip = selectedTrip ?: return LiveTrackSnapshot()
        return LiveTrackSnapshot(
            points = selectedTripPoints,
            totalDistanceMeters = trip.totalDistanceMeters,
            elapsedTimeMs = trip.totalDurationMs,
            movingTimeMs = trip.movingTimeMs,
            stoppedTimeMs = trip.stoppedTimeMs,
            maxSpeedMs = trip.maxSpeedMs,
            avgSpeedMs = trip.avgSpeedMs,
            elevationGainMeters = trip.elevationGainMeters ?: 0.0,
            elevationLossMeters = trip.elevationLossMeters ?: 0.0,
            pointCount = selectedTripPoints.size,
            hasCompletedSession = true,
        )
    }
}

class HistoryViewModel(
    private val settingsRepository: SettingsRepository,
    private val tripRepository: TripRepository,
) : ViewModel() {
    private val selectedDateFilter = MutableStateFlow(HistoryDateFilter.ALL)
    private val selectedModeFilter = MutableStateFlow<MovementMode?>(null)
    private val selectedTripId = MutableStateFlow<Long?>(null)
    private val selectedTripPoints = MutableStateFlow<List<TrackedPoint>>(emptyList())

    val uiState: StateFlow<HistoryUiState> = combine(
        settingsRepository.settings,
        selectedDateFilter,
        selectedModeFilter,
        tripRepository.trips,
        combine(selectedTripId, selectedTripPoints) { id, pts -> id to pts },
    ) { settings, dateFilter, modeFilter, trips, (selId, selPts) ->
        val nowMs = System.currentTimeMillis()
        val cutoffMs = when (dateFilter) {
            HistoryDateFilter.ALL -> 0L
            HistoryDateFilter.TODAY -> nowMs - 24L * 60L * 60L * 1000L
            HistoryDateFilter.LAST_7_DAYS -> nowMs - 7L * 24L * 60L * 60L * 1000L
            HistoryDateFilter.LAST_30_DAYS -> nowMs - 30L * 24L * 60L * 60L * 1000L
        }
        val filtered = trips.filter { trip ->
            (modeFilter == null || trip.mode == modeFilter) &&
                trip.startTimeMs >= cutoffMs
        }
        val activeTrip = selId?.let { id -> trips.firstOrNull { it.id == id } }
        HistoryUiState(
            settings = settings,
            selectedDateFilter = dateFilter,
            selectedModeFilter = modeFilter,
            trips = filtered,
            selectedTrip = activeTrip,
            selectedTripPoints = if (activeTrip != null) selPts else emptyList(),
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

    fun selectTrip(trip: TripSummary) {
        selectedTripId.value = trip.id
        selectedTripPoints.value = emptyList()
        viewModelScope.launch {
            selectedTripPoints.value = runCatching {
                tripRepository.getPointsForTrip(trip.id)
            }.getOrDefault(emptyList())
        }
    }

    fun dismissTripDetail() {
        selectedTripId.value = null
        selectedTripPoints.value = emptyList()
    }

    fun renameTrip(tripId: Long, newTitle: String) {
        viewModelScope.launch {
            tripRepository.renameTrip(tripId, newTitle)
        }
    }

    fun deleteTrip(tripId: Long) {
        if (selectedTripId.value == tripId) {
            dismissTripDetail()
        }
        viewModelScope.launch {
            tripRepository.deleteTrip(tripId)
        }
    }

    fun buildGpxForSelected(): Pair<String, String>? {
        val state = uiState.value
        val trip = state.selectedTrip ?: return null
        val xml = GpxExporter.buildGpx(
            trip = trip,
            points = state.selectedTripPoints,
            includeAccuracyExtensions = state.settings.includeAccuracyInGpx,
        )
        return GpxExporter.suggestedFileName(trip) to xml
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val tripRepository: TripRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(settingsRepository, tripRepository) as T
        }
    }
}

data class OfflineMapsUiState(
    val packs: List<OfflineMapRegionPack> = emptyList(),
    val selectedPackId: String? = null,
    val totalBytesUsed: Long = 0L,
    val isImporting: Boolean = false,
)

class OfflineMapsViewModel(
    private val offlineMapRepository: OfflineMapRepository,
) : ViewModel() {
    private val isImporting = MutableStateFlow(false)

    val uiState: StateFlow<OfflineMapsUiState> = combine(
        offlineMapRepository.regionPacks,
        offlineMapRepository.selectedPackId,
        isImporting,
    ) { packs, selectedId, importing ->
        OfflineMapsUiState(
            packs = packs,
            selectedPackId = selectedId,
            totalBytesUsed = packs.sumOf { it.sizeBytes },
            isImporting = importing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OfflineMapsUiState(),
    )

    fun importPack(
        uri: android.net.Uri,
        displayNameHint: String,
        onResult: (Result<OfflineMapRegionPack>) -> Unit,
    ) {
        if (isImporting.value) return
        isImporting.value = true
        viewModelScope.launch {
            val result = offlineMapRepository.importPackFromUri(uri, displayNameHint)
            isImporting.value = false
            onResult(result)
        }
    }

    fun selectPack(packId: String) {
        offlineMapRepository.selectPack(packId)
    }

    fun deletePack(packId: String) {
        viewModelScope.launch {
            offlineMapRepository.deletePack(packId)
        }
    }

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
