package com.nimbus.downloader.ui.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nimbus.downloader.core.designsystem.components.BigPasteField
import com.nimbus.downloader.core.designsystem.components.ColumnCard
import com.nimbus.downloader.core.designsystem.components.EmptyState
import com.nimbus.downloader.core.designsystem.components.GhostButton
import com.nimbus.downloader.core.designsystem.components.LargeTopBar
import com.nimbus.downloader.core.designsystem.components.PillButton
import com.nimbus.downloader.core.designsystem.components.ProgressRing
import com.nimbus.downloader.core.designsystem.components.RoundIconButton
import com.nimbus.downloader.core.designsystem.components.SectionHeader
import com.nimbus.downloader.core.designsystem.components.SoftChip
import com.nimbus.downloader.core.designsystem.components.StatBadge
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.link.ParsedLink
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.di.appContainer
import kotlinx.coroutines.launch
import com.nimbus.downloader.ui.components.TaskCard
import com.nimbus.downloader.ui.components.accentFor
import com.nimbus.downloader.ui.components.typeLabel

@Composable
fun HomeScreen(
    onSeeAllDownloads: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectTask: (Long) -> Unit,
) {
    val container = LocalContext.current.appContainer
    val viewModel: HomeViewModel = viewModel { HomeViewModel(container) }
    val link by viewModel.linkInput.collectAsStateWithLifecycle()
    val parsed by viewModel.parsing.collectAsStateWithLifecycle()
    val active by viewModel.activeTasks.collectAsStateWithLifecycle()
    val segmentMap by viewModel.segmentFractions.collectAsStateWithLifecycle()
    val recents by viewModel.recents.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardScope = rememberCoroutineScope()
    var lastClipboardHandled by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingClipboard = remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }

    LaunchedEffect(Unit) {
        viewModel.duplicates.collect { existingId ->
            val result = snackbar.showSnackbar("Already in your library", actionLabel = "Open")
            if (result == SnackbarResult.ActionPerformed) onSelectTask(existingId)
        }
    }

    val playlistEntries by viewModel.playlistEntries.collectAsStateWithLifecycle()
    val resolvingPlaylist by viewModel.resolvingPlaylist.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val text = clipboard.getText()?.text?.toString()?.trim().orEmpty()
                val looksLikeLink = text.startsWith("http://") ||
                    text.startsWith("https://") ||
                    text.startsWith("magnet:")
                if (looksLikeLink && text != lastClipboardHandled && text != viewModel.linkInput.value) {
                    lastClipboardHandled = text
                    clipboardScope.launch {
                        if (viewModel.clipboardAllowed()) pendingClipboard.value = text
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingClipboard.value) {
        val link = pendingClipboard.value ?: return@LaunchedEffect
        val result = snackbar.showSnackbar("Link found in clipboard", actionLabel = "Add")
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.onLinkChanged(link)
            viewModel.addLink()
        }
        pendingClipboard.value = null
    }

    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var ringPulse by remember { mutableStateOf(false) }
    val ringScale by animateFloatAsState(
        targetValue = if (ringPulse) 1.18f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ringPulse",
    )
    val wasComplete = remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        val allDone = active.isNotEmpty() && active.all { it.status == TaskStatus.COMPLETED }
        if (allDone && !wasComplete.value) {
            ringPulse = true
            kotlinx.coroutines.delay(650)
            ringPulse = false
        }
        wasComplete.value = allDone
    }
    val totalSpeed = active.sumOf { it.speedBps }
    val overallProgress = if (active.isEmpty()) {
        0f
    } else {
        val done = active.sumOf { it.downloadedBytes }.toFloat()
        val total = active.sumOf { it.totalBytes }.toFloat()
        if (total > 0) (done / total).coerceIn(0f, 1f) else 0f
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
        ) {
            LargeTopBar(
                title = "Nimbus",
                subtitle = if (active.isEmpty()) "Everything is settled" else "${active.size} in flight · ${Format.speed(totalSpeed)}",
                trailing = {
                    RoundIconButton(icon = Icons.Rounded.Tune, contentDescription = "Settings", onClick = onOpenSettings)
                },
            )

            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigPasteField(
                        value = link,
                        onValueChange = viewModel::onLinkChanged,
                        onSubmit = viewModel::addLink,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProtocolBadge(parsed)
                        Spacer(Modifier.weight(1f))
                        GhostButton(
                            label = "Paste",
                            icon = Icons.Rounded.ContentPaste,
                            onClick = {
                                val text = clipboard.getText()?.text.orEmpty().trim()
                                if (text.isNotEmpty()) viewModel.onLinkChanged(text)
                            },
                        )
                        if (parsed is ParsedLink.VideoLink) {
                            GhostButton(
                                label = if (resolvingPlaylist) "Checking" else "Playlist",
                                enabled = !resolvingPlaylist && link.isNotBlank(),
                                onClick = viewModel::resolvePlaylist,
                            )
                        }
                        PillButton(
                            label = "Add",
                            icon = Icons.Rounded.Add,
                            enabled = link.isNotBlank(),
                            onClick = viewModel::addLink,
                        )
                    }
                }

                ColumnCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenDownloads,
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ProgressRing(
                            progress = overallProgress,
                            modifier = Modifier.graphicsLayer {
                                scaleX = ringScale
                                scaleY = ringScale
                            },
                            centerContent = {
                                androidx.compose.material3.Text(
                                    text = Format.percent(overallProgress),
                                    style = type.label,
                                    color = palette.ink,
                                )
                            },
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            androidx.compose.material3.Text(
                                text = if (active.isEmpty()) "Queue is clear" else "${active.size} active",
                                style = type.title,
                                color = palette.ink,
                            )
                            androidx.compose.material3.Text(
                                text = if (active.isEmpty()) "Add a link above to begin" else Format.speed(totalSpeed),
                                style = type.bodySmall,
                                color = palette.inkMuted,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        GhostButton(label = "Queue", onClick = onSeeAllDownloads)
                    }
                }

                FeedsCard(viewModel = viewModel)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(title = "Recent activity", trailing = {
                        GhostButton(label = "All", onClick = onSeeAllDownloads)
                    })
                    val shown = recents.take(3)
                    if (shown.isEmpty()) {
                        EmptyState(
                            icon = Icons.AutoMirrored.Rounded.CallMade,
                            title = "No downloads yet",
                            body = "Paste a video, file, or magnet link and it will show up here.",
                        )
                    } else {
                        shown.forEach { task ->
                            TaskCard(
                                task = task,
                                segments = segmentMap[task.id],
                                onClick = { onSelectTask(task.id) },
                                onPause = { viewModel.pause(task.id) },
                                onResume = { viewModel.resume(task.id) },
                                onRemove = {
                                    // removal lives in the detail sheet to prevent accidents
                                },
                            )
                        }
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

    playlistEntries?.let { entries ->
        PlaylistPickerSheet(
            entries = entries,
            onDismiss = viewModel::dismissPlaylist,
            onAdd = viewModel::addPlaylistEntries,
        )
    }
}

