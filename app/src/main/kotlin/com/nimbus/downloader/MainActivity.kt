package com.nimbus.downloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.nimbus.downloader.service.DownloadService
import com.nimbus.downloader.ui.NimbusApp
import com.nimbus.downloader.ui.Routes
import com.nimbus.downloader.ui.SharedLinkBus
import com.nimbus.downloader.ui.ShortcutBus

private const val ACTION_ADD_LINK = "com.nimbus.downloader.action.ADD_LINK"
private const val ACTION_OPEN_QUEUE = "com.nimbus.downloader.action.OPEN_QUEUE"
private const val ACTION_OPEN_LIBRARY = "com.nimbus.downloader.action.OPEN_LIBRARY"

class MainActivity : FragmentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        handleIntent(intent)
        setContent {
            NimbusApp(
                onActiveDownloadsChanged = { anyActive ->
                    if (anyActive) DownloadService.start(this) else DownloadService.stop(this)
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                val link = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                if (!link.isNullOrEmpty()) SharedLinkBus.push(link)
            }
            Intent.ACTION_VIEW -> {
                val link = intent.dataString?.trim()
                if (!link.isNullOrEmpty()) SharedLinkBus.push(link)
            }
            ACTION_ADD_LINK -> ShortcutBus.request(Routes.HOME)
            ACTION_OPEN_QUEUE -> ShortcutBus.request(Routes.DOWNLOADS)
            ACTION_OPEN_LIBRARY -> ShortcutBus.request(Routes.LIBRARY)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
