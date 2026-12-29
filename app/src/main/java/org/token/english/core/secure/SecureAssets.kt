package org.token.english.core.secure

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import javax.crypto.CipherInputStream

/**
 * Opens an asset whether it is plain (debug builds and unit tests) or encrypted
 * at build time for release ("LNG1" header, key derived from the release signing
 * certificate). A plain asset passes through unchanged, so one reader serves both.
 */
object SecureAssets {
    fun open(context: Context, path: String): InputStream {
        val raw = context.assets.open(path)
        val head = ByteArray(4)
        var got = 0
        while (got < head.size) {
            val n = raw.read(head, got, head.size - got)
            if (n < 0) break
            got += n
        }
        if (!ReleaseCipher.isFileMagic(head, got)) {
            return SequenceInputStream(ByteArrayInputStream(head, 0, got), raw)
        }
        val certificate = SigningCertificates.bytes(context)
            ?: throw IOException("signing certificate unavailable for encrypted asset $path")
        val key = ReleaseCipher.keyFromCertificate(certificate)
        val iv = ByteArray(ReleaseCipher.IV_BYTES)
        readFully(raw, iv, path)
        return CipherInputStream(raw, ReleaseCipher.decryptingCipher(key, iv))
    }

    private fun readFully(input: InputStream, target: ByteArray, path: String) {
        var got = 0
        while (got < target.size) {
            val n = input.read(target, got, target.size - got)
            if (n < 0) throw IOException("truncated encrypted asset $path")
            got += n
        }
    }
}

object AdSecrets {
    /** Decrypts a release BuildConfig ad id; debug values (no "v1:" prefix) pass through. */
    fun value(context: Context, raw: String): String {
        if (raw.isEmpty() || !raw.startsWith(ReleaseCipher.STRING_PREFIX)) return raw
        val certificate = SigningCertificates.bytes(context) ?: return ""
        val key = ReleaseCipher.keyFromCertificate(certificate)
        return ReleaseCipher.decryptString(key, raw).orEmpty()
    }
}
