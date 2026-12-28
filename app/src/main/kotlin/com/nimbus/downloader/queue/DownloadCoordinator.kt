package com.nimbus.downloader.queue

import com.nimbus.downloader.core.domain.engine.DirectDownloadEngine
import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.engine.TorrentEngine
import com.nimbus.downloader.core.domain.engine.TorrentSource
import com.nimbus.downloader.core.domain.engine.VideoExtractionEngine
import com.nimbus.downloader.core.domain.model.DownloadTask
import com.nimbus.downloader.core.domain.model.DownloadType
import com.nimbus.downloader.core.domain.model.MediaKind
import com.nimbus.downloader.core.domain.model.TaskStatus
import com.nimbus.downloader.core.domain.policy.BatteryPolicy
import com.nimbus.downloader.core.domain.repository.DownloadRepository
import com.nimbus.downloader.core.domain.repository.SettingsRepository
import com.nimbus.downloader.core.domain.repository.SettingsSnapshot
import com.nimbus.downloader.core.domain.retry.ExponentialBackoff
import com.nimbus.downloader.core.domain.schedule.ScheduleWindow
import com.nimbus.downloader.core.data.storage.FolderRules
import com.nimbus.downloader.core.data.storage.MediaStoreWriter
import com.nimbus.downloader.core.data.target.DownloadTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class DownloadCoordinator(
    private val scope: CoroutineScope,
    private val repository: DownloadRepository,
    private val settings: SettingsRepository,
    private val directEngine: DirectDownloadEngine,
    private val videoEngine: VideoExtractionEngine,
    private val torrentEngine: TorrentEngine,
    private val mediaStoreWriter: MediaStoreWriter,
    private val downloadTarget: DownloadTarget? = null,
    private val constraintChecker: (DownloadTask) -> Boolean = { true },
    private val batteryStatus: () -> BatteryWatcher.State = {
        BatteryWatcher.State(100, charging = true)
    },
) {
    private val jobs = ConcurrentHashMap<Long, Job>()
    private var supervisorJob: Job? = null

    private val liveSegments = ConcurrentHashMap<Long, ConcurrentHashMap<Int, Float>>()
    private val _segmentFractions = MutableStateFlow<Map<Long, List<Float>>>(emptyMap())
    val segmentFractions: StateFlow<Map<Long, List<Float>>> = _segmentFractions.asStateFlow()

    private val retryAttempts = ConcurrentHashMap<Long, Int>()
    private val backoff = ExponentialBackoff(maxAttempts = MAX_AUTO_RETRIES)

    private val nightSchedule = NightScheduleController()

    fun start() {
        if (supervisorJob?.isActive == true) return
        supervisorJob = scope.launch {
            combine(reconcilableTasks(), settings.settings) { tasks, snapshot ->
                tasks to snapshot
            }
                .distinctUntilChanged()
                .collect { (tasks, snapshot) ->
                    applySchedule(snapshot, tasks)
                    reconcile(tasks, snapshot.maxConcurrent)
                }
        }
    }

    fun stop() {
        supervisorJob?.cancel()
        supervisorJob = null
        jobs.values.forEach { it.cancel() }
        jobs.clear()
    }

    suspend fun cancelTask(id: Long) {
        jobs.remove(id)?.cancel()
        clearSegments(id)
        repository.updateStatus(id, TaskStatus.PAUSED, "Cancelled")
    }

    private fun reconcilableTasks(): Flow<List<DownloadTask>> =
        repository.observeActive().map { tasks ->
            tasks.filter {
                it.status in setOf(
                    TaskStatus.QUEUED,
                    TaskStatus.DOWNLOADING,
                    TaskStatus.FETCHING_METADATA,
                )
            }
        }

    private fun reconcile(tasks: List<DownloadTask>, maxConcurrent: Int) {
        tasks.filter { it.status in setOf(TaskStatus.PAUSED, TaskStatus.FAILED) }.forEach { task ->
            jobs.remove(task.id)?.cancel()
        }
        val runnable = tasks.filter { it.status == TaskStatus.QUEUED }
        var running = tasks.count { it.status == TaskStatus.DOWNLOADING && jobs.containsKey(it.id) }
        for (task in runnable) {
            if (running >= maxConcurrent) break
            if (jobs.containsKey(task.id)) continue
            if (!constraintChecker(task)) continue
            running += 1
            jobs[task.id] = scope.launch { runTask(task) }
        }
        tasks.filter { it.status == TaskStatus.DOWNLOADING && !jobs.containsKey(it.id) && it.downloadedBytes == 0L }
            .forEach { task ->
                jobs[task.id] = scope.launch { runTask(task) }
            }
    }

    private suspend fun applySchedule(snapshot: SettingsSnapshot, tasks: List<DownloadTask>) {
        val inWindow = ScheduleWindow.isWithin(
            nowHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
            startHour = snapshot.nightStartHour,
            endHour = snapshot.nightEndHour,
            enabled = snapshot.nightScheduleEnabled,
        )
        when (val decision = nightSchedule.onTick(inWindow, tasks.map { it.id })) {
            NightScheduleController.Decision.PauseAll -> repository.pauseAll()
            is NightScheduleController.Decision.Resume ->
                decision.ids.forEach { repository.resume(it) }

            NightScheduleController.Decision.None -> Unit
        }
    }

    private suspend fun runTask(task: DownloadTask) {
        if (!constraintChecker(task)) {
            jobs.remove(task.id)
            return
        }
        runCatching { repository.updateStatus(task.id, TaskStatus.DOWNLOADING, null) }
        val flow = engineFlowFor(task)
        var lastWrite = 0L
        var finalError: String? = null
        var finalRetryable = true
        try {
            flow.collect { event ->
                when (event) {
                    is EngineEvent.MetadataReady -> {
                        repository.updateProgress(task.id, task.downloadedBytes, event.totalBytes, 0L, task.connections)
                    }

                    is EngineEvent.Progress -> {
                        val now = System.currentTimeMillis()
                        if (now - lastWrite >= PROGRESS_WRITE_INTERVAL_MS) {
                            lastWrite = now
                            repository.updateProgress(
                                id = task.id,
                                downloadedBytes = event.downloadedBytes,
                                totalBytes = event.totalBytes,
                                speedBps = event.speedBps,
                                connections = event.activeConnections,
                            )
                        }
                    }

                    is EngineEvent.ChecksumVerified -> {
                        repository.get(task.id)?.let { current ->
                            val report = com.nimbus.downloader.core.domain.model.ChecksumReport(
                                algorithm = com.nimbus.downloader.core.domain.model.ChecksumAlgorithm
                                    .valueOf(event.algorithm),
                                expected = null,
                                actual = event.actual,
                                verified = event.verified,
                            )
                            repository.update(current.copy(checksum = report))
                        }
                    }

                    is EngineEvent.Completed -> {
                        retryAttempts.remove(task.id)
                        clearSegments(task.id)
                        val published = publishResult(task, event.filePath)
                        repository.get(task.id)?.let { current ->
                            repository.update(
                                current.copy(
                                    status = TaskStatus.COMPLETED,
                                    error = null,
                                    destinationPath = published,
                                    completedAt = System.currentTimeMillis(),
                                    speedBps = 0L,
                                ),
                            )
                        }
                        repository.updateStatus(task.id, TaskStatus.COMPLETED, null)
                    }

                    is EngineEvent.Failed -> {
                        finalError = event.reason
                        finalRetryable = event.retryable
                    }

                    is EngineEvent.SegmentProgress -> {
                        val length = (event.rangeEnd - event.rangeStart).coerceAtLeast(1L)
                        liveSegments.getOrPut(task.id) { ConcurrentHashMap() }[event.segmentIndex] =
                            (event.writtenBytes.toFloat() / length).coerceIn(0f, 1f)
                        _segmentFractions.value = _segmentFractions.value +
                            (task.id to liveSegments[task.id]?.values?.toList().orEmpty())
                    }
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            finalError = error.message ?: error.javaClass.simpleName
        }
        finalError?.let { reason ->
            clearSegments(task.id)
            val snapshot = runCatching { settings.current() }.getOrNull()
            val attempts = retryAttempts[task.id] ?: 0
            val permanent = !finalRetryable || isPermanent(reason)
            if (snapshot?.autoRetry == true && !permanent && attempts < MAX_AUTO_RETRIES) {
                retryAttempts[task.id] = attempts + 1
                repository.updateStatus(task.id, TaskStatus.FAILED, reason)
                scope.launch {
                    delay(backoff.nextDelayMs(attempts).coerceAtLeast(0L))
                    repository.get(task.id)?.let { current ->
                        if (current.status == TaskStatus.FAILED) {
                            repository.updateStatus(
                                task.id,
                                TaskStatus.QUEUED,
                                "Retry ${attempts + 1}/$MAX_AUTO_RETRIES \u2014 $reason",
                            )
                        }
                    }
                }
            } else {
                retryAttempts.remove(task.id)
                runCatching { repository.updateStatus(task.id, TaskStatus.FAILED, reason) }
            }
        }
        jobs.remove(task.id)
    }

    private fun clearSegments(id: Long) {
        liveSegments.remove(id)
        _segmentFractions.value = _segmentFractions.value - id
    }

    private suspend fun publishResult(task: DownloadTask, stagedPath: String): String? {
        val staged = File(stagedPath)
        if (!staged.exists()) return task.destinationPath
        if (staged.isDirectory) {
            val files = staged.walkTopDown().filter { it.isFile }.take(100).toList()
            var firstPublished: String? = null
            files.forEach { file ->
                val displayName = if (files.size == 1) {
                    task.fileName ?: file.name
                } else {
                    file.name
                }
                val published = publishFile(task, file, displayName)
                if (firstPublished == null) firstPublished = published
            }
            staged.deleteRecursively()
            return firstPublished ?: task.destinationPath
        }
        val published = publishFile(task, staged, task.fileName ?: staged.name.removeSuffix(".part"))
        staged.delete()
        return published ?: task.destinationPath
    }

    private suspend fun publishFile(task: DownloadTask, staged: File, displayName: String): String? {
        val inferred = MediaStoreWriter.Category.fromName(displayName)
        val category = if (inferred == MediaStoreWriter.Category.OTHER && task.type == DownloadType.VIDEO) {
            MediaStoreWriter.Category.VIDEO
        } else {
            inferred
        }
        downloadTarget?.let { target ->
            runCatching { target.upload(staged, displayName, category.folder) }
        }
        val snapshot = runCatching { settings.current() }.getOrNull()
        val subPath = snapshot?.takeIf { it.folderRulesEnabled }?.let { s ->
            FolderRules.build(
                pattern = s.folderPattern,
                typeName = task.type.name.lowercase(),
                siteHost = siteHost(task.url),
                epochMs = System.currentTimeMillis(),
            )
        }
        val result = mediaStoreWriter.publish(
            stagedFile = staged,
            displayName = displayName,
            mimeType = task.mimeType,
            category = category,
            subPath = subPath,
        )
        return when (result) {
            is MediaStoreWriter.Result.Stored -> result.displayPath
            is MediaStoreWriter.Result.Private -> result.file.absolutePath
            is MediaStoreWriter.Result.Failure -> null
        }
    }

    private suspend fun engineFlowFor(task: DownloadTask) = when (task.type) {
        DownloadType.TORRENT -> torrentFlow(task)

        DownloadType.VIDEO -> videoFlow(task)

        DownloadType.FILE -> directEngine.run(
            com.nimbus.downloader.core.domain.engine.DirectDownloadRequest(
                id = task.id,
                url = task.url,
                connections = effectiveConnections(task.connections),
                checksum = task.checksum?.let {
                    com.nimbus.downloader.core.domain.model.ChecksumSpec(it.algorithm, it.expected ?: it.actual)
                },
                fileName = task.fileName,
            ),
        )
    }

    private suspend fun effectiveConnections(base: Int): Int {
        val battery = batteryStatus()
        val saver = runCatching { settings.current().batterySaver }.getOrDefault(false)
        return BatteryPolicy.connections(
            base = base.coerceAtLeast(1),
            saverEnabled = saver,
            levelPercent = battery.levelPercent,
            charging = battery.charging,
        )
    }

    private fun siteHost(url: String): String? = runCatching {
        android.net.Uri.parse(url).host?.removePrefix("www.")
    }.getOrNull()

    private fun torrentFlow(task: DownloadTask) = kotlinx.coroutines.flow.flow {
        val source = TorrentSource.Magnet(task.url).takeIf { task.url.startsWith("magnet:") }
            ?: TorrentSource.TorrentFile(task.url)
        torrentEngine.fetchMetadata(source).getOrNull()?.let { details ->
            repository.get(task.id)?.let { current ->
                repository.update(
                    current.copy(
                        title = current.title.ifEmpty { details.name ?: current.title },
                        torrentDetails = details,
                    ),
                )
            }
        }
        emitAll(torrentEngine.download(source = source, sequential = task.sequential))
    }

    private fun videoFlow(task: DownloadTask) = kotlinx.coroutines.flow.flow {
        val resolved = videoEngine.resolve(task.url).getOrNull()
        if (resolved != null && resolved.formats.isNotEmpty()) {
            val snapshot = runCatching { settings.current() }.getOrNull()
            var details = resolved
            val presetLang = snapshot?.videoSubtitleLang
            if (details.selectedSubtitleLang == null && presetLang != null &&
                details.subtitles.any { it.lang == presetLang }
            ) {
                details = details.copy(selectedSubtitleLang = presetLang)
            }
            repository.get(task.id)?.let { current ->
                repository.update(
                    current.copy(
                        title = current.title.ifEmpty { resolved.extractor },
                        videoDetails = details,
                    ),
                )
            }
            val format = pickFormat(details, snapshot?.videoMaxHeight)
                ?: throw IllegalStateException("No downloadable format found for this video")
            emitAll(videoEngine.resolveToDirect(details, format))
        } else {
            emitAll(
                directEngine.run(
                    com.nimbus.downloader.core.domain.engine.DirectDownloadRequest(
                        id = task.id,
                        url = task.url,
                        connections = task.connections.coerceAtLeast(1),
                        fileName = task.fileName,
                    ),
                ),
            )
        }
    }

    private fun pickFormat(
        details: com.nimbus.downloader.core.domain.model.VideoDetails,
        maxHeightCap: Int?,
    ): com.nimbus.downloader.core.domain.model.MediaFormat? {
        val candidates = details.formats
            .filter { it.directUrl != null }
            .sortedWith(
                compareByDescending<com.nimbus.downloader.core.domain.model.MediaFormat> { it.kind == MediaKind.VIDEO }
                    .thenByDescending { it.height ?: 0 }
                    .thenByDescending { it.filesizeBytes ?: 0L },
            )
        val capped = maxHeightCap?.let { cap ->
            candidates.firstOrNull { candidate -> candidate.height?.let { it <= cap } == true }
        }
        val autoPick = candidates.firstOrNull()
        val manualPick = details.selectedFormatId
            ?.let { id -> candidates.firstOrNull { it.id == id } }
        val isManualOverride = manualPick != null && manualPick.id != autoPick?.id
        return when {
            isManualOverride -> manualPick
            capped != null -> capped
            else -> manualPick ?: autoPick
        }
    }

    private fun isPermanent(reason: String): Boolean {
        val text = reason.lowercase()
        return PERMANENT_FAILURE_MARKERS.any { text.contains(it) }
    }

    companion object {
        private const val PROGRESS_WRITE_INTERVAL_MS = 700L
        private const val MAX_AUTO_RETRIES = 3
        private val PERMANENT_FAILURE_MARKERS = listOf(
            "404",
            "403",
            "410",
            "no downloadable format",
            "unsupported url",
            "private video",
            "video unavailable",
            "signature extraction",
        )
    }
}

suspend fun crashRecovery(container: com.nimbus.downloader.di.AppContainer) {
    val repo = container.downloadRepository
    val stalled = repo.observeByStatus(setOf(TaskStatus.DOWNLOADING)).first()
    stalled.forEach { task ->
        repo.updateStatus(task.id, TaskStatus.PAUSED, "Interrupted by app restart")
    }
    val eta = com.nimbus.downloader.core.domain.model.TaskStatus.FETCHING_METADATA
    val fetching = repo.observeByStatus(setOf(eta)).first()
    fetching.forEach { task ->
        repo.updateStatus(task.id, TaskStatus.PAUSED, null)
    }
}
