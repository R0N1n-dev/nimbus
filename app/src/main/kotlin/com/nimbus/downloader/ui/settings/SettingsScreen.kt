package com.nimbus.downloader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nimbus.downloader.core.designsystem.components.ColumnCard
import com.nimbus.downloader.core.designsystem.components.GhostButton
import com.nimbus.downloader.core.designsystem.components.LargeTopBar
import com.nimbus.downloader.core.designsystem.components.PillButton
import com.nimbus.downloader.core.designsystem.components.SectionHeader
import com.nimbus.downloader.core.designsystem.components.SoftChip
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.designsystem.theme.PaperLight
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.repository.SettingsSnapshot
import com.nimbus.downloader.core.domain.repository.ThemeMode
import com.nimbus.downloader.di.appContainer

@Composable
fun SettingsScreen() {
    val container = LocalContext.current.appContainer
    val appContext = LocalContext.current.applicationContext
    val viewModel: SettingsViewModel = viewModel {
        SettingsViewModel(container, appContext)
    }
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val installingEngine by viewModel.installingEngine.collectAsStateWithLifecycle()
    val installingFfmpeg by viewModel.installingFfmpeg.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }
    var ytDlpDraft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(snapshot.ytDlpPath) {
        snapshot.ytDlpPath?.let { if (ytDlpDraft != it) ytDlpDraft = it }
    }
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(viewModel::exportQueue) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::importQueue) }

    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        LargeTopBar(title = "Settings", subtitle = "Tune Nimbus to your taste")

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "APPEARANCE")
                ColumnCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                SoftChip(
                                    label = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                    selected = snapshot.themeMode == mode,
                                    onClick = { viewModel.setTheme(mode) },
                                )
                            }
                        }
                        AccentPicker(
                            selected = snapshot.accent,
                            onSelect = viewModel::setAccent,
                        )
                        ToggleRow(
                            title = "AMOLED black",
                            description = "True black for OLED screens",
                            checked = snapshot.amoled,
                            onChange = viewModel::setAmoled,
                        )
                        ToggleRow(
                            title = "Dynamic color",
                            description = "Tint Nimbus with your wallpaper palette",
                            checked = snapshot.useDynamicColor,
                            onChange = viewModel::setDynamicColor,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "DOWNLOAD ENGINE")
                ColumnCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SliderSetting(
                            title = "Parallel downloads",
                            valueText = snapshot.maxConcurrent.toString(),
                            value = snapshot.maxConcurrent.toFloat(),
                            range = 1f..6f,
                            steps = 4,
                            onChange = { viewModel.setMaxConcurrent(it.toInt()) },
                        )
                        SliderSetting(
                            title = "Connections per download",
                            valueText = snapshot.defaultConnections.toString(),
                            value = snapshot.defaultConnections.toFloat(),
                            range = 1f..64f,
                            steps = 15,
                            onChange = { viewModel.setDefaultConnections(it.toInt()) },
                        )
                        SpeedCapSetting(
                            snapshot = snapshot,
                            onChange = viewModel::setSpeedCap,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "PROTOCOL SPEEDS")
                ColumnCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SliderSetting(
                            title = "File connections",
                            valueText = (snapshot.perProtocolLimits[DownloadType.FILE]
                                ?: snapshot.defaultConnections).toString(),
                            value = (snapshot.perProtocolLimits[DownloadType.FILE]
                                ?: snapshot.defaultConnections).toFloat(),
                            range = 1f..64f,
                            steps = 15,
                            onChange = { viewModel.setProtocolConnections(DownloadType.FILE, it.toInt()) },
                        )
                        SliderSetting(
                            title = "Video connections",
                            valueText = (snapshot.perProtocolLimits[DownloadType.VIDEO]
                                ?: snapshot.defaultConnections).toString(),
                            value = (snapshot.perProtocolLimits[DownloadType.VIDEO]
                                ?: snapshot.defaultConnections).toFloat(),
                            range = 1f..64f,
                            steps = 15,
                            onChange = { viewModel.setProtocolConnections(DownloadType.VIDEO, it.toInt()) },
                        )
                        androidx.compose.material3.Text(
                            text = "Torrents use a single connection per piece stream.",
                            style = type.bodySmall,
                            color = palette.inkMuted,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "VIDEO EXTRACTION")
                ColumnCard(Modifier.fillMaxWidth()) {
                    YtDlpField(
                        value = ytDlpDraft,
                        saved = snapshot.ytDlpPath,
                        installing = installingEngine,
                        onSave = viewModel::setYtDlpPath,
                        onDraft = { ytDlpDraft = it },
                        onInstall = viewModel::installYtDlp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            androidx.compose.material3.Text("ffmpeg (muxing)", style = type.titleSmall, color = palette.ink)
                            androidx.compose.material3.Text(
                                text = "Merges separate video and audio streams",
                                style = type.bodySmall,
                                color = palette.inkMuted,
                            )
                        }
                        PillButton(
                            label = if (installingFfmpeg) "Installing" else "Install",
                            onClick = viewModel::installFfmpeg,
                            enabled = !installingFfmpeg,
                            compact = true,
                        )
                    }
                    val pendingUpdate by viewModel.pendingYtDlpUpdate.collectAsStateWithLifecycle()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (pendingUpdate == null) {
                            GhostButton(
                                label = if (installingEngine) "Updating…" else "Check for updates",
                                enabled = !installingEngine,
                                onClick = viewModel::checkEngineUpdates,
                            )
                        } else {
                            PillButton(
                                label = "Update to $pendingUpdate",
                                onClick = viewModel::updateYtDlp,
                                enabled = !installingEngine,
                                compact = true,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "NETWORK")
                ProxySection(
                    snapshot = snapshot,
                    onSave = viewModel::setProxy,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "VIDEO PRESET")
                ColumnCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Applied when a video is added. Pick a format in the detail sheet to override it for one download.",
                            style = type.bodySmall,
                            color = palette.inkMuted,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = "Quality ceiling", style = type.titleSmall, color = palette.ink)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                qualityOptions.forEach { (height, label) ->
                                    SoftChip(
                                        label = label,
                                        selected = snapshot.videoMaxHeight == height,
                                        onClick = { viewModel.setVideoMaxHeight(height) },
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = "Subtitles", style = type.titleSmall, color = palette.ink)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                subtitleOptions.forEach { (lang, label) ->
                                    SoftChip(
                                        label = label,
                                        selected = snapshot.videoSubtitleLang == lang,
                                        onClick = { viewModel.setVideoSubtitleLang(lang) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "BEHAVIOR")
                ColumnCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ToggleRow(
                            title = "Clipboard capture",
                            description = "Offer links the moment you copy them",
                            checked = snapshot.clipboardDetection,
                            onChange = viewModel::setClipboardDetection,
                        )
                        ToggleRow(
                            title = "Auto retry",
                            description = "Requeue interrupted downloads",
                            checked = snapshot.autoRetry,
                            onChange = viewModel::setAutoRetry,
                        )
                        ToggleRow(
                            title = "Completion broadcast",
                            description = "Announce finished downloads to automation apps",
                            checked = snapshot.broadcastOnComplete,
                            onChange = viewModel::setBroadcastOnComplete,
                        )
                        ToggleRow(
                            title = "Auto-queue feeds",
                            description = "Grab new RSS episodes in the background",
                            checked = snapshot.rssAutoQueue,
                            onChange = viewModel::setRssAutoQueue,
                        )
                        ToggleRow(
                            title = "App lock",
                            description = "Require biometrics to open Nimbus",
                            checked = snapshot.appLockEnabled,
                            onChange = viewModel::setAppLock,
                        )
                        ToggleRow(
                            title = "Night schedule",
                            description = "Download only in this window",
                            checked = snapshot.nightScheduleEnabled,
                            onChange = {
                                viewModel.setNightSchedule(
                                    it,
                                    snapshot.nightStartHour,
                                    snapshot.nightEndHour,
                                )
                            },
                        )
                        ToggleRow(
                            title = "Battery-aware throttling",
                            description = "Drop to 1 connection under 15% battery",
                            checked = snapshot.batterySaver,
                            onChange = viewModel::setBatterySaver,
                        )
                        if (snapshot.nightScheduleEnabled) {
                            SliderSetting(
                                title = "From",
                                valueText = "%02d:00".format(snapshot.nightStartHour),
                                value = snapshot.nightStartHour.toFloat(),
                                range = 0f..23f,
                                steps = 22,
                                onChange = {
                                    viewModel.setNightSchedule(true, it.toInt(), snapshot.nightEndHour)
                                },
                            )
                            SliderSetting(
                                title = "Until",
                                valueText = "%02d:00".format(snapshot.nightEndHour),
                                value = snapshot.nightEndHour.toFloat(),
                                range = 0f..23f,
                                steps = 22,
                                onChange = {
                                    viewModel.setNightSchedule(true, snapshot.nightStartHour, it.toInt())
                                },
                            )
                        }
                        ToggleRow(
                            title = "Sequential torrents",
                            description = "Play while downloading",
                            checked = snapshot.sequentialByDefault,
                            onChange = viewModel::setSequentialByDefault,
                        )
                        ToggleRow(
                            title = "Torrents on Wi-Fi only",
                            description = "Avoid burning mobile data",
                            checked = snapshot.torrentWifiOnly,
                            onChange = viewModel::setTorrentWifiOnly,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "STORAGE")
                FolderRulesCard(snapshot = snapshot, viewModel = viewModel)
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "DOWNLOAD TARGETS")
                val webdavPasswordStored by viewModel.webdavPasswordStored.collectAsStateWithLifecycle()
                WebDavSection(
                    snapshot = snapshot,
                    passwordStored = webdavPasswordStored,
                    onSave = viewModel::saveWebDav,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "DATA")
                ColumnCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        androidx.compose.material3.Text(
                            text = "Back up your queue as JSON and restore it on any device. Imports are re-added to the queue.",
                            style = type.bodySmall,
                            color = palette.inkMuted,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton(
                                label = "Export",
                                onClick = { exportLauncher.launch("nimbus-queue.json") },
                            )
                            GhostButton(
                                label = "Import",
                                onClick = { importLauncher.launch(arrayOf("application/json")) },
                            )
                        }
                    }
                }
            }

            ColumnCard(Modifier.fillMaxWidth(), outlined = true) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Text(
                        text = "Nimbus 1.1.0",
                        style = type.title,
                        color = palette.ink,
                    )
                    androidx.compose.material3.Text(
                        text = "Local-first downloader. No ads, no telemetry, no accounts. GPL-friendly build.",
                        style = type.bodySmall,
                        color = palette.inkMuted,
                    )
                }
            }
        }
    }
    SnackbarHost(
        hostState = snackbar,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 96.dp),
    )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            androidx.compose.material3.Text(text = title, style = type.titleSmall, color = palette.ink)
            androidx.compose.material3.Text(text = description, style = type.bodySmall, color = palette.inkMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = palette.mintDeep,
                checkedThumbColor = palette.background,
            ),
        )
    }
}

