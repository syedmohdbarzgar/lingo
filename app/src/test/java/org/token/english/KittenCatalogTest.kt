package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenCatalog
import org.token.english.core.audio.kitten.KittenManifest

/**
 * What the app is pointed at, and what it holds each download to.
 *
 * The owner hosts two archives on drive share pages, not a datacenter with a manifest, so the
 * identities live in the build. That makes these constants load-bearing: a typo in a digest fails
 * every download on every phone *after* the learner waited for 15–30 MB, so they are checked here
 * against the numbers `scripts/fetch_tts_models.sh` recorded when the archives were built.
 */
class KittenCatalogTest {

    private val expected = mapOf(
        "kitten-tts-2-pico-2026-12-06" to Triple(
            "kitten-tts-2-pico.zip",
            15_864_796L,
            "bfd86c5613fed4c8062dcd78f2793a5c674c827115f38c2764567a344a7eb5da",
        ),
        "kitten-tts-2-nano-2026-12-06" to Triple(
            "kitten-tts-2-nano.zip",
            31_141_905L,
            "e36a2b01e8ed708097a6b55b036f262b5218753006318c52ded5ec2379f71911",
        ),
    )

    @Test
    fun `both variants are https share pages with an identity to hold them to`() {
        assertEquals(2, KittenCatalog.DOWNLOADS.size)
        KittenCatalog.DOWNLOADS.forEach { download ->
            assertTrue(
                "a plain-http page would be refused by the transport anyway: ${download.pageUrl}",
                download.pageUrl.startsWith("https://"),
            )
            assertTrue("${download.label} needs exactly one archive", download.manifest.files.size == 1)
            assertTrue(download.label.isNotBlank())
        }
        assertTrue("pinned identities mean no manifest host is needed", KittenCatalog.isConfigured)
    }

    @Test
    fun `each variant is the archive that was built`() {
        KittenCatalog.DOWNLOADS.forEach { download ->
            val (name, bytes, sha) = expected.getValue(download.manifest.version)
            val file = download.manifest.files.single()
            assertEquals(download.manifest.version, name, file.name)
            assertEquals(download.manifest.version, bytes, file.bytes)
            assertEquals(download.manifest.version, sha, file.sha256)
        }
        assertEquals("both built archives are offered", expected.keys, KittenCatalog.DOWNLOADS.map { it.manifest.version }.toSet())
    }

    @Test
    fun `the two variants cannot be confused with each other`() {
        // `state()` decides which variant is installed by comparing the marker with the pinned digest,
        // so two variants sharing one would report the wrong model as installed.
        val files = KittenCatalog.DOWNLOADS.map { it.manifest.files.single() }
        assertEquals(2, files.map { it.sha256 }.toSet().size)
        assertEquals(2, files.map { it.name }.toSet().size)
        assertEquals(2, KittenCatalog.DOWNLOADS.map { it.pageUrl }.toSet().size)
        assertNotEquals(files[0].bytes, files[1].bytes)
    }

    @Test
    fun `every pinned identity survives the parser the downloader uses`() {
        KittenCatalog.DOWNLOADS.forEach { download ->
            val file = download.manifest.files.single()
            val reRead = KittenManifest.parse(
                """
                {"version":"${download.manifest.version}",
                 "files":[{"name":"${file.name}","bytes":${file.bytes},"sha256":"${file.sha256}"}]}
                """.trimIndent(),
            )
            assertEquals(download.manifest, reRead)
        }
    }

    @Test
    fun `a release build is not offered a voice it cannot use`() {
        // This is the bug the owner hit: the download worked, the card said the model was installed,
        // and no Kitten row existed among the engines. With no engine, a release build shows nothing.
        assertFalse(KittenCatalog.settingsEntryVisible(debugBuild = false))
        assertFalse(KittenCatalog.settingsEntryExperimental(debugBuild = false))
    }

    @Test
    fun `a debug build keeps the download, labelled experimental`() {
        assertTrue("the pipeline is only testable from the app itself", KittenCatalog.settingsEntryVisible(debugBuild = true))
        assertTrue("and must not pass for a working voice", KittenCatalog.settingsEntryExperimental(debugBuild = true))
    }

    @Test
    fun `the voice is not advertised as ready while no engine ships`() {
        assertFalse(KittenCatalog.ENGINE_AVAILABLE)
        assertFalse(KittenCatalog.isReady)
    }
}
