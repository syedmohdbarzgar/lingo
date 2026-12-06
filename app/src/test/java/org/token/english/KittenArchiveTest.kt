package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenArchive
import org.token.english.core.audio.kitten.KittenFile
import org.token.english.core.audio.kitten.KittenInstall
import org.token.english.core.audio.kitten.KittenManifest
import org.token.english.core.audio.kitten.KittenVoiceStore
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The archive half of a model download: one `.zip` per engine, unpacked only where it may go.
 *
 * The interesting cases are all refusals. A zip is the only download that can name **many** files,
 * so it is the only one that can name a path outside the voice directory — `../databases/progress.db`
 * is an app's learner data — and an archive that is a bomb is a full disk. Both are checked against
 * real archives written by the test, not against a mock.
 */
class KittenArchiveTest {

    private fun tempDir(prefix: String): File =
        Files.createTempDirectory(prefix).toFile().apply { mkdirs() }

    private fun archive(entries: List<Pair<String, ByteArray>>): File {
        val file = Files.createTempFile("model", ".zip").toFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, body) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(body)
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun `flat entries are unpacked under the target directory`() {
        val into = tempDir("into")
        val zip = archive(listOf("model.onnx" to ByteArray(16) { 2 }, "tokens.txt" to "abc".toByteArray()))

        val names = KittenArchive.extract(zip, into, maxBytes = 1_000_000)

        assertEquals(listOf("model.onnx", "tokens.txt"), names)
        assertEquals(16, File(into, "model.onnx").length().toInt())
        assertEquals("abc", File(into, "tokens.txt").readText())
    }

    @Test
    fun `an entry that walks out of the directory is refused before anything else is written`() {
        val into = tempDir("into")
        val zip = archive(
            listOf(
                "ok.bin" to ByteArray(4),
                "../escaped.bin" to ByteArray(4),
            ),
        )

        assertNull(KittenArchive.extract(zip, into, maxBytes = 1_000_000))
        assertTrue("the file written before the refusal is gone", into.listFiles().isNullOrEmpty())
        assertEquals("nothing outside the directory either", false, File(into.parentFile, "escaped.bin").exists())
    }

    @Test
    fun `an entry in a subdirectory is refused too`() {
        val into = tempDir("into")
        val zip = archive(listOf("sub/model.onnx" to ByteArray(4)))

        assertNull(KittenArchive.extract(zip, into, maxBytes = 1_000_000))
    }

    @Test
    fun `an archive over the byte budget is refused`() {
        val into = tempDir("into")
        val zip = archive(listOf("model.onnx" to ByteArray(4096)))

        assertNull(KittenArchive.extract(zip, into, maxBytes = 1024))
        assertTrue(into.listFiles().isNullOrEmpty())
    }

    @Test
    fun `an empty archive is not a model`() {
        val into = tempDir("into")
        val zip = archive(emptyList())

        assertNull(KittenArchive.extract(zip, into, maxBytes = 1_000_000))
    }

    @Test
    fun `a verified archive installs and is remembered by its digest`() {
        val root = tempDir("root")
        val store = KittenVoiceStore(root)
        val zip = archive(listOf("model.onnx" to ByteArray(32) { 3 }, "tokens.txt" to "x".toByteArray()))
        val file = KittenFile(
            name = "kitten.zip",
            bytes = zip.length(),
            sha256 = KittenVoiceStore.sha256(zip),
        )
        val manifest = KittenManifest(version = "v1", files = listOf(file))

        assertTrue(store.installArchive(file, zip))
        assertEquals(32, File(store.directory, "model.onnx").length().toInt())
        assertEquals(KittenInstall.Installed("v1", file.bytes), store.state(manifest))
    }

    @Test
    fun `a newer model replaces the previous install completely`() {
        // A model is loaded by name, so a file only the old version had is not harmless: it is stale
        // weights next to the new ones. The install therefore clears the voice directory before the
        // verified archive moves in, and the marker follows the new digest.
        val root = tempDir("root")
        val store = KittenVoiceStore(root)

        val oldZip = archive(
            listOf(
                "model.onnx" to ByteArray(16) { 1 },
                "old-only.txt" to "gone".toByteArray(),
            ),
        )
        val oldFile = KittenFile("voice.zip", oldZip.length(), KittenVoiceStore.sha256(oldZip))
        assertTrue(store.installArchive(oldFile, oldZip))
        assertTrue(File(store.directory, "old-only.txt").exists())

        val newZip = archive(
            listOf(
                "model.onnx" to ByteArray(32) { 2 },
                "new-only.txt" to "here".toByteArray(),
            ),
        )
        val newFile = KittenFile("voice.zip", newZip.length(), KittenVoiceStore.sha256(newZip))
        val newer = KittenManifest(version = "v2", files = listOf(newFile))

        assertTrue(store.installArchive(newFile, newZip))

        assertTrue("the new model is in place", File(store.directory, "model.onnx").length() == 32L)
        assertTrue(File(store.directory, "new-only.txt").exists())
        assertTrue("nothing of the old version survives", !File(store.directory, "old-only.txt").exists())
        assertEquals(KittenInstall.Installed("v2", newFile.bytes), store.state(newer))
        assertEquals(
            "the marker names the new archive, so the old one cannot read as installed",
            newFile.sha256,
            File(store.directory, KittenVoiceStore.ARCHIVE_MARKER).readText().trim(),
        )
    }

    @Test
    fun `a substituted archive installs nothing`() {
        val root = tempDir("root")
        val store = KittenVoiceStore(root)
        val zip = archive(listOf("model.onnx" to ByteArray(8)))
        val lying = KittenFile(
            name = "kitten.zip",
            bytes = zip.length(),
            // A digest for something else: what a rewritten manifest or a swapped file looks like.
            sha256 = "0".repeat(64),
        )

        assertTrue(!store.installArchive(lying, zip))
        assertTrue("nothing reaches the voice directory", store.directory.listFiles().isNullOrEmpty())
    }
}
