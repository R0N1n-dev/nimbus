package com.nimbus.downloader

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nimbus.downloader.di.AppContainer
import com.nimbus.downloader.di.NimbusApplicationProvider
import com.nimbus.downloader.queue.crashRecovery
import com.nimbus.downloader.workers.MaintenanceWorker
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class NimbusApplication : Application(), NimbusApplicationProvider {

    override val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // Startup recovery must never take the whole app down with it: if the
        // database is momentarily unreadable the app should still open (the
        // coordinator re-runs recovery logic on its own schedule anyway).
        container.applicationScope.launch {
            runCatching { crashRecovery(container) }
        }
        container.applicationScope.launch {
            runCatching { container.warmUp() }
        }
        scheduleMaintenance()
    }

    private fun scheduleMaintenance() {
        val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(12, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "nimbus-maintenance",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