@Composable
private fun SliderSetting(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Text(
                text = title,
                style = type.titleSmall,
                color = palette.ink,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.Text(
                text = valueText,
                style = type.titleSmall,
                color = palette.mintDeep,
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = palette.mintDeep,
                activeTrackColor = palette.mintDeep,
                inactiveTrackColor = palette.surfaceAlt,
            ),
        )
    }
}

@Composable
private fun SpeedCapSetting(
    snapshot: SettingsSnapshot,
    onChange: (Long?) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val capOptions = listOf(null to "Off", 512_000L to "512 KB/s", 2_097_152L to "2 MB/s", 10_485_760L to "10 MB/s")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Text(
                text = "Global speed cap",
                style = type.titleSmall,
                color = palette.ink,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.Text(
                text = snapshot.globalSpeedCapBps?.let { Format.speed(it) } ?: "Unlimited",
                style = type.titleSmall,
                color = palette.mintDeep,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            capOptions.forEach { (bps, label) ->
                SoftChip(
                    label = label,
                    selected = snapshot.globalSpeedCapBps == bps,
                    onClick = { onChange(bps) },
                )
            }
        }
    }
}

@Composable
private fun YtDlpField(
    value: String,
    saved: String?,
    installing: Boolean,
    onSave: (String?) -> Unit,
    onDraft: (String) -> Unit,
    onInstall: () -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.material3.Text(
            text = "yt-dlp binary path",
            style = type.titleSmall,
            color = palette.ink,
        )
        androidx.compose.material3.Text(
            text = "1000+ video sites. Nimbus can install yt-dlp itself (checksum-verified), or you can point it at an existing binary.",
            style = type.bodySmall,
            color = palette.inkMuted,
        )
        ColumnCard(Modifier.fillMaxWidth(), outlined = true) {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onDraft,
                singleLine = true,
                textStyle = type.mono.copy(color = palette.ink),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            androidx.compose.material3.Text(
                                text = "/data/local/tmp/yt-dlp",
                                style = type.mono,
                                color = palette.inkMuted.copy(alpha = 0.5f),
                            )
                        }
                        inner()
                    }
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton(
                label = "Save",
                onClick = { onSave(value.ifBlank { null }) },
            )
            GhostButton(
                label = if (installing) "Downloading…" else "Install yt-dlp",
                onClick = { if (!installing) onInstall() },
            )
            if (saved != null) {
                androidx.compose.material3.Text(
                    text = "Active: $saved",
                    style = type.bodySmall,
                    color = palette.mintDeep,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private val qualityOptions = listOf(
    null to "Best",
    2160 to "2160p",
    1440 to "1440p",
    1080 to "1080p",
    720 to "720p",
    480 to "480p",
    360 to "360p",
)

private val subtitleOptions = listOf(
    null to "Off",
    "en" to "English",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "pt" to "Portuguese",
    "ru" to "Russian",
    "ja" to "Japanese",
    "ko" to "Korean",
    "zh" to "Chinese",
)

@Composable
private fun WebDavSection(
    snapshot: SettingsSnapshot,
    passwordStored: Boolean,
    onSave: (Boolean, String?, String?, String?, String?) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var enabled by remember(snapshot.webdavEnabled) { mutableStateOf(snapshot.webdavEnabled) }
    var urlDraft by remember(snapshot.webdavBaseUrl) { mutableStateOf(snapshot.webdavBaseUrl.orEmpty()) }
    var userDraft by remember(snapshot.webdavUsername) { mutableStateOf(snapshot.webdavUsername.orEmpty()) }
    var passDraft by remember { mutableStateOf("") }
    var dirDraft by remember(snapshot.webdavRemoteDir) { mutableStateOf(snapshot.webdavRemoteDir ?: "Nimbus") }

    ColumnCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Push finished files to a WebDAV server (Nextcloud, Synology, self-hosted). Runs after each download completes.",
                style = type.bodySmall,
                color = palette.inkMuted,
            )
            ToggleRow(
                title = "Copy finished downloads",
                description = if (enabled) "Files upload when they finish" else "Uploads are off",
                checked = enabled,
                onChange = { enabled = it },
            )
            if (enabled) {
                LabeledField(label = "Server URL", value = urlDraft, hint = "https://cloud.example.com/remote.php/dav/files/me", onDraft = { urlDraft = it })
                LabeledField(label = "Username", value = userDraft, hint = "you@example.com", onDraft = { userDraft = it })
                LabeledField(
                    label = if (passwordStored) "Password (leave blank to keep)" else "Password",
                    value = passDraft,
                    hint = "••••••••",
                    onDraft = { passDraft = it },
                    hidden = true,
                )
                LabeledField(label = "Folder", value = dirDraft, hint = "Nimbus", onDraft = { dirDraft = it })
                PillButton(
                    label = "Save & test",
                    onClick = {
                        onSave(
                            enabled,
                            urlDraft.ifBlank { null },
                            userDraft.ifBlank { null },
                            passDraft,
                            dirDraft.ifBlank { null },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun LabeledField(
    label: String,
    value: String,
    hint: String,
    onDraft: (String) -> Unit,
    hidden: Boolean = false,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = type.titleSmall, color = palette.ink)
        ColumnCard(Modifier.fillMaxWidth(), outlined = true) {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onDraft,
                singleLine = true,
                visualTransformation = if (hidden) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                textStyle = type.mono.copy(color = palette.ink),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                text = hint,
                                style = type.mono,
                                color = palette.inkMuted.copy(alpha = 0.5f),
                            )
                        }
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun ProxySection(
    snapshot: SettingsSnapshot,
    onSave: (Boolean, String?, Int, Boolean) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var enabled by remember(snapshot.proxyEnabled) { mutableStateOf(snapshot.proxyEnabled) }
    var hostDraft by remember(snapshot.proxyHost) { mutableStateOf(snapshot.proxyHost.orEmpty()) }
    var portDraft by remember(snapshot.proxyPort) { mutableStateOf(if (snapshot.proxyPort > 0) snapshot.proxyPort.toString() else "") }
    var socks by remember(snapshot.proxySocks) { mutableStateOf(snapshot.proxySocks) }

    ColumnCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToggleRow(
                title = "Route downloads through a proxy",
                description = "Applies to file, HLS, DASH, and yt-dlp traffic",
                checked = enabled,
                onChange = { enabled = it },
            )
            if (enabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftChip(label = "HTTP", selected = !socks, onClick = { socks = false })
                    SoftChip(label = "SOCKS5", selected = socks, onClick = { socks = true })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(2f)) { LabeledFieldInline(label = "Host", value = hostDraft, hint = "proxy.example.com", onDraft = { hostDraft = it }) }
                    Box(Modifier.weight(1f)) { LabeledFieldInline(label = "Port", value = portDraft, hint = "8080", onDraft = { portDraft = it.filter(Char::isDigit).take(5) }) }
                }
                PillButton(
                    label = "Save",
                    onClick = {
                        onSave(
                            enabled,
                            hostDraft.ifBlank { null },
                            portDraft.toIntOrNull() ?: 0,
                            socks,
                        )
                    },
                )
                Text(
                    text = "Restart Nimbus after saving so every engine picks it up.",
                    style = type.bodySmall,
                    color = palette.inkFaint,
                )
            }
        }
    }
}

@Composable
private fun LabeledFieldInline(
    label: String,
    value: String,
    hint: String,
    onDraft: (String) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = type.titleSmall, color = palette.ink)
        ColumnCard(Modifier.fillMaxWidth(), outlined = true) {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onDraft,
                singleLine = true,
                textStyle = type.mono.copy(color = palette.ink),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                text = hint,
                                style = type.mono,
                                color = palette.inkMuted.copy(alpha = 0.5f),
                            )
                        }
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun AccentPicker(
    selected: String,
    onSelect: (String) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    // Static swatches from the base palette: reading the live palette would
    // recolor the mint swatch to the currently chosen accent.
    val choices = listOf(
        "mint" to PaperLight.mint,
        "lavender" to PaperLight.lavender,
        "peach" to PaperLight.peach,
        "rose" to PaperLight.rose,
        "sky" to PaperLight.sky,
        "butter" to PaperLight.butter,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Accent",
            style = type.titleSmall,
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            choices.forEach { (name, color) ->
                val isSelected = selected == name
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = 2.dp,
                            color = if (isSelected) palette.ink else Color.Transparent,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(name) },
                )
            }
        }
    }
}

