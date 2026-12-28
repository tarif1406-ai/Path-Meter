package com.tarif.pathmeter.data.repository

import android.content.Context
import android.os.SystemClock
import com.tarif.pathmeter.core.alerts.SpeedAlertController
import com.tarif.pathmeter.core.gps.FilteredTelemetryOutput
import com.tarif.pathmeter.core.gps.GpsSpeedFilter
import com.tarif.pathmeter.core.gps.LocationEngine
import com.tarif.pathmeter.core.gps.LocationEngineListener
import com.tarif.pathmeter.core.gps.LocationEngineStartResult
import com.tarif.pathmeter.core.gps.RawGpsFix
import com.tarif.pathmeter.core.gps.SatelliteSummary
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.model.GpsSignalQuality
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.permission.PermissionRequirements
import com.tarif.pathmeter.core.service.LocationTrackingService
import com.tarif.pathmeter.core.tracking.LiveRouteRecorder
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface TelemetryRepository {
    val telemetry: StateFlow<GpsTelemetrySnapshot>
    val activeMode: StateFlow<MovementMode>
    val liveTrack: StateFlow<LiveTrackSnapshot>
    fun setActiveMode(mode: MovementMode)
    fun startListening()
    fun stopListening()
    fun refreshDeviceCapabilityStatus()
    fun resetSessionStats()
    fun startTracking()
    fun pauseTracking()
    fun resumeTracking()
    fun stopTracking()
    fun clearTrack()
    fun onForegroundChanged(inForeground: Boolean)
    fun release()
}

/**
 * Live offline-first GPS telemetry repository combining Android LocationManager (GPS_PROVIDER),
 * GnssStatus satellites, adaptive low-latency filtering, stale/signal-lost watchdog, and alerts.
 */
