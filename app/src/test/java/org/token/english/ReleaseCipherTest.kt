package org.token.english

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.secure.ReleaseCipher

class ReleaseCipherTest {

    private val cert = "test-release-certificate".toByteArray()
    private val key = ReleaseCipher.keyFromCertificate(cert)
    private val iv = ByteArray(12) { it.toByte() }

    @Test
    fun `ad secret round-trips and rejects a wrong key or tampered payload`() {
        val encrypted = ReleaseCipher.encryptString(key, "placement-id", iv)
        assertTrue(encrypted.startsWith(ReleaseCipher.STRING_PREFIX))
        assertEquals("placement-id", ReleaseCipher.decryptString(key, encrypted))

        val wrongKey = ReleaseCipher.keyFromCertificate("another-certificate".toByteArray())
        assertNull(ReleaseCipher.decryptString(wrongKey, encrypted))

        val tampered = encrypted.dropLast(2) + if (encrypted.endsWith("00")) "01" else "00"
        assertNull(ReleaseCipher.decryptString(key, tampered))
        assertNull(ReleaseCipher.decryptString(key, "v1:zz"))
    }

    @Test
    fun `asset bytes carry the LNG1 header and decrypt only under the same key`() {
        val plain = "{\"lesson\":\"سلام\"}".toByteArray(Charsets.UTF_8)
        val encrypted = ReleaseCipher.encryptBytes(key, plain, iv)
        assertTrue(ReleaseCipher.isFileMagic(encrypted))
        assertArrayEquals(plain, ReleaseCipher.decryptBytes(key, encrypted))

        val wrongKey = ReleaseCipher.keyFromCertificate("another-certificate".toByteArray())
        assertNull(ReleaseCipher.decryptBytes(wrongKey, encrypted))
        assertNull(ReleaseCipher.decryptBytes(key, encrypted.copyOf(encrypted.size - 1)))
    }

    @Test
    fun `plain assets are not mistaken for encrypted files`() {
        assertFalse(ReleaseCipher.isFileMagic("{\"lessons\":[]}".toByteArray()))
        assertFalse(ReleaseCipher.isFileMagic(byteArrayOf()))
    }
}
