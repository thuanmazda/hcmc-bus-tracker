package com.hcmcbustracker.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.database.worker.BackgroundWorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class HcmcBusTrackerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var busRepository: BusRepository

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Prepare validated offline static transit dataset immediately upon launch without blocking UI
        appScope.launch {
            busRepository.ensureInitialStaticDatasetLoaded()
            val prefs = busRepository.getUserPreferences().firstOrNull()
            if (prefs == null || prefs.backgroundOptimizationEnabled) {
                BackgroundWorkScheduler.scheduleAll(
                    context = this@HcmcBusTrackerApp,
                    wifiOnlyStaticSync = prefs?.wifiOnlyStaticSync ?: true
                )
            }
        }
    }
}
