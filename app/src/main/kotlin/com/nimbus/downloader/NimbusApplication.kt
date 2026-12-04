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
        container.applicationScope.launch { crashRecovery(container) }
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
