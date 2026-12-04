package com.nimbus.downloader.queue

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.NetworkConstraint

class ConstraintChecker(private val context: Context) {

    operator fun invoke(task: DownloadTask): Boolean = when (task.constraint) {
        NetworkConstraint.ANY -> true
        NetworkConstraint.WIFI_ONLY -> onWifi()
        NetworkConstraint.CHARGING_ONLY -> isCharging()
        NetworkConstraint.WIFI_OR_CHARGING -> onWifi() || isCharging()
    }

    fun onWifi(): Boolean = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }.getOrDefault(false)

    fun isCharging(): Boolean = runCatching {
        val battery = context.getSystemService(BatteryManager::class.java) ?: return false
        battery.isCharging
    }.getOrDefault(false)
}
