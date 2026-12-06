package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenFetcher
import org.token.english.core.audio.kitten.KittenFile
import org.token.english.core.audio.kitten.KittenInstall
import org.token.english.core.audio.kitten.KittenManifest
import org.token.english.core.audio.kitten.KittenSource
import org.token.english.core.audio.kitten.KittenVoiceStore
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The download rules without a socket: what the app refuses before it stores anything.
 *
 * The transport is a fake here on purpose — a real one can fail in ways a host test cannot see (DNS,
 * a captive portal, a proxy answering 200 with a login page), but everything the app *decides* is
 * testable, and this is where a rule that quietly stops holding shows up.
 */
class KittenFetcherTest {

    private fun digestOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private class FakeSource(
        val text: String? = null,
        val bytes: ByteArray = ByteArray(0),
        val textFails: Boolean = false,
        val streamFails: Boolean = false,
        /** Sends this many bytes no matter what the manifest promised. */
        val endlessBytes: ByteArray? = null,
    ) : KittenSource {
        var openedUrls = mutableListOf<String>()
        override fun text(url: String): String {
            openedUrls += url
            if (textFails) throw IOException("no network")
            return text ?: error("no manifest configured")
        }

        override fun stream(url: String): InputStream {
            openedUrls += url
            if (streamFails) throw IOException("no network")
            return ByteArrayInputStream(endlessBytes ?: bytes)
        }
    }

    private fun manifestFor(body: ByteArray, name: String = "model.onnx"): KittenManifest =
        KittenManifest(
            version = "test-voice",
            files = listOf(KittenFile(name = name, bytes = body.size.toLong(), sha256 = digestOf(body))),
        )

    private fun root(): File = Files.createTempDirectory("kitten-fetch").toFile()

    /** A real archive, because the archive path has to be exercised as bytes, not as a mock. */
    private fun archiveBytes(entries: Map<String, ByteArray>): ByteArray {
        val file = Files.createTempFile("voice", ".zip").toFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, body) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(body)
                zip.closeEntry()
            }
        }
        return file.readBytes().also { file.delete() }
    }

    @Test
    fun `an archive manifest is verified and then unpacked instead of kept as a zip`() {
        val zip = archiveBytes(mapOf("model.onnx" to ByteArray(512) { 4 }, "tokens.txt" to "a b".toByteArray()))
        val store = KittenVoiceStore(root())
        val manifest = manifestFor(zip, name = "voice.zip")
        val fetcher = KittenFetcher(store, FakeSource(bytes = zip))
        val progress = mutableListOf<Long>()

        assertTrue(
            "a verified archive is installed",
            fetcher.download("https://example.test/voice.zip", manifest.files.single()) {
                progress += it.bytes
            },
        )

        val kept = store.directory.listFiles()?.map { it.name }.orEmpty()
        assertTrue("the model is unpacked", kept.contains("model.onnx"))
        assertTrue("every entry is unpacked", kept.contains("tokens.txt"))
        assertFalse("the archive itself is not kept", kept.contains("voice.zip"))
        assertFalse("nor a half-download", kept.any { it.endsWith(".part") })
        assertTrue("progress reached the promised size", progress.lastOrNull() == zip.size.toLong())
        assertTrue(store.state(manifest) is KittenInstall.Installed)
    }

    @Test
    fun `an archive whose digest does not match is neither unpacked nor kept`() {
        val zip = archiveBytes(mapOf("model.onnx" to ByteArray(256)))
        val store = KittenVoiceStore(root())
        val file = KittenFile(name = "voice.zip", bytes = zip.size.toLong(), sha256 = "1".repeat(64))
        val fetcher = KittenFetcher(store, FakeSource(bytes = zip))

        assertFalse(fetcher.download("https://example.test/voice.zip", file))

        assertTrue("nothing is installed", store.directory.listFiles().isNullOrEmpty())
        assertEquals(KittenInstall.Absent, store.state(KittenManifest(version = "v1", files = listOf(file))))
    }

    @Test
    fun `a plain http url is refused before anything is opened`() {
        val source = FakeSource(bytes = ByteArray(4))
        val fetcher = KittenFetcher(KittenVoiceStore(root()), source)
        val manifest = manifestFor(ByteArray(4))

        assertFalse(fetcher.download("http://example.test/model.onnx", manifest.files.single()))
        assertNull(fetcher.manifest("http://example.test/manifest.json"))
        assertTrue("no connection may be attempted for an insecure URL", source.openedUrls.isEmpty())
    }

    @Test
    fun `an https download that matches the manifest is installed`() {
        val body = ByteArray(4096) { (it % 251).toByte() }
        val store = KittenVoiceStore(root())
        val manifest = manifestFor(body)
        val fetcher = KittenFetcher(store, FakeSource(bytes = body))

        assertTrue(fetcher.download("https://example.test/model.onnx", manifest.files.single()))
        assertTrue(store.state(manifest) is KittenInstall.Installed)
    }

    @Test
    fun `a server that sends more than the manifest promised is stopped`() {
        val promised = ByteArray(1024) { 1 }
        val store = KittenVoiceStore(root())
        val manifest = manifestFor(promised)
        val fetcher = KittenFetcher(store, FakeSource(endlessBytes = ByteArray(4096) { 1 }))

        assertFalse(fetcher.download("https://example.test/model.onnx", manifest.files.single()))
        assertFalse("nothing is left half written", store.temporaryFor("model.onnx").exists())
        assertEquals(KittenInstall.Absent, store.state(manifest))
    }

    @Test
    fun `a transport failure leaves no file behind`() {
        val store = KittenVoiceStore(root())
        val manifest = manifestFor(ByteArray(16))
        val fetcher = KittenFetcher(store, FakeSource(streamFails = true))

        assertFalse(fetcher.download("https://example.test/model.onnx", manifest.files.single()))
        assertFalse(store.temporaryFor("model.onnx").exists())
    }

    @Test
    fun `the manifest is parsed when it is reachable and refused when it is not`() {
        val body = ByteArray(8)
        val doc = """{"version":"v1","files":[{"name":"model.onnx","bytes":8,"sha256":"${digestOf(body)}"}]}"""
        val store = KittenVoiceStore(root())

        assertEquals("v1", KittenFetcher(store, FakeSource(text = doc)).manifest("https://example.test/m.json")?.version)
        assertNull(KittenFetcher(store, FakeSource(textFails = true)).manifest("https://example.test/m.json"))
        assertNull(FakeSource(text = "not json").let { KittenFetcher(store, it).manifest("https://example.test/m.json") })
        assertNull(
            "a manifest naming a file outside the voice directory is not a plan",
            KittenFetcher(
                store,
                FakeSource(text = """{"version":"v1","files":[{"name":"../x","bytes":8,"sha256":"${digestOf(body)}"}]}"""),
            ).manifest("https://example.test/m.json"),
        )
    }

    @Test
    fun `a file already on the phone installs through the same checks, without a download`() {
        val body = ByteArray(2048) { 7 }
        val store = KittenVoiceStore(root())
        val manifest = manifestFor(body)
        val file = manifest.files.single()

        // This is the "copy the model across once" path: same size bound, same digest, same rename.
        assertTrue(store.install(file, ByteArrayInputStream(body)))
        assertTrue(store.state(manifest) is KittenInstall.Installed)

        val tampered = ByteArray(2048) { 8 }
        assertFalse(
            "a local file is verified exactly like a downloaded one",
            store.install(file, ByteArrayInputStream(tampered)),
        )
        assertTrue("the installed copy is untouched by the refusal", store.state(manifest) is KittenInstall.Installed)
    }
}
