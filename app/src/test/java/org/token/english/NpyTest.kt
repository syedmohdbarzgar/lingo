package org.token.english

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.token.english.core.audio.kitten.FloatMatrix
import org.token.english.core.audio.kitten.Npy
import org.token.english.core.audio.kitten.Npz
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The voice pack is a `.npz`: a zip of numpy arrays. Nothing else in the app reads that format, so the
 * reader is the one place a wrong byte order or a missed header could quietly turn every style vector
 * into noise — and the graph would still run, producing audio nobody could understand.
 */
class NpyTest {

    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun `a written array reads back with the same shape and values`() {
        val values = floatArrayOf(0.5f, -0.25f, 1f, 0f, -1f, 3.5f)
        val bytes = Npy.write(values, rows = 2, cols = 3)
        val matrix = Npy.read(bytes)
        assertEquals(FloatMatrix(2, 3, values), matrix)
        assertArrayEquals(floatArrayOf(0f, -1f, 3.5f), matrix!!.row(1), 0f)
    }

    @Test
    fun `anything but two-dimensional little-endian float32 is refused instead of guessed`() {
        val good = Npy.write(floatArrayOf(1f, 2f), rows = 1, cols = 2)
        assertNull("a non-npy file", Npy.read(ByteArray(64)))
        assertNull("too short to hold a header", Npy.read(good.copyOfRange(0, 9)))
        assertNull("truncated data", Npy.read(good.copyOfRange(0, good.size - 4)))

        // float64 and one-dimensional headers, built by hand: same magic, different contract.
        fun header(text: String): ByteArray {
            val padded = StringBuilder(text)
            while ((10 + padded.length + 1) % 16 != 0) padded.append(' ')
            padded.append('\n')
            val head = padded.toString().toByteArray(Charsets.ISO_8859_1)
            val magic = byteArrayOf(0x93.toByte(), 'N'.code.toByte(), 'U'.code.toByte(), 'M'.code.toByte(), 'P'.code.toByte(), 'Y'.code.toByte(), 1, 0)
            val length = byteArrayOf((head.size and 0xFF).toByte(), ((head.size shr 8) and 0xFF).toByte())
            return magic + length + head
        }
        assertNull("<f8>", Npy.read(header("{'descr': '<f8', 'fortran_order': False, 'shape': (1, 2), }") + ByteArray(16)))
        assertNull("a vector, not a matrix", Npy.read(header("{'descr': '<f4', 'fortran_order': False, 'shape': (2,), }") + ByteArray(8)))
        assertNull("Fortran order", Npy.read(header("{'descr': '<f4', 'fortran_order': True, 'shape': (1, 2), }") + ByteArray(8)))
    }

    @Test
    fun `an npz archive is read by the name of each member`() {
        val file = File(temporary.root, "voices_en.npz")
        ZipOutputStream(file.outputStream()).use { zip ->
            val first = Npy.write(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f), rows = 2, cols = 2)
            zip.putNextEntry(ZipEntry("eleanor.npy"))
            zip.write(first)
            zip.closeEntry()
            val second = Npy.write(floatArrayOf(9f), rows = 1, cols = 1)
            zip.putNextEntry(ZipEntry("otis.npy"))
            zip.write(second)
            zip.closeEntry()
            // A member that is not an array must not stop the rest from loading.
            zip.putNextEntry(ZipEntry("README.md"))
            zip.write("not an array".toByteArray())
            zip.closeEntry()
        }
        val arrays = Npz.read(file)
        assertEquals(setOf("eleanor", "otis"), arrays.keys)
        assertEquals(2, arrays.getValue("eleanor").rows)
        assertEquals(1, arrays.getValue("otis").rows)
    }

    @Test
    fun `a missing or broken archive yields no voices rather than an exception`() {
        assertTrue(Npz.read(File(temporary.root, "absent.npz")).isEmpty())
        val broken = File(temporary.root, "broken.npz")
        broken.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(Npz.read(broken).isEmpty())
    }
}