class LiveGpsTelemetryRepository(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val tripRepository: TripRepository? = null,
) : TelemetryRepository, LocationEngineListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val locationEngine = LocationEngine(context)
    private val speedFilter = GpsSpeedFilter()
    private val routeRecorder = LiveRouteRecorder()
    private val alertController = SpeedAlertController(context)

    private var latestSettings = AppSettings()
    private var defaultModeSynced = false
    private var wantListening = false
    private var isInForeground = true
    private var isAttaching = false
    private var watchdogJob: Job? = null
    private var wasSignalLost = false

    private val _activeMode = MutableStateFlow(MovementMode.CAR)
    override val activeMode: StateFlow<MovementMode> = _activeMode.asStateFlow()

    private val _telemetry = MutableStateFlow(buildInitialSnapshot())
    override val telemetry: StateFlow<GpsTelemetrySnapshot> = _telemetry.asStateFlow()

    private val _liveTrack = MutableStateFlow(routeRecorder.snapshot())
    override val liveTrack: StateFlow<LiveTrackSnapshot> = _liveTrack.asStateFlow()

    init {
        scope.launch {
            settingsRepository.settings.collectLatest { settings ->
                val previousProfile = latestSettings.gpsUpdateProfile
                latestSettings = settings
                if (!defaultModeSynced) {
                    defaultModeSynced = true
                    _activeMode.value = settings.defaultMode
                }
                if (wantListening && previousProfile != settings.gpsUpdateProfile) {
                    attachEngineIfReady()
                }
                updateOverLimitFlag()
            }
        }
    }

    override fun setActiveMode(mode: MovementMode) {
        _activeMode.value = mode
        updateOverLimitFlag()
    }

    override fun startListening() {
        wantListening = true
        attachEngineIfReady()
        startWatchdog()
    }

    override fun stopListening() {
        wantListening = false
        watchdogJob?.cancel()
        watchdogJob = null
        locationEngine.stop()
        _telemetry.update { it.copy(isListening = false) }
    }

    override fun refreshDeviceCapabilityStatus() {
        if (wantListening) {
            attachEngineIfReady()
        } else {
            val hasFine = PermissionRequirements.hasFineLocation(context)
            val coarseOnly = PermissionRequirements.hasOnlyCoarseLocation(context)
            val providerEnabled = locationEngine.isProviderEnabled()
            _telemetry.update { current ->
                current.copy(
                    hasLocationPermission = hasFine,
                    isCoarseLocationOnly = coarseOnly,
                    isGpsProviderEnabled = providerEnabled,
                    connectionState = when {
                        !hasFine -> GpsConnectionState.PERMISSION_REQUIRED
                        !providerEnabled -> GpsConnectionState.GPS_DISABLED
                        else -> current.connectionState
                    },
                )
            }
        }
    }

    override fun resetSessionStats() {
        speedFilter.resetSessionStats()
        _telemetry.update { it.copy(maxSpeedMs = null, avgSpeedMs = null) }
    }

    override fun onForegroundChanged(inForeground: Boolean) {
        isInForeground = inForeground
        if (inForeground) {
            startListening()
        } else {
            val activeState = routeRecorder.snapshot().recordingState
            if (activeState == RecordingState.IDLE) {
                stopListening()
            } else {
                // Keep GPS & watchdog active for screen-off foreground service tracking.
                startListening()
            }
        }
    }

    override fun startTracking() {
        _liveTrack.value = routeRecorder.start(SystemClock.elapsedRealtime())
        startListening()
        LocationTrackingService.start(context)
    }

    override fun pauseTracking() {
        _liveTrack.value = routeRecorder.pause(SystemClock.elapsedRealtime())
    }

    override fun resumeTracking() {
        _liveTrack.value = routeRecorder.resume(SystemClock.elapsedRealtime())
        startListening()
        if (!LocationTrackingService.isRunning && isInForeground) {
            LocationTrackingService.start(context)
        }
    }

    override fun stopTracking() {
        val completed = routeRecorder.stop(SystemClock.elapsedRealtime())
        _liveTrack.value = completed
        LocationTrackingService.stop(context)
        if (!isInForeground) {
            stopListening()
        }
        if (tripRepository != null && completed.hasCompletedSession &&
            (completed.points.isNotEmpty() || completed.totalDistanceMeters > 0.0)
        ) {
            val modeSnapshot = _activeMode.value
            val endMs = System.currentTimeMillis()
            scope.launch(Dispatchers.IO) {
                runCatching {
                    tripRepository.saveCompletedTrack(
                        track = completed,
                        mode = modeSnapshot,
                        endTimeMs = endMs,
                    )
                }
            }
        }
    }

    override fun clearTrack() {
        _liveTrack.value = routeRecorder.clear()
    }

    override fun release() {
        stopListening()
        alertController.release()
        scope.cancel()
    }

    override fun onGpsFix(fix: RawGpsFix) {
        val output = speedFilter.processFix(fix, _activeMode.value)
        if (output.connectionState == GpsConnectionState.LOCKED ||
            output.connectionState == GpsConnectionState.SIGNAL_WEAK
        ) {
            wasSignalLost = false
        }
        applyFilteredOutput(output)

        if (output.accepted) {
            _liveTrack.value = routeRecorder.onAcceptedFix(
                fix = fix,
                mode = _activeMode.value,
                filteredSpeedMs = output.currentSpeedMs,
                isStationary = output.isStationary,
                horizontalAccuracyMeters = output.horizontalAccuracyMeters,
                speedAccuracyMs = output.speedAccuracyMs,
                nowElapsedMs = SystemClock.elapsedRealtime(),
            )
        }
    }

    override fun onSatelliteStatus(summary: SatelliteSummary) {
        _telemetry.update { current ->
            current.copy(
                satellitesInView = summary.satellitesInView,
                satellitesUsed = summary.satellitesUsed,
                meanCn0DbHz = summary.meanCn0DbHz,
            )
        }
    }

    override fun onProviderAvailabilityChanged(enabled: Boolean) {
        if (!enabled) {
            wasSignalLost = false
            speedFilter.clearAll()
            _telemetry.update { current ->
                current.copy(
                    isGpsProviderEnabled = false,
                    isListening = false,
                    connectionState = GpsConnectionState.GPS_DISABLED,
                    signalQuality = GpsSignalQuality.UNAVAILABLE,
                    currentSpeedMs = null,
                    rawSpeedMs = null,
                    horizontalAccuracyMeters = null,
                    speedAccuracyMs = null,
                    altitudeMeters = null,
                    bearingDegrees = null,
                    satellitesInView = null,
                    satellitesUsed = null,
                    meanCn0DbHz = null,
                    lastFixAgeSeconds = null,
                    isStationary = false,
                    isStale = false,
                    isOverSpeedLimit = false,
                    reconnectionAttempts = 0,
                )
            }
        } else {
            val hasFine = PermissionRequirements.hasFineLocation(context)
            val coarseOnly = PermissionRequirements.hasOnlyCoarseLocation(context)
            _telemetry.update { current ->
                current.copy(
                    hasLocationPermission = hasFine,
                    isCoarseLocationOnly = coarseOnly,
                    isGpsProviderEnabled = true,
                    connectionState = if (hasFine) {
                        GpsConnectionState.SEARCHING
                    } else {
                        GpsConnectionState.PERMISSION_REQUIRED
                    },
                )
            }
            if (wantListening && !locationEngine.isRunning()) {
                attachEngineIfReady()
            }
        }
    }

    private fun attachEngineIfReady() {
        if (isAttaching) return
        isAttaching = true
        try {
            val result = locationEngine.start(latestSettings.gpsUpdateProfile, this)
            val hasFine = PermissionRequirements.hasFineLocation(context)
            val coarseOnly = PermissionRequirements.hasOnlyCoarseLocation(context)
            val providerEnabled = locationEngine.isProviderEnabled()

            when (result) {
                LocationEngineStartResult.PERMISSION_MISSING -> {
                    _telemetry.update {
                        it.copy(
                            hasLocationPermission = false,
                            isCoarseLocationOnly = false,
                            isGpsProviderEnabled = providerEnabled,
                            isListening = false,
                            connectionState = GpsConnectionState.PERMISSION_REQUIRED,
                            currentSpeedMs = null,
                            rawSpeedMs = null,
                            isOverSpeedLimit = false,
                            reconnectionAttempts = 0,
                        )
                    }
                }

                LocationEngineStartResult.PRECISE_PERMISSION_REQUIRED -> {
                    _telemetry.update {
                        it.copy(
                            hasLocationPermission = false,
                            isCoarseLocationOnly = true,
                            isGpsProviderEnabled = providerEnabled,
                            isListening = false,
                            connectionState = GpsConnectionState.PERMISSION_REQUIRED,
                            currentSpeedMs = null,
                            rawSpeedMs = null,
                            isOverSpeedLimit = false,
                            reconnectionAttempts = 0,
                        )
                    }
                }

                LocationEngineStartResult.PROVIDER_DISABLED -> {
                    wasSignalLost = false
                    _telemetry.update {
                        it.copy(
                            hasLocationPermission = hasFine,
                            isCoarseLocationOnly = coarseOnly,
                            isGpsProviderEnabled = false,
                            isListening = false,
                            connectionState = GpsConnectionState.GPS_DISABLED,
                            currentSpeedMs = null,
                            rawSpeedMs = null,
                            isOverSpeedLimit = false,
                            reconnectionAttempts = 0,
                        )
                    }
                }

                LocationEngineStartResult.STARTED -> {
                    _telemetry.update { current ->
                        val nextState = when (current.connectionState) {
                            GpsConnectionState.ENGINE_OFFLINE,
                            GpsConnectionState.PERMISSION_REQUIRED,
                            GpsConnectionState.GPS_DISABLED,
                            -> GpsConnectionState.SEARCHING
                            else -> current.connectionState
                        }
                        current.copy(
                            hasLocationPermission = true,
                            isCoarseLocationOnly = false,
                            isGpsProviderEnabled = true,
                            isListening = true,
                            connectionState = nextState,
                        )
                    }
                }

                LocationEngineStartResult.FAILED -> {
                    _telemetry.update { current ->
                        current.copy(
                            hasLocationPermission = hasFine,
                            isCoarseLocationOnly = coarseOnly,
                            isGpsProviderEnabled = providerEnabled,
                            isListening = false,
                            connectionState = GpsConnectionState.ENGINE_OFFLINE,
                        )
                    }
                }
            }
        } finally {
            isAttaching = false
        }
    }

    private fun startWatchdog() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                _liveTrack.value = routeRecorder.tick(SystemClock.elapsedRealtime())
                val current = _telemetry.value
                val providerEnabledNow = locationEngine.isProviderEnabled()
                if (providerEnabledNow != current.isGpsProviderEnabled) {
                    onProviderAvailabilityChanged(providerEnabledNow)
                    continue
                }
                if (!current.hasLocationPermission || !providerEnabledNow) {
                    if (wantListening && PermissionRequirements.hasFineLocation(context) && providerEnabledNow) {
                        attachEngineIfReady()
                    }
                    continue
                }

                if (wantListening && !locationEngine.isRunning()) {
                    attachEngineIfReady()
                }

                val output = speedFilter.evaluateFreshness(SystemClock.elapsedRealtimeNanos())
                if (output.connectionState == GpsConnectionState.SIGNAL_LOST) {
                    if (!wasSignalLost && current.lastValidFixTimestampMs != null) {
                        wasSignalLost = true
                        alertController.onGpsSignalLost(latestSettings)
                    }
                    _telemetry.update { it.copy(reconnectionAttempts = it.reconnectionAttempts + 1) }
                }
                applyFilteredOutput(output)
            }
        }
    }

    private fun applyFilteredOutput(output: FilteredTelemetryOutput) {
        val mode = _activeMode.value
        val limitMs = latestSettings.speedLimitKmhFor(mode) / 3.6f
        val isOverLimit = output.currentSpeedMs != null &&
            !output.isStale &&
            output.currentSpeedMs > limitMs

        if (isOverLimit && output.currentSpeedMs != null) {
            alertController.onSpeedLimitExceeded(
                settings = latestSettings,
                mode = mode,
                currentSpeedMs = output.currentSpeedMs,
            )
        }

        val isHealthyFix = output.connectionState == GpsConnectionState.LOCKED ||
            output.connectionState == GpsConnectionState.SIGNAL_WEAK

        _telemetry.update { current ->
            current.copy(
                connectionState = if (!current.hasLocationPermission) {
                    GpsConnectionState.PERMISSION_REQUIRED
                } else if (!current.isGpsProviderEnabled) {
                    GpsConnectionState.GPS_DISABLED
                } else {
                    output.connectionState
                },
                signalQuality = output.signalQuality,
                currentSpeedMs = output.currentSpeedMs,
                rawSpeedMs = output.rawSpeedMs,
                maxSpeedMs = output.maxSpeedMs,
                avgSpeedMs = output.avgSpeedMs,
                horizontalAccuracyMeters = output.horizontalAccuracyMeters,
                speedAccuracyMs = output.speedAccuracyMs,
                altitudeMeters = output.altitudeMeters,
                bearingDegrees = output.bearingDegrees,
                lastValidFixTimestampMs = output.lastValidFixTimestampMs,
                lastFixAgeSeconds = output.lastFixAgeSeconds,
                isStationary = output.isStationary,
                isStale = output.isStale,
                isOverSpeedLimit = isOverLimit,
                reconnectionAttempts = if (isHealthyFix) 0 else current.reconnectionAttempts,
            )
        }
    }

    private fun updateOverLimitFlag() {
        _telemetry.update { current ->
            val speed = current.currentSpeedMs
            val limitMs = latestSettings.speedLimitKmhFor(_activeMode.value) / 3.6f
            current.copy(
                isOverSpeedLimit = speed != null && !current.isStale && speed > limitMs,
            )
        }
    }

    private fun buildInitialSnapshot(): GpsTelemetrySnapshot {
        val hasFine = PermissionRequirements.hasFineLocation(context)
        val coarseOnly = PermissionRequirements.hasOnlyCoarseLocation(context)
        val providerEnabled = locationEngine.isProviderEnabled()
        return GpsTelemetrySnapshot(
            connectionState = when {
                !hasFine -> GpsConnectionState.PERMISSION_REQUIRED
                !providerEnabled -> GpsConnectionState.GPS_DISABLED
                else -> GpsConnectionState.ENGINE_OFFLINE
            },
            hasLocationPermission = hasFine,
            isCoarseLocationOnly = coarseOnly,
            isGpsProviderEnabled = providerEnabled,
        )
    }
}
