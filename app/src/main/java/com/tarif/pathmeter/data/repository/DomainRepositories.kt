package com.tarif.pathmeter.data.repository

import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.model.TripSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface TripRepository {
    val trips: StateFlow<List<TripSummary>>
}

class EmptyPhaseOneTripRepository : TripRepository {
    private val _trips = MutableStateFlow<List<TripSummary>>(emptyList())
    override val trips: StateFlow<List<TripSummary>> = _trips.asStateFlow()
}

interface OfflineMapRepository {
    val regionPacks: StateFlow<List<OfflineMapRegionPack>>
}

class EmptyPhaseOneOfflineMapRepository : OfflineMapRepository {
    private val _regionPacks = MutableStateFlow<List<OfflineMapRegionPack>>(emptyList())
    override val regionPacks: StateFlow<List<OfflineMapRegionPack>> = _regionPacks.asStateFlow()
}
