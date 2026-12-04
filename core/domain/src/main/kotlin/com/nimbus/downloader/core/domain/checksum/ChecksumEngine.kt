package com.nimbus.downloader.core.domain.checksum

import com.nimbus.downloader.core.domain.model.ChecksumAlgorithm
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream

object ChecksumEngine {

    fun compute(
        input: InputStream,
        algorithm: ChecksumAlgorithm,
    ): String = when (algorithm) {
        ChecksumAlgorithm.CRC32 -> {
            val checked = CheckedInputStream(input, CRC32())
            input.use { checked.copyTo(NullOutputStream) }
            String.format("%08x", checked.checksum.value)
        }
        else -> {
            val digest = MessageDigest.getInstance(algorithm.jcaName)
            input.use { stream ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().toHex()
        }
    }

    fun verify(
        input: InputStream,
        algorithm: ChecksumAlgorithm,
        expectedHex: String?,
    ): Pair<String, Boolean> {
        val actual = compute(input, algorithm)
        val expected = expectedHex?.trim()?.lowercase() ?: return actual to true
        return actual to (actual == expected.lowercase())
    }

    private val NullOutputStream = object : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    private const val BUFFER_SIZE = 64 * 1024

    private val ChecksumAlgorithm.jcaName: String
        get() = when (this) {
            ChecksumAlgorithm.MD5 -> "MD5"
            ChecksumAlgorithm.SHA1 -> "SHA-1"
            ChecksumAlgorithm.SHA256 -> "SHA-256"
            ChecksumAlgorithm.SHA512 -> "SHA-512"
            ChecksumAlgorithm.CRC32 -> "CRC32"
        }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
