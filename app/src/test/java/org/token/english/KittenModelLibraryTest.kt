package org.token.english

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.token.english.core.audio.kitten.KittenModelLibrary
import org.token.english.core.audio.kitten.Npy
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * What a downloaded archive tells the app about itself.
 *
 * The fixtures are the archive's own `config.json` and `vocab.json` (the Pico build the owner hosts),
 * so the assertions are about the real document: a new upload whose names or sample rate change is
 * visible here instead of only on a phone.
 */
class KittenModelLibraryTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private fun installedDirectory(withGraph: Boolean = true, withVoices: Boolean = true): File {
        val directory = temporary.newFolder()
        for (name in listOf("config.json", "vocab.json")) {
            val bytes = javaClass.getResourceAsStream("/kitten/$name")!!.use { it.readBytes() }
            File(directory, name).writeBytes(bytes)
        }
        if (withGraph) File(directory, "kitten_tts_2_pico_en.onnx").writeText("placeholder graph")
        if (withVoices) {
            ZipOutputStream(File(directory, "voices_en.npz").outputStream()).use { zip ->
                val values = FloatArray(4 * 256) { it.toFloat() / 1000f }
                zip.putNextEntry(ZipEntry("eleanor.npy"))
                zip.write(Npy.write(values, rows = 4, cols = 256))
                zip.closeEntry()
            }
        }
        return directory
    }

    @Test
    fun `the archive's config names the graph, the rate and the voices`() {
        val config = KittenModelLibrary(installedDirectory()).config()!!
        assertEquals("Kitten TTS 2 Pico", config.name)
        assertEquals(24_000, config.sampleRate)
        assertEquals("kitten_tts_2_pico_en.onnx", config.graph)
        assertEquals("vocab.json", config.vocabFile)
        assertEquals("voices_en.npz", config.voicesFile)
        assertEquals(
            listOf("Eleanor", "Edith", "Otis", "Frank"),
            config.voices.map { it.name },
        )
        assertEquals("eleanor", config.defaultVoice?.key)
    }

    @Test
    fun `the vocab is the real alphabet, ids included`() {
        val vocab = KittenModelLibrary(installedDirectory()).vocab()!!
        assertEquals(119, vocab.size)
        assertEquals(16, vocab[" "])
        assertEquals(4, vocab["."])
        assertEquals(24, vocab["A"])
    }

    @Test
    fun `a style row is chosen by the chunk's token count`() {
        val library = KittenModelLibrary(installedDirectory())
        val style = library.style("eleanor", tokenCount = 2)!!
        assertEquals(256, style.size)
        assertEquals(1 * 256 / 1000f, style[0], 0.0001f)
        // Past the end of the pack the last row is used rather than failing.
        val clamped = library.style("eleanor", tokenCount = 900)!!
        assertEquals(3 * 256 / 1000f, clamped[0], 0.0001f)
    }

    @Test
    fun `an unknown voice key falls back to the first pack rather than silence`() {
        val library = KittenModelLibrary(installedDirectory())
        assertArrayEquals(
            library.style("eleanor", tokenCount = 1),
            library.style("nobody", tokenCount = 1),
            0f,
        )
    }

    @Test
    fun `completeness needs the graph, the alphabet and a voice pack`() {
        assertTrue(KittenModelLibrary(installedDirectory()).isComplete)
        assertFalse("no graph", KittenModelLibrary(installedDirectory(withGraph = false)).isComplete)
        assertFalse("no voices", KittenModelLibrary(installedDirectory(withVoices = false)).isComplete)
        assertFalse("nothing at all", KittenModelLibrary(temporary.newFolder()).isComplete)
    }

    @Test
    fun `a directory with no config has no model, and a broken one is not repaired`() {
        assertNull(KittenModelLibrary(temporary.newFolder()).config())
        val broken = temporary.newFolder()
        File(broken, "config.json").writeText("{")
        assertNull(KittenModelLibrary(broken).config())
    }
}
