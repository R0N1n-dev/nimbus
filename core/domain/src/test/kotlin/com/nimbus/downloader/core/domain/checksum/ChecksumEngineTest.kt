package com.nimbus.downloader.core.domain.checksum

import com.nimbus.downloader.core.domain.model.ChecksumAlgorithm
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecksumEngineTest {

    private val payload = "nimbus downloader checksum test payload".toByteArray()

    @Test
    fun `crc32 of known payload`() {
        val actual = ChecksumEngine.compute(ByteArrayInputStream(payload), ChecksumAlgorithm.CRC32)
        assertEquals(8, actual.length)
        assertTrue(actual.matches(Regex("[0-9a-f]{8}")))
    }

    @Test
    fun `sha256 of abc matches reference vector`() {
        val actual = ChecksumEngine.compute(
            ByteArrayInputStream("abc".toByteArray()),
            ChecksumAlgorithm.SHA256,
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            actual,
        )
    }

    @Test
    fun `md5 of empty input matches reference vector`() {
        val actual = ChecksumEngine.compute(
            ByteArrayInputStream(ByteArray(0)),
            ChecksumAlgorithm.MD5,
        )
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", actual)
    }

    @Test
    fun `verify succeeds with matching digest and fails otherwise`() {
        val (actual, ok) = ChecksumEngine.verify(
            ByteArrayInputStream("abc".toByteArray()),
            ChecksumAlgorithm.SHA256,
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        )
        assertTrue(ok)
        val (_, bad) = ChecksumEngine.verify(
            ByteArrayInputStream("abd".toByteArray()),
            ChecksumAlgorithm.SHA256,
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        )
        assertFalse(bad)
        assertEquals(actual, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    }

    @Test
    fun `sha512 stable for same payload`() {
        val a = ChecksumEngine.compute(ByteArrayInputStream(payload), ChecksumAlgorithm.SHA512)
        val b = ChecksumEngine.compute(ByteArrayInputStream(payload), ChecksumAlgorithm.SHA512)
        assertEquals(a, b)
        assertEquals(128, a.length)
    }
}
