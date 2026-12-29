package org.token.english.core.secure

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Mirrors `buildSrc/.../ReleaseAssetsTask.kt`. Keep the two in step:
 * key = SHA-256(signing-certificate bytes || SALT),
 * file = "LNG1" + 12-byte IV + AES-GCM ciphertext,
 * string payload = "v1:" + hex(IV + ciphertext).
 *
 * The key comes from the APK's own signing certificate (public), so the private
 * release key never ships; release assets and BuildConfig ad ids are encrypted
 * at build time and fail closed under a different signing key.
 */
object ReleaseCipher {
    const val STRING_PREFIX = "v1:"
    const val SALT = "org.token.english.release.v1"
    private val MAGIC = "LNG1".toByteArray(Charsets.US_ASCII)

    fun keyFromCertificate(certificate: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256")
            .digest(certificate + SALT.toByteArray(Charsets.UTF_8))

    fun isFileMagic(bytes: ByteArray, length: Int = bytes.size): Boolean {
        if (length < MAGIC.size) return false
        for (i in MAGIC.indices) if (bytes[i] != MAGIC[i]) return false
        return true
    }

    fun encryptString(key: ByteArray, plain: String, iv: ByteArray = randomIv()): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return STRING_PREFIX + hex(iv + encrypted)
    }

    /** Returns null when [payload] is malformed or fails authentication. */
    fun decryptString(key: ByteArray, payload: String): String? {
        if (!payload.startsWith(STRING_PREFIX)) return null
        val bytes = unhex(payload.removePrefix(STRING_PREFIX)) ?: return null
        if (bytes.size < IV_BYTES + TAG_BYTES) return null
        return try {
            val iv = bytes.copyOfRange(0, IV_BYTES)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            String(cipher.doFinal(bytes.copyOfRange(IV_BYTES, bytes.size)), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun decryptingCipher(key: ByteArray, iv: ByteArray): Cipher {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return cipher
    }

    fun encryptBytes(key: ByteArray, plain: ByteArray, iv: ByteArray = randomIv()): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return MAGIC + iv + cipher.doFinal(plain)
    }

    fun decryptBytes(key: ByteArray, payload: ByteArray): ByteArray? {
        if (!isFileMagic(payload)) return null
        if (payload.size < MAGIC.size + IV_BYTES + TAG_BYTES) return null
        val iv = payload.copyOfRange(MAGIC.size, MAGIC.size + IV_BYTES)
        return try {
            val cipher = decryptingCipher(key, iv)
            cipher.doFinal(payload, MAGIC.size + IV_BYTES, payload.size - MAGIC.size - IV_BYTES)
        } catch (_: Exception) {
            null
        }
    }

    fun randomIv(): ByteArray = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }

    private fun hex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append("0123456789abcdef"[(b.toInt() shr 4) and 0xF])
            sb.append("0123456789abcdef"[b.toInt() and 0xF])
        }
        return sb.toString()
    }

    private fun unhex(text: String): ByteArray? {
        if (text.length % 2 != 0) return null
        val out = ByteArray(text.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(text[i * 2], 16)
            val lo = Character.digit(text[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    const val IV_BYTES = 12
    const val TAG_BYTES = 16
}
