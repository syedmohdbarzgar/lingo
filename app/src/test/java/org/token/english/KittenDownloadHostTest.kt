package org.token.english

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenDownloadHost

/**
 * The download page is third-party JavaScript with its own cookie, so what it may navigate to is a
 * decision, not a default. These cases are the rules the screen relies on.
 */
class KittenDownloadHostTest {

    @Test
    fun `the drive page and its files are allowed`() {
        assertTrue(KittenDownloadHost.allows("https://my.files.ir/drive/s/abc"))
        assertTrue(KittenDownloadHost.allows("https://my.files.ir"))
        assertTrue(KittenDownloadHost.allows("https://cdn.my.files.ir/f.dll?download=1"))
    }

    @Test
    fun `a lookalike host is not the host`() {
        assertFalse(KittenDownloadHost.allows("https://my.files.ir.evil.example/drive"))
        assertFalse(KittenDownloadHost.allows("https://notmy.files.ir/drive"))
        assertFalse(KittenDownloadHost.allows("https://my.files.ir@evil.example/drive"))
    }

    @Test
    fun `plain http is refused even on the allowed host`() {
        // The SHA-256 pin protects the file; nothing protects the page that picks it.
        assertFalse(KittenDownloadHost.allows("http://my.files.ir/drive/s/abc"))
    }

    @Test
    fun `other schemes and empty targets are refused`() {
        assertFalse(KittenDownloadHost.allows("blob:https://my.files.ir/abc"))
        assertFalse(KittenDownloadHost.allows("javascript:alert(1)"))
        assertFalse(KittenDownloadHost.allows("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(KittenDownloadHost.allows(""))
        assertFalse(KittenDownloadHost.allows(null))
    }

    @Test
    fun `a port and a fragment do not change the host`() {
        assertTrue(KittenDownloadHost.allows("https://my.files.ir:443/drive/s/abc#start"))
        assertFalse(KittenDownloadHost.allows("https://my.files.ir.evil.example:443/"))
    }
}
