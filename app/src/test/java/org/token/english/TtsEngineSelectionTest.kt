package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.TtsEngine
import org.token.english.core.audio.TtsEngines

/**
 * Which engine a stored package name means, on the host JVM.
 *
 * The list itself comes from `PackageManager` and is a device fact; the *rule* is the app's, and it
 * has two rules a bug would hide in: `null` is the device default (not "the first engine"), and an
 * engine the learner uninstalled degrades to that default instead of to a package that cannot bind.
 */
class TtsEngineSelectionTest {

    private val google = TtsEngine("com.google.android.tts", "Google")
    private val vendor = TtsEngine("com.vendor.tts", "Vendor voice")
    private val installed = listOf(google, vendor)

    @Test
    fun `the device default is no engine, not the first one listed`() {
        assertNull(TtsEngines.selection(stored = null, installed = installed))
        assertFalse(TtsEngines.isMissing(stored = null, installed = installed))
        assertFalse("a blank record is not a missing engine", TtsEngines.isMissing(stored = "", installed = installed))
    }

    @Test
    fun `a stored engine that is installed is the selection`() {
        assertEquals(vendor, TtsEngines.selection(stored = "com.vendor.tts", installed = installed))
        assertFalse(TtsEngines.isMissing(stored = "com.vendor.tts", installed = installed))
    }

    @Test
    fun `an empty record and the device's own default are one choice, not two`() {
        // The inconsistency this pins: with nothing stored and Android's default being Google, the
        // row said "select" while the Google chip read unselected — and tapping stored the package
        // name, so one choice suddenly had two spellings on disk.
        assertEquals(google.packageName, TtsEngines.effective(stored = null, deviceDefault = google.packageName))
        assertEquals(
            "tapping the default engine stores nothing",
            null,
            TtsEngines.storedChoice(tapped = google.packageName, deviceDefault = google.packageName),
        )
        assertEquals(
            "any other engine is written down",
            vendor.packageName,
            TtsEngines.storedChoice(tapped = vendor.packageName, deviceDefault = google.packageName),
        )
        assertEquals(
            "and a stored choice still wins over the default",
            vendor.packageName,
            TtsEngines.effective(stored = vendor.packageName, deviceDefault = google.packageName),
        )
        assertNull("clearing the record asks for the default again", TtsEngines.storedChoice(tapped = null, deviceDefault = google.packageName))
        assertNull(
            "a platform that does not name its default leaves effective unknown",
            TtsEngines.effective(stored = null, deviceDefault = null),
        )
    }

    @Test
    fun `the downloaded voice is never reported as a missing engine`() {
        // It is not a package, so "not installed" would send the learner to a store for a file they
        // delete from inside the app; the voice reports its own availability instead.
        assertFalse(
            TtsEngines.isMissing(
                stored = org.token.english.core.audio.TtsEnginePlan.KITTEN_PACKAGE,
                installed = installed,
            ),
        )
        assertFalse(
            TtsEngines.isMissing(
                stored = org.token.english.core.audio.TtsEnginePlan.KITTEN_PACKAGE,
                installed = emptyList(),
            ),
        )
    }

    @Test
    fun `an engine that is no longer installed falls back to the device default`() {
        assertNull(
            "a package that cannot bind must not be handed to TextToSpeech",
            TtsEngines.selection(stored = "com.removed.tts", installed = installed),
        )
        assertTrue(
            "and the screen has to say so rather than showing another engine as chosen",
            TtsEngines.isMissing(stored = "com.removed.tts", installed = installed),
        )
        assertTrue(
            "a phone with no engines at all still degrades instead of crashing",
            TtsEngines.isMissing(stored = "com.vendor.tts", installed = emptyList()),
        )
    }
}
