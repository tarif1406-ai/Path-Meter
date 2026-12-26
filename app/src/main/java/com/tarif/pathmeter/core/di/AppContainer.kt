package com.tarif.pathmeter.core.di

import android.content.Context
import com.tarif.pathmeter.data.repository.DataStoreSettingsRepository
import com.tarif.pathmeter.data.repository.EmptyPhaseOneOfflineMapRepository
import com.tarif.pathmeter.data.repository.EmptyPhaseOneTripRepository
import com.tarif.pathmeter.data.repository.OfflineMapRepository
import com.tarif.pathmeter.data.repository.SettingsRepository
import com.tarif.pathmeter.data.repository.StandbyTelemetryRepository
import com.tarif.pathmeter.data.repository.TelemetryRepository
import com.tarif.pathmeter.data.repository.TripRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(appContext)
    val telemetryRepository: TelemetryRepository = StandbyTelemetryRepository(appContext)
    val tripRepository: TripRepository = EmptyPhaseOneTripRepository()
    val offlineMapRepository: OfflineMapRepository = EmptyPhaseOneOfflineMapRepository()
}
