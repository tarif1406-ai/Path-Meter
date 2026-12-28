package com.tarif.pathmeter.core.di

import android.content.Context

/**
 * Process-scoped holder ensuring MainActivity and LocationTrackingService share the exact
 * same AppContainer, TelemetryRepository, and in-memory live route across rotations and backgrounding.
 */
object AppContainerProvider {
    @Volatile
    private var instance: AppContainer? = null

    fun get(context: Context): AppContainer {
        return instance ?: synchronized(this) {
            instance ?: AppContainer(context.applicationContext).also { instance = it }
        }
    }
}
