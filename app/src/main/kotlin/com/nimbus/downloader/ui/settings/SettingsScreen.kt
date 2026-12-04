package com.nimbus.downloader.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nimbus.downloader.core.designsystem.components.ColumnCard
import com.nimbus.downloader.core.designsystem.components.LargeTopBar
import com.nimbus.downloader.core.designsystem.components.SectionHeader
import com.nimbus.downloader.core.designsystem.components.SoftChip
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.repository.SettingsSnapshot
import com.nimbus.downloader.core.domain.repository.ThemeMode
import com.nimbus.downloader.di.appContainer

@Composable
fun SettingsScreen() {
    val container = LocalContext.current.appContainer
    val viewModel: SettingsViewModel = viewModel { SettingsViewModel(container.settingsRepository) }
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type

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
                        ToggleRow(
                            title = "AMOLED black",
                            description = "True black for OLED screens",
                            checked = snapshot.amoled,
                            onChange = viewModel::setAmoled,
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
                            title = "App lock",
                            description = "Require biometrics to open Nimbus",
                            checked = snapshot.appLockEnabled,
                            onChange = viewModel::setAppLock,
                        )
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

            ColumnCard(Modifier.fillMaxWidth(), outlined = true) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Text(
                        text = "Nimbus 1.0",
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
