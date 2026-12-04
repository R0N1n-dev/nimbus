package com.nimbus.downloader.core.domain.model

enum class ChecksumAlgorithm(val displayName: String) {
    CRC32("CRC-32"),
    MD5("MD5"),
    SHA1("SHA-1"),
    SHA256("SHA-256"),
    SHA512("SHA-512"),
}

data class ChecksumSpec(
    val algorithm: ChecksumAlgorithm,
    val expectedHex: String?,
)
