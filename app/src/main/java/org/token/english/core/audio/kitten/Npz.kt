package org.token.english.core.audio.kitten

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * A float32 2-D array, as the model's voice packs store it: `voices_en.npz` holds one `[510, 256]`
 * style matrix per voice, and a chunk uses the row of its token count.
 */
data class FloatMatrix(val rows: Int, val cols: Int, val values: FloatArray) {

    init {
        require(rows >= 0 && cols >= 0) { "a shape cannot be negative" }
        require(values.size == rows * cols) { "expected ${rows * cols} values, found ${values.size}" }
    }

    fun row(index: Int): FloatArray {
        require(index in 0 until rows) { "row $index outside 0..${rows - 1}" }
        return values.copyOfRange(index * cols, (index + 1) * cols)
    }

    // A data class over an array compares references by default, and two readers returning the same
    // numbers would then never be equal — the kind of equality a test relies on.
    override fun equals(other: Any?): Boolean =
        this === other || (
            other is FloatMatrix && rows == other.rows && cols == other.cols &&
                values.contentEquals(other.values)
            )

    override fun hashCode(): Int = 31 * (31 * rows + cols) + values.contentHashCode()

    override fun toString(): String = "FloatMatrix(${rows}x$cols)"
}

/**
 * The `.npy` half of a `.npz` archive — the only container numpy writes, so it is all the voice packs
 * can be until someone ships something else.
 *
 * Deliberately narrow: **little-endian float32, two dimensions, C order**. That is what the model's
 * files are, and a broader reader would be untested code pretending to be a general one. Anything else
 * returns null, which the caller reports as an unreadable voice file rather than guessing a shape.
 */
object Npy {

    private val MAGIC = byteArrayOf(0x93.toByte(), 'N'.code.toByte(), 'U'.code.toByte(), 'M'.code.toByte(), 'P'.code.toByte(), 'Y'.code.toByte())

    fun read(bytes: ByteArray): FloatMatrix? {
        if (bytes.size < 12 || !bytes.copyOfRange(0, 6).contentEquals(MAGIC)) return null
        val major = bytes[6].toInt() and 0xFF
        val (headerStart, headerLength) = when (major) {
            1 -> 10 to le16(bytes, 8)
            2, 3 -> 12 to le32(bytes, 8)
            else -> return null
        }
        if (headerStart + headerLength > bytes.size) return null
        val header = String(bytes, headerStart, headerLength, Charsets.ISO_8859_1)
        if (!header.contains("'<f4'") && !header.contains("\"<f4\"")) return null
        // Fortran order would read the same bytes in a different arrangement: refuse, do not mangle.
        if (Regex("'fortran_order':\\s*True").containsMatchIn(header)) return null
        val shape = Regex("\\(([^)]*)\\)").find(header)?.groupValues?.get(1)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?: return null
        if (shape.size != 2) return null
        val rows = shape[0]
        val cols = shape[1]
        val count = rows * cols
        val dataStart = headerStart + headerLength
        if (count < 0 || dataStart + count * 4 > bytes.size) return null
        val values = FloatArray(count)
        ByteBuffer.wrap(bytes, dataStart, count * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asFloatBuffer()
            .get(values)
        return FloatMatrix(rows, cols, values)
    }

    fun write(values: FloatArray, rows: Int, cols: Int): ByteArray {
        val header = "{'descr': '<f4', 'fortran_order': False, 'shape': ($rows, $cols), }"
        // The header starts 16-byte aligned, which is what numpy writes and what other readers expect.
        val padded = StringBuilder(header)
        while ((10 + padded.length + 1) % 16 != 0) padded.append(' ')
        padded.append('\n')
        val headerBytes = padded.toString().toByteArray(Charsets.ISO_8859_1)
        val out = ByteArray(10 + headerBytes.size + values.size * 4)
        MAGIC.copyInto(out, 0)
        out[6] = 1
        out[7] = 0
        out[8] = (headerBytes.size and 0xFF).toByte()
        out[9] = ((headerBytes.size shr 8) and 0xFF).toByte()
        headerBytes.copyInto(out, 10)
        ByteBuffer.wrap(out, 10 + headerBytes.size, values.size * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asFloatBuffer()
            .put(values)
        return out
    }

    private fun le16(bytes: ByteArray, at: Int): Int =
        (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)

    private fun le32(bytes: ByteArray, at: Int): Int =
        le16(bytes, at) or (le16(bytes, at + 2) shl 16)
}

/** Reads every `*.npy` member of an `.npz` (a zip of arrays) by its key, without numpy. */
object Npz {

    fun read(file: File): Map<String, FloatMatrix> {
        if (!file.isFile) return emptyMap()
        val arrays = LinkedHashMap<String, FloatMatrix>()
        try {
            ZipFile(file).use { zip ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory || !entry.name.endsWith(".npy")) continue
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    val matrix = Npy.read(bytes) ?: continue
                    arrays[entry.name.removeSuffix(".npy").substringAfterLast('/')] = matrix
                }
            }
        } catch (broken: Exception) {
            // A truncated or foreign archive: no voice pack is better than half of one.
            return emptyMap()
        }
        return arrays
    }
}
