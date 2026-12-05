@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nimbus.downloader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nimbus.downloader.core.designsystem.components.NavDestination
import com.nimbus.downloader.core.designsystem.components.NimbusBottomBar
import com.nimbus.downloader.core.designsystem.theme.Accent
import com.nimbus.downloader.core.designsystem.theme.NimbusTheme
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeMode
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.core.domain.repository.SettingsSnapshot
import com.nimbus.downloader.core.domain.repository.ThemeMode
import com.nimbus.downloader.di.AppContainer
import com.nimbus.downloader.di.appContainer
import com.nimbus.downloader.ui.browser.BrowserScreen
import com.nimbus.downloader.ui.components.DetailSheet
import com.nimbus.downloader.ui.components.OnboardingScreen
import com.nimbus.downloader.ui.downloads.DownloadsScreen
import com.nimbus.downloader.ui.home.HomeScreen
import com.nimbus.downloader.ui.library.LibraryScreen
import com.nimbus.downloader.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val DOWNLOADS = "downloads"
    const val LIBRARY = "library"
    const val BROWSER = "browser"
    const val SETTINGS = "settings"
}

@Composable
fun NimbusApp(onActiveDownloadsChanged: (Boolean) -> Unit) {
    val container = LocalContext.current.appContainer
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = SettingsSnapshot())

    val dark = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    SystemBarAppearance(dark = dark || settings.amoled)

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val accent = runCatching {
        Accent.valueOf(settings.accent.uppercase())
    }.getOrDefault(Accent.MINT)
    NimbusTheme(
        mode = when (settings.themeMode) {
            ThemeMode.SYSTEM -> NimbusThemeMode.SYSTEM
            ThemeMode.LIGHT -> NimbusThemeMode.LIGHT
            ThemeMode.DARK -> NimbusThemeMode.DARK
        },
        amoled = settings.amoled,
        accent = accent,
    ) {
        if (settings.useDynamicColor && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val context = LocalContext.current
            MaterialTheme(
                colorScheme = if (dark) {
                    androidx.compose.material3.dynamicDarkColorScheme(context)
                } else {
                    androidx.compose.material3.dynamicLightColorScheme(context)
                },
            ) {
                NimbusContent(container, settings, scope, onActiveDownloadsChanged)
            }
        } else {
            NimbusContent(container, settings, scope, onActiveDownloadsChanged)
        }
    }
}

@Composable
private fun SystemBarAppearance(dark: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        var context: android.content.Context = view.context
        while (context !is android.app.Activity && context is android.content.ContextWrapper) {
            context = (context as android.content.ContextWrapper).baseContext
        }
        val window = (context as? android.app.Activity)?.window ?: return@SideEffect
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}

@Composable
private fun NimbusContent(
    container: AppContainer,
    settings: SettingsSnapshot,
    scope: kotlinx.coroutines.CoroutineScope,
    onActiveDownloadsChanged: (Boolean) -> Unit,
) {
    if (!settings.onboardingDone) {
        OnboardingScreen(
            onDone = { scope.launch { container.settingsRepository.setOnboardingDone(true) } },
        )
    } else {
        LockGate(enabled = settings.appLockEnabled) {
            AppScaffold(
                container = container,
                onActiveDownloadsChanged = onActiveDownloadsChanged,
            )
        }
    }
}

@Composable
private fun AppScaffold(
    container: AppContainer,
    onActiveDownloadsChanged: (Boolean) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Routes.HOME

    LaunchedEffect(Unit) {
        ShortcutBus.route.collect { route ->
            if (route != null) {
                navController.navigate(route) {
                    launchSingleTop = true
                    popUpTo(Routes.HOME) { saveState = true }
                    restoreState = true
                }
                ShortcutBus.consume()
            }
        }
    }

    val workStatuses = setOf(TaskStatus.QUEUED, TaskStatus.DOWNLOADING, TaskStatus.FETCHING_METADATA)
    val hasWork by remember(workStatuses) {
        container.downloadRepository
            .observeByStatus(workStatuses)
            .map { list -> list.isNotEmpty() }
    }.collectAsStateWithLifecycle(initialValue = false)
    LaunchedEffect(hasWork) { onActiveDownloadsChanged(hasWork) }

    var selectedTaskId by remember { mutableStateOf<Long?>(null) }
    val selectedTask by produceState<DownloadTask?>(initialValue = null, selectedTaskId) {
        val id = selectedTaskId
        if (id == null) {
            value = null
        } else {
            container.downloadRepository.observeById(id).collect { value = it }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.weight(1f),
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onSeeAllDownloads = { navController.navigate(Routes.DOWNLOADS) },
                        onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onSelectTask = { selectedTaskId = it },
                    )
                }
                composable(Routes.DOWNLOADS) {
                    DownloadsScreen(onSelectTask = { selectedTaskId = it })
                }
                composable(Routes.LIBRARY) {
                    LibraryScreen()
                }
                composable(Routes.BROWSER) {
                    BrowserScreen()
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen()
                }
            }

            NimbusBottomBar(
                destinations = listOf(
                    NavDestination(Routes.HOME, "Home", Icons.Rounded.Home),
                    NavDestination(Routes.DOWNLOADS, "Queue", Icons.Rounded.Download),
                    NavDestination(Routes.LIBRARY, "Library", Icons.Rounded.VideoLibrary),
                    NavDestination(Routes.BROWSER, "Browser", Icons.Rounded.Public),
                    NavDestination(Routes.SETTINGS, "Settings", Icons.Rounded.Tune),
                ),
                selectedId = currentRoute,
                onSelect = { route ->
                    navController.navigate(route) {
                        launchSingleTop = true
                        popUpTo(Routes.HOME) { saveState = true }
                        restoreState = true
                    }
                },
            )
        }

        if (selectedTask != null) {
            ModalBottomSheet(
                onDismissRequest = { selectedTaskId = null },
                containerColor = palette.surface,
            ) {
                DetailSheet(
                    task = selectedTask,
                    onDismiss = { selectedTaskId = null },
                )
            }
        }
    }
}