@Composable
private fun FolderRulesCard(
    snapshot: com.nimbus.downloader.core.domain.repository.SettingsSnapshot,
    viewModel: SettingsViewModel,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var patternDraft by rememberSaveable(snapshot.folderPattern) {
        mutableStateOf(snapshot.folderPattern)
    }
    ColumnCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToggleRow(
                title = "Auto-file downloads",
                description = "Sort finished downloads into subfolders",
                checked = snapshot.folderRulesEnabled,
                onChange = { enabled -> viewModel.setFolderRules(enabled, patternDraft) },
            )
            if (snapshot.folderRulesEnabled) {
                LabeledFieldInline(
                    label = "Folder pattern",
                    value = patternDraft,
                    hint = "{type}/{site}",
                    onDraft = { patternDraft = it },
                )
                val sample = com.nimbus.downloader.core.data.storage.FolderRules.build(
                    pattern = patternDraft,
                    typeName = "video",
                    siteHost = "example.com",
                    epochMs = System.currentTimeMillis(),
                )
                Text(
                    text = if (sample.isNullOrBlank()) {
                        "Pattern produces an empty path — downloads land in Download/"
                    } else {
                        "Example: Download/$sample"
                    },
                    style = type.bodySmall,
                    color = palette.inkMuted,
                )
                Text(
                    text = "Tokens: {type} {site} {date} · max 3 levels",
                    style = type.bodySmall,
                    color = palette.inkFaint,
                )
                PillButton(
                    label = "Save pattern",
                    enabled = patternDraft.isNotBlank(),
                    onClick = { viewModel.setFolderRules(true, patternDraft) },
                )
            }
        }
    }
}
