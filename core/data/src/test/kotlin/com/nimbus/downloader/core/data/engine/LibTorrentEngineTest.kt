package com.nimbus.downloader.core.data.engine

import com.nimbus.downloader.core.domain.engine.TorrentSource
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class LibTorrentEngineTest {

    private fun loadNative() {
        if (nativesLoaded.get()) return
        val arch = when (System.getProperty("os.arch")) {
            "amd64", "x86_64" -> "x86_64"
            "aarch64" -> "arm"
            else -> null
        }
        assumeTrue("No bundled native for this architecture", arch != null)
        val stream = LibTorrentEngine::class.java.getResourceAsStream("/lib/$arch/libtorrent4j.so")
        assumeTrue("Bundled native not found on classpath", stream != null)
        val target = File.createTempFile("libtorrent4j", ".so")
        stream!!.use { input -> target.outputStream().use { input.copyTo(it) } }
        System.setProperty("libtorrent4j.jni.path", target.absolutePath)
        nativesLoaded.set(true)
    }

    @Test
    fun `starts a real libtorrent session and exposes the engine name`() = runBlocking {
        loadNative()
        val engine = LibTorrentEngine(saveDir = temporaryDir())
        assertEquals("libtorrent (BitTorrent v1/v2)", engine.engineName)
        val metadata = engine.fetchMetadata(
            TorrentSource.Magnet("magnet:?xt=urn:btih:0000000000000000000000000000000000000000"),
        )
        assertTrue(metadata.isFailure)
        engine.setSequential(1L, true)
        engine.setFilePriority(1L, 0, false)
        engine.addTrackers(1L, listOf("http://tracker.example/announce"))
    }

    @Test
    fun `malformed magnet fails gracefully`() = runBlocking {
        loadNative()
        val engine = LibTorrentEngine(saveDir = temporaryDir())
        val result = engine.fetchMetadata(TorrentSource.Magnet("magnet:invalid"))
        assertTrue(result.isFailure)
    }

    private fun temporaryDir(): File =
        File(System.getProperty("java.io.tmpdir"), "nimbus-torrent-${System.nanoTime()}")

    companion object {
        private val nativesLoaded = AtomicBoolean(false)
    }
}
