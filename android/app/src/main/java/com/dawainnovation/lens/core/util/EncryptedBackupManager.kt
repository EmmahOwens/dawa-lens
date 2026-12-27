package com.dawainnovation.lens.core.util

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedBackupEnvelope(
    val format: String = "dawa-lens-backup-v1",
    val kdf: String = "PBKDF2-SHA256",
    val iterations: Int = EncryptedBackupManager.DEFAULT_ITERATIONS,
    val saltB64: String,
    val ivB64: String,
    val ciphertextB64: String,
    val createdAt: String,
)

/**
 * Interoperable AES-256-GCM + PBKDF2-SHA256 backup encryptor matching
 * Web `src/lib/encryptedBackup.ts` byte-for-byte.
 */
object EncryptedBackupManager {
    const val DEFAULT_ITERATIONS = 210_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(plaintextJson: String, passphrase: String, createdAtIso: String): String {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }

        val key = deriveKey(passphrase, salt, DEFAULT_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))

        val encoder = Base64.getEncoder()
        val envelope = EncryptedBackupEnvelope(
            saltB64 = encoder.encodeToString(salt),
            ivB64 = encoder.encodeToString(iv),
            ciphertextB64 = encoder.encodeToString(ciphertext),
            createdAt = createdAtIso,
        )
        return json.encodeToString(envelope)
    }

    fun decrypt(envelopeJson: String, passphrase: String): String {
        require(passphrase.isNotEmpty()) { "Passphrase is required." }
        val envelope = json.decodeFromString<EncryptedBackupEnvelope>(envelopeJson)
        require(envelope.format == "dawa-lens-backup-v1") { "Unsupported backup format." }

        val decoder = Base64.getDecoder()
        val salt = decoder.decode(envelope.saltB64)
        val iv = decoder.decode(envelope.ivB64)
        val ciphertext = decoder.decode(envelope.ciphertextB64)

        val key = deriveKey(passphrase, salt, envelope.iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val plain = cipher.doFinal(ciphertext)
        return String(plain, Charsets.UTF_8)
    }
}