@Composable
private fun FeedsCard(viewModel: HomeViewModel) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val feeds by viewModel.feeds.collectAsStateWithLifecycle()
    val scanning by viewModel.scanningFeeds.collectAsStateWithLifecycle()
    var feedDraft by rememberSaveable { mutableStateOf("") }
    var rulesForFeed by remember { mutableStateOf<com.nimbus.downloader.core.data.rss.RssFeedStore.RssFeed?>(null) }

    rulesForFeed?.let { feed ->
        FeedRulesDialog(
            feed = feed,
            onDismiss = { rulesForFeed = null },
            onSave = { regex, max, newerDays ->
                viewModel.setFeedRules(feed.url, regex, max, newerDays)
                rulesForFeed = null
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(
            title = "Feeds",
            trailing = {
                if (feeds.isNotEmpty()) {
                    GhostButton(
                        label = if (scanning) "Scanning" else "Scan now",
                        icon = Icons.Rounded.RssFeed,
                        enabled = !scanning,
                        onClick = viewModel::scanFeeds,
                    )
                }
            },
        )
        ColumnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (feeds.isEmpty()) {
                    Text(
                        text = "Follow RSS or podcast feeds and grab new episodes automatically.",
                        style = type.bodySmall,
                        color = palette.inkMuted,
                    )
                }
                feeds.forEach { feed ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = feed.title ?: feed.url.substringAfter("//").substringBefore("/"),
                                style = type.titleSmall,
                                color = palette.ink,
                                maxLines = 1,
                            )
                            Text(
                                text = feed.url.substringAfter("//"),
                                style = type.bodySmall,
                                color = palette.inkMuted,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = "Auto",
                            style = type.label,
                            color = palette.inkMuted,
                        )
                        RoundIconButton(
                            icon = Icons.Rounded.Tune,
                            contentDescription = "Feed rules",
                            onClick = { rulesForFeed = feed },
                        )
                        Switch(
                            checked = feed.autoQueue,
                            onCheckedChange = { viewModel.toggleFeedAutoQueue(feed.url, it) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = palette.mintDeep,
                                checkedThumbColor = palette.background,
                            ),
                        )
                        RoundIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Remove feed",
                            onClick = { viewModel.removeFeed(feed.url) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surfaceAlt),
                    ) {
                        BasicTextField(
                            value = feedDraft,
                            onValueChange = { feedDraft = it },
                            singleLine = true,
                            textStyle = type.bodySmall.copy(color = palette.ink),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            cursorBrush = SolidColor(palette.mintDeep),
                            decorationBox = { inner ->
                                if (feedDraft.isEmpty()) {
                                    Text("Feed URL", style = type.bodySmall, color = palette.inkFaint)
                                }
                                inner()
                            },
                        )
                    }
                    PillButton(
                        label = "Follow",
                        compact = true,
                        enabled = feedDraft.isNotBlank(),
                        onClick = {
                            viewModel.addFeed(feedDraft)
                            feedDraft = ""
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtocolBadge(parsed: ParsedLink?) {
    if (parsed == null) return
    if (parsed is ParsedLink.Unknown) return
    val label = when (parsed) {
        is ParsedLink.VideoLink -> "Video · ${parsed.host}"
        is ParsedLink.DirectLink -> "Direct file"
        is ParsedLink.MagnetLink -> "Magnet torrent"
        is ParsedLink.TorrentFileLink -> "Torrent file"
        is ParsedLink.Unknown -> null
    } ?: return
    val type = when (parsed) {
        is ParsedLink.VideoLink -> com.nimbus.downloader.core.domain.model.DownloadType.VIDEO
        is ParsedLink.MagnetLink, is ParsedLink.TorrentFileLink ->
            com.nimbus.downloader.core.domain.model.DownloadType.TORRENT
        else -> com.nimbus.downloader.core.domain.model.DownloadType.FILE
    }
    StatBadge(text = label, container = com.nimbus.downloader.ui.components.containerFor(type), content = accentFor(type))
}

@Composable
private fun FeedRulesDialog(
    feed: com.nimbus.downloader.core.data.rss.RssFeedStore.RssFeed,
    onDismiss: () -> Unit,
    onSave: (String?, Int?, Int?) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var regexDraft by remember(feed.url) { mutableStateOf(feed.titleRegex.orEmpty()) }
    var maxDraft by remember(feed.url) { mutableStateOf(feed.maxEpisodes?.toString().orEmpty()) }
    var daysDraft by remember(feed.url) { mutableStateOf(feed.newerThanDays?.toString().orEmpty()) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = "Feed rules",
                style = type.title,
                color = palette.ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = feed.title ?: feed.url,
                    style = type.bodySmall,
                    color = palette.inkMuted,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                RulesField(
                    label = "Title contains (regex)",
                    value = regexDraft,
                    hint = "e.g. 1080p|4K",
                    onDraft = { regexDraft = it },
                )
                RulesField(
                    label = "Max episodes per scan",
                    value = maxDraft,
                    hint = "e.g. 3",
                    onDraft = { maxDraft = it.filter(Char::isDigit).take(2) },
                )
                RulesField(
                    label = "Only newer than (days)",
                    value = daysDraft,
                    hint = "e.g. 7",
                    onDraft = { daysDraft = it.filter(Char::isDigit).take(3) },
                )
            }
        },
        confirmButton = {
            PillButton(
                label = "Save",
                compact = true,
                onClick = {
                    onSave(
                        regexDraft.trim().ifBlank { null },
                        maxDraft.toIntOrNull(),
                        daysDraft.toIntOrNull(),
                    )
                },
            )
        },
        dismissButton = {
            GhostButton(label = "Cancel", onClick = onDismiss)
        },
    )
}

@Composable
private fun RulesField(
    label: String,
    value: String,
    hint: String,
    onDraft: (String) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = type.titleSmall, color = palette.ink)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceAlt),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onDraft,
                singleLine = true,
                textStyle = type.bodySmall.copy(color = palette.ink),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                cursorBrush = SolidColor(palette.mintDeep),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(hint, style = type.bodySmall, color = palette.inkFaint)
                    }
                    inner()
                },
            )
        }
    }
}
