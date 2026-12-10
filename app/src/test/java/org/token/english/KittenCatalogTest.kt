package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenCatalog
import org.token.english.core.audio.kitten.KittenDownloadHost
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
    fun `every page is one the WebView is allowed to open`() {
        // The screen loads these addresses directly, and the host rule only guarded navigations
        // after the load. This pairs the catalog with that rule: an entry on another host is a
        // download screen that opens nothing, so it must fail here, not on a phone.
        KittenCatalog.DOWNLOADS.forEach { download ->
            assertTrue(
                "a page the WebView would refuse: ${download.pageUrl}",
                KittenDownloadHost.allows(download.pageUrl),
            )
        }
        assertFalse(
            "and the rule is not a rubber stamp",
            KittenDownloadHost.allows("https://example.com/voice.zip"),
        )
    }

    @Test
    fun `an installed digest names its variant, and an unknown one names nothing`() {
        val pico = KittenCatalog.DOWNLOADS.first()
        val nano = KittenCatalog.DOWNLOADS.last()

        assertEquals(pico, KittenCatalog.variantFor(pico.manifest.files.single().sha256))
        assertEquals(nano, KittenCatalog.variantFor(nano.manifest.files.single().sha256))
        assertNull(
            "a model from an older build is not guessed at",
            KittenCatalog.variantFor("0".repeat(64)),
        )
        assertNull("and no marker is no variant", KittenCatalog.variantFor(null))
        assertNull(KittenCatalog.variantFor("  "))
    }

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
    fun `the voice is advertised as ready now that an engine ships`() {
        // The engine landed (`OnnxKittenVoice` + the front end); whether it is *usable* is decided per
        // device and per install by `TtsEnginePlan`, which is why this only says the app has one.
        assertTrue(KittenCatalog.ENGINE_AVAILABLE)
        assertTrue("a page plus an engine is what makes the entry real", KittenCatalog.isReady)
    }
}
