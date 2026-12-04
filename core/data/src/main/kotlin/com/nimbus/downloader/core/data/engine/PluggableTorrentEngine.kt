package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.EngineEvent
import com.nimbus.downloader.core.domain.engine.TorrentEngine
import com.nimbus.downloader.core.domain.engine.TorrentSource
import com.nimbus.downloader.core.domain.model.TorrentDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class PluggableTorrentEngine constructor() : TorrentEngine {

    override val engineName: String = "libtorrent (pluggable)"

    override suspend fun fetchMetadata(source: TorrentSource): Result<TorrentDetails> =
        Result.failure(
            UnsupportedOperationException(
                "Torrent engine module is not bundled in this build. " +
                    "Drop the libtorrent4j or frostwire-jlibtorrent AAR into core/data/libs " +
                    "and register JlibTorrentEngine to enable BitTorrent.",
            ),
        )

    override fun download(
        source: TorrentSource,
        files: List<com.nimbus.downloader.core.domain.model.TorrentFileEntry>,
        sequential: Boolean,
    ): Flow<EngineEvent> = flow {
        emit(
            EngineEvent.Failed(
                "Torrent engine module is not bundled in this build",
                retryable = false,
            ),
        )
    }

    override suspend fun setSequential(downloadId: Long, enabled: Boolean) = Unit

    override suspend fun setFilePriority(downloadId: Long, fileIndex: Int, selected: Boolean) = Unit

    override suspend fun addTrackers(downloadId: Long, trackers: List<String>) = Unit
}
