package com.tarif.pathmeter.core.di

import android.content.Context
import com.tarif.pathmeter.data.local.PathMeterDatabase
import com.tarif.pathmeter.data.repository.DataStoreSettingsRepository
import com.tarif.pathmeter.data.repository.FileOfflineMapRepository
import com.tarif.pathmeter.data.repository.LiveGpsTelemetryRepository
import com.tarif.pathmeter.data.repository.OfflineMapRepository
import com.tarif.pathmeter.data.repository.RoomTripRepository
import com.tarif.pathmeter.data.repository.SettingsRepository
import com.tarif.pathmeter.data.repository.TelemetryRepository
import com.tarif.pathmeter.data.repository.TripRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database = PathMeterDatabase.getInstance(appContext)
    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(appContext)
    val tripRepository: TripRepository = RoomTripRepository(database.tripDao())
    val telemetryRepository: TelemetryRepository = LiveGpsTelemetryRepository(
        context = appContext,
        settingsRepository = settingsRepository,
        tripRepository = tripRepository,
    )
    val offlineMapRepository: OfflineMapRepository = FileOfflineMapRepository(appContext)

    fun release() {
        telemetryRepository.release()
    }
}
