package com.nimbus.downloader.core.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.nimbus.downloader.core.domain.repository.CredentialRepository
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class KeystoreCredentialStore constructor(
    private val context: Context,
) : CredentialRepository {

    private val keyAlias = "nimbus_credential_key"
    private val secretDir: File
        get() = File(context.filesDir, "secrets").apply { mkdirs() }

    private fun secretFile(key: String): File = File(secretDir, key.toByteArray().sha256Hex() + ".bin")

    private fun obtainKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override suspend fun store(key: String, secret: CharArray) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, obtainKey())
        val ciphertext = cipher.doFinal(String(secret).toByteArray(Charsets.UTF_8))
        val iv: ByteArray = cipher.iv
        val payload = iv + ciphertext
        secretFile(key).writeBytes(payload)
        secret.fill('\u0000')
    }

    override suspend fun read(key: String): CharArray? {
        val file = secretFile(key)
        if (!file.exists()) return null
        val payload = file.readBytes()
        val iv = payload.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = payload.copyOfRange(GCM_IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, obtainKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8).toCharArray()
    }

    override suspend fun delete(key: String) {
        secretFile(key).delete()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
    }
}

private fun ByteArray.sha256Hex(): String =
    java.security.MessageDigest.getInstance("SHA-256").digest(this)
        .joinToString("") { "%02x".format(it) }

