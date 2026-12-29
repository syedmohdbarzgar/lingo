package org.token.english.content

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Mirrors the app's `core/secure/ReleaseCipher.kt`. Keep the two in step:
 * key = SHA-256(signing-certificate bytes || SALT), file header = "LNG1" +
 * 12-byte IV + AES-GCM ciphertext, string payload = "v1:" + hex(IV + ciphertext).
 * The key is derived from the release signing certificate (public), so the
 * private signing key never leaves the keystore; it binds the release assets to
 * the APK's own signature and makes a repackaged APK fail to decrypt them.
 */
object ReleaseCipher {
    const val SALT = "org.token.english.release.v1"
    const val STRING_PREFIX = "v1:"
    val MAGIC = byteArrayOf('L'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), '1'.code.toByte())

    fun keyFromCertificate(certificate: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256")
            .digest(certificate + SALT.toByteArray(Charsets.UTF_8))

    fun encryptString(key: ByteArray, plain: String): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return STRING_PREFIX + hex(iv + encrypted)
    }

    fun encryptFile(key: ByteArray, source: File, target: File) {
        target.parentFile.mkdirs()
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        FileInputStream(source).use { input ->
            FileOutputStream(target).use { output ->
                output.write(MAGIC)
                output.write(iv)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                CipherOutputStream(output, cipher).use { encrypted -> input.copyTo(encrypted) }
            }
        }
    }

    private fun hex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append("0123456789abcdef"[(b.toInt() shr 4) and 0xF])
            sb.append("0123456789abcdef"[b.toInt() and 0xF])
        }
        return sb.toString()
    }
}

/**
 * Build-time encryption of the app's assets for release builds (v119).
 * Debug builds keep the plain source assets, so the learning content stays
 * inspectable while developing and tests read the authored JSON as before.
 */
@CacheableTask
abstract class EncryptReleaseAssetsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    /** Base64 of the release signing certificate (public), read from keystore.properties. */
    @get:Input
    abstract val certificateBase64: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun encrypt() {
        val encoded = certificateBase64.get()
        require(encoded.isNotBlank()) {
            "Release signing certificate is missing: set keystore.properties before assembling a release " +
                "(assets and ad keys are encrypted with the release key)."
        }
        val certificate = java.util.Base64.getDecoder().decode(encoded)
        val key = ReleaseCipher.keyFromCertificate(certificate)
        val source = sourceDir.get().asFile
        val targetRoot = outputDir.get().asFile
        if (targetRoot.exists()) targetRoot.deleteRecursively()
        targetRoot.mkdirs()
        source.walkTopDown().filter { it.isFile }.forEach { file ->
            val relative = file.relativeTo(source).path
            ReleaseCipher.encryptFile(key, file, File(targetRoot, relative))
        }
    }
}
