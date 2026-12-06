package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.token.english.core.audio.kitten.KittenManifest

/**
 * The datacenter's manifest is the only thing this app trusts about the Kitten voice, so its
 * grammar is pinned here: the rules exist to keep a download from writing outside the voice
 * directory, from installing the same file twice, and from planning a download no phone can hold.
 */
class KittenManifestTest {

    private val digest = "a".repeat(64)

    private fun doc(vararg files: String, version: String = "kitten-tts-2-nano-int8"): String =
        """{"version":"$version","files":[${files.joinToString(",")}]}"""

    private fun file(name: String = "model.onnx", bytes: Long = 17_400_000, sha: String = digest) =
        """{"name":"$name","bytes":$bytes,"sha256":"$sha"}"""

    @Test
    fun `a well formed manifest parses, and its total is the sum of its files`() {
        val manifest = KittenManifest.parse(doc(file(), file(name = "config.json", bytes = 2_000)))

        assertEquals("kitten-tts-2-nano-int8", manifest.version)
        assertEquals(2, manifest.files.size)
        assertEquals(17_402_000, manifest.totalBytes)
    }

    @Test
    fun `a name that could escape the directory is refused at parse time`() {
        listOf("../model.onnx", "sub/model.onnx", ".hidden", "/data/model.onnx").forEach { name ->
            assertThrows(
                "the manifest may not name \"$name\"",
                IllegalArgumentException::class.java,
            ) { KittenManifest.parse(doc(file(name = name))) }
        }
    }

    @Test
    fun `the same file twice is refused, because which copy is the model would be a guess`() {
        assertThrows(IllegalArgumentException::class.java) {
            KittenManifest.parse(doc(file(), file()))
        }
    }

    @Test
    fun `a digest that is not 64 lowercase hex characters is refused`() {
        listOf("", "abc", "A".repeat(64), "z".repeat(64)).forEach { sha ->
            assertThrows("digest \"$sha\" is not usable", IllegalArgumentException::class.java) {
                KittenManifest.parse(doc(file(sha = sha)))
            }
        }
    }

    @Test
    fun `a manifest with no files, or more than it may list, is refused`() {
        assertThrows(IllegalArgumentException::class.java) { KittenManifest.parse(doc()) }
        val tooMany = (1..(KittenManifest.MAX_FILES + 1)).map { file(name = "part$it.onnx") }
        assertThrows(IllegalArgumentException::class.java) { KittenManifest.parse(doc(*tooMany.toTypedArray())) }
    }

    @Test
    fun `a file larger than a phone voice may be, or a zero-sized one, is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            KittenManifest.parse(doc(file(bytes = KittenManifest.MAX_FILE_BYTES + 1)))
        }
        assertThrows(IllegalArgumentException::class.java) { KittenManifest.parse(doc(file(bytes = 0))) }
    }

    @Test
    fun `a version is required`() {
        assertThrows(IllegalArgumentException::class.java) {
            KittenManifest.parse(doc(file(), version = ""))
        }
    }
}
