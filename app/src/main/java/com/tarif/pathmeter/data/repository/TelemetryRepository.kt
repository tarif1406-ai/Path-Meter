package com.tarif.pathmeter.data.repository

import android.content.Context
import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.permission.PermissionRequirements
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

interface TelemetryRepository {
    val telemetry: StateFlow<GpsTelemetrySnapshot>
    val activeMode: StateFlow<MovementMode>
    fun setActiveMode(mode: MovementMode)
    fun refreshDeviceCapabilityStatus()
}

/**
 * Phase 1 standby repository: reports real device permission and GPS provider state
 * without fabricating speed, coordinates, accuracy, or satellite readings.
 * Phase 2 attaches Android LocationManager (GPS_PROVIDER) and GnssStatus callbacks.
 */
class StandbyTelemetryRepository(
    private val context: Context,
    initialMode: MovementMode = MovementMode.CAR,
) : TelemetryRepository {

    private val _activeMode = MutableStateFlow(initialMode)
    override val activeMode: StateFlow<MovementMode> = _activeMode.asStateFlow()

    private val _telemetry = MutableStateFlow(buildInitialSnapshot())
    override val telemetry: StateFlow<GpsTelemetrySnapshot> = _telemetry.asStateFlow()

    override fun setActiveMode(mode: MovementMode) {
        _activeMode.value = mode
    }

    override fun refreshDeviceCapabilityStatus() {
        val hasPerm = PermissionRequirements.hasAnyLocationPermission(context)
        val providerEnabled = PermissionRequirements.isGpsProviderEnabled(context)
        _telemetry.update { current ->
            current.copy(
                hasLocationPermission = hasPerm,
                isGpsProviderEnabled = providerEnabled,
                connectionState = if (!hasPerm) {
                    GpsConnectionState.PERMISSION_REQUIRED
                } else {
                    GpsConnectionState.ENGINE_OFFLINE
                },
            )
        }
    }

    private fun buildInitialSnapshot(): GpsTelemetrySnapshot {
        val hasPerm = PermissionRequirements.hasAnyLocationPermission(context)
        val providerEnabled = PermissionRequirements.isGpsProviderEnabled(context)
        return GpsTelemetrySnapshot(
            connectionState = if (!hasPerm) {
                GpsConnectionState.PERMISSION_REQUIRED
            } else {
                GpsConnectionState.ENGINE_OFFLINE
            },
            hasLocationPermission = hasPerm,
            isGpsProviderEnabled = providerEnabled,
        )
    }
}
