package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenFile
import org.token.english.core.audio.kitten.KittenInstall
import org.token.english.core.audio.kitten.KittenManifest
import org.token.english.core.audio.kitten.KittenVoiceStore
import java.io.File
import java.nio.file.Files

/**
 * The Kitten voice's download half, on the host JVM: what the manifest may say, where a file may
 * land, and what "installed" is allowed to mean.
 *
 * The engine half (synthesis) is not built yet — it needs the ONNX runtime and the real model — so
 * what is pinned here is the half that decides whether a model is fit to *use*: a truncated download
 * and a substituted file must both be refused before anything reads them.
 */
class KittenVoiceStoreTest {

    private fun tempRoot(): File = Files.createTempDirectory("kitten-voice").toFile()

    private fun manifestFor(vararg files: Pair<String, ByteArray>): KittenManifest {
        val entries = files.map { (name, body) ->
            val file = Files.createTempFile("entry", ".bin").toFile().apply { writeBytes(body) }
            KittenFile(name = name, bytes = body.size.toLong(), sha256 = KittenVoiceStore.sha256(file))
        }
        return KittenManifest(version = "test-voice", files = entries)
    }

    @Test
    fun `a manifest with every file present and matching is installed`() {
        val root = tempRoot()
        val manifest = manifestFor("model.onnx" to ByteArray(64) { 1 })

        val store = KittenVoiceStore(root)
        store.directory.mkdirs()
        manifest.files.forEach { file ->
            val part = store.temporaryFor(file.name)
            part.writeBytes(ByteArray(file.bytes.toInt()) { 1 })
            assertTrue("the verified download is moved into place", store.commit(part, file))
        }

        val state = store.state(manifest)
        assertTrue("expected Installed, got $state", state is KittenInstall.Installed)
        assertEquals(manifest.totalBytes, (state as KittenInstall.Installed).bytes)
        assertEquals("test-voice", state.version)
    }

    @Test
    fun `a truncated download is deleted and never installed`() {
        val root = tempRoot()
        val manifest = manifestFor("model.onnx" to ByteArray(64) { 1 })
        val file = manifest.files.single()
        val store = KittenVoiceStore(root)

        val part = store.temporaryFor(file.name)
        part.parentFile?.mkdirs()
        part.writeBytes(ByteArray(10) { 1 }) // far short of `bytes`

        assertFalse("a short file is refused on size alone", store.commit(part, file))
        assertFalse("and it is not left behind", part.exists())
        assertFalse("nothing reached the destination", store.destinationOf(file).exists())
    }

    @Test
    fun `the right size with the wrong bytes is refused`() {
        val root = tempRoot()
        val manifest = manifestFor("model.onnx" to ByteArray(64) { 1 })
        val file = manifest.files.single()
        val store = KittenVoiceStore(root)

        val part = store.temporaryFor(file.name)
        part.parentFile?.mkdirs()
        part.writeBytes(ByteArray(64) { 2 }) // same length, different content

        assertFalse("the digest is what makes a substituted file harmless", store.commit(part, file))
        assertFalse(part.exists())
    }

    @Test
    fun `half a voice is Partial, not installed`() {
        val root = tempRoot()
        val manifest = manifestFor(
            "model.onnx" to ByteArray(32) { 1 },
            "config.json" to ByteArray(16) { 2 },
        )
        val store = KittenVoiceStore(root)
        store.directory.mkdirs()
        val first = manifest.files.first()
        store.destinationOf(first).writeBytes(ByteArray(first.bytes.toInt()) { 1 })

        assertEquals(KittenInstall.Partial(present = 1, expected = 2), store.state(manifest))
    }

    @Test
    fun `a file of the wrong size already on disk is not counted as present and matching`() {
        val root = tempRoot()
        val manifest = manifestFor("model.onnx" to ByteArray(32) { 1 })
        val store = KittenVoiceStore(root)
        store.directory.mkdirs()
        val file = manifest.files.single()
        store.destinationOf(file).writeBytes(ByteArray(8) { 1 })

        assertEquals(KittenInstall.Partial(present = 1, expected = 1), store.state(manifest))
    }

    @Test
    fun `every file lands inside the app's own voice directory`() {
        val root = tempRoot()
        val store = KittenVoiceStore(root)
        val file = KittenFile(name = "model.onnx", bytes = 1, sha256 = "0".repeat(64))

        val destination = store.destinationOf(file).canonicalPath
        assertTrue(
            "a model must never be written outside the internal voice directory: $destination",
            destination.startsWith(store.directory.canonicalPath + File.separator),
        )
        assertTrue("and that directory is inside the app's own files dir", store.directory.canonicalPath.startsWith(root.canonicalPath))
    }

    @Test
    fun `a name that could escape the directory is refused`() {
        val store = KittenVoiceStore(tempRoot())
        listOf("../model.onnx", "/etc/passwd", "sub/model.onnx", ".hidden", "").forEach { name ->
            assertFalse("\"$name\" must not be usable", KittenManifest.isSafeName(name))
        }
        assertTrue(KittenManifest.isSafeName("model.onnx"))
        assertTrue(KittenManifest.isSafeName("config.v2.json"))
    }

    @Test
    fun `clear removes the voice and leaves the rest of the app alone`() {
        val root = tempRoot()
        val manifest = manifestFor("model.onnx" to ByteArray(8) { 1 })
        val store = KittenVoiceStore(root)
        store.directory.mkdirs()
        store.destinationOf(manifest.files.single()).writeBytes(ByteArray(8) { 1 })
        val neighbour = File(root, "english.db").apply { writeText("progress") }

        store.clear()

        assertFalse(store.directory.exists())
        assertEquals(KittenInstall.Absent, store.state(manifest))
        assertTrue("only the voice is cleared", neighbour.exists())
    }
}
