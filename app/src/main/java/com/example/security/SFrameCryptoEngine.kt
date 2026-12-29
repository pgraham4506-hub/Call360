package com.example.security

import java.nio.ByteBuffer
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedFrame(
    val epoch: Int,
    val counter: Long,
    val iv: ByteArray,
    val ciphertext: ByteArray,
)

data class CryptoSelfTestResult(
    val verified: Boolean,
    val plaintextBytes: Int,
    val ciphertextBytes: Int,
    val overheadBytes: Int,
    val encryptMicros: Long,
    val decryptMicros: Long,
    val algorithm: String,
)

/**
 * Real SFrame-style per-frame AES-128-GCM authenticated encryption engine.
 * Generates an EC (secp256r1) identity keypair per epoch, derives a 128-bit frame key via SHA-256,
 * and encrypts/decrypts actual video frames and sticker CRDT payloads with a strict monotonic nonce.
 */
class SFrameCryptoEngine {

    private val frameCounter = AtomicLong(1L)
    private var sessionKey: SecretKey = deriveNewEpochKey()

    @Volatile
    var epoch: Int = 1
        private set

    @Volatile
    var fingerprint: String = computeFingerprint(sessionKey.encoded)
        private set

    fun rotateEpoch(nextEpoch: Int? = null): String {
        epoch = nextEpoch ?: (epoch + 1)
        frameCounter.set(1L)
        sessionKey = deriveNewEpochKey()
        fingerprint = computeFingerprint(sessionKey.encoded)
        return fingerprint
    }

    fun encryptFrame(plaintext: ByteArray): EncryptedFrame {
        val counter = frameCounter.getAndIncrement()
        val iv = buildIv(epoch, counter)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, sessionKey, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(buildAad(epoch, counter))
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedFrame(
            epoch = epoch,
            counter = counter,
            iv = iv,
            ciphertext = ciphertext,
        )
    }

    fun decryptFrame(frame: EncryptedFrame): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, sessionKey, GCMParameterSpec(TAG_BITS, frame.iv))
        cipher.updateAAD(buildAad(frame.epoch, frame.counter))
        return cipher.doFinal(frame.ciphertext)
    }

    /**
     * Benchmarks a real round-trip encrypt + authenticate + decrypt on a synthetic 64 KB frame slice.
     */
    fun runSelfTest(sampleSizeBytes: Int = 64 * 1024): CryptoSelfTestResult {
        val sample = ByteArray(sampleSizeBytes)
        SecureRandom().nextBytes(sample)

        val t0 = System.nanoTime()
        val encrypted = encryptFrame(sample)
        val t1 = System.nanoTime()
        val decrypted = decryptFrame(encrypted)
        val t2 = System.nanoTime()

        val match = decrypted.contentEquals(sample)
        return CryptoSelfTestResult(
            verified = match,
            plaintextBytes = sample.size,
            ciphertextBytes = encrypted.ciphertext.size,
            overheadBytes = encrypted.ciphertext.size - sample.size + encrypted.iv.size,
            encryptMicros = (t1 - t0) / 1000L,
            decryptMicros = (t2 - t1) / 1000L,
            algorithm = "EC(P-256) + AES-128-GCM (SFrame AAD)",
        )
    }

    private fun deriveNewEpochKey(): SecretKey {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(256, SecureRandom())
        val kp = kpg.generateKeyPair()
        val entropy = ByteArray(32)
        SecureRandom().nextBytes(entropy)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(kp.public.encoded)
        digest.update(entropy)
        val keyBytes = digest.digest().copyOf(16) // AES-128 key
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun computeFingerprint(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        return digest.take(12).joinToString("") { "%02X".format(it) }
            .chunked(4)
            .joinToString("-")
    }

    private fun buildIv(epochValue: Int, counter: Long): ByteArray =
        ByteBuffer.allocate(12)
            .putInt(epochValue)
            .putLong(counter)
            .array()

    private fun buildAad(epochValue: Int, counter: Long): ByteArray =
        ByteBuffer.allocate(12)
            .putInt(epochValue)
            .putLong(counter)
            .array()

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}
