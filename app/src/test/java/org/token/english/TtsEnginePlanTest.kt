package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.DeviceFacts
import org.token.english.core.audio.TtsAvailability
import org.token.english.core.audio.TtsBlocker
import org.token.english.core.audio.TtsEngineKind
import org.token.english.core.audio.TtsEnginePlan

/**
 * The order the app offers its engines in, pinned without a device.
 *
 * The order is the owner's rule: the engine the phone already has wins; if it is not usable, the
 * better downloaded model is offered where the hardware can carry it; what is left over gets the
 * small one. Every case below is a phone a real learner has: a current 64-bit device, a mid-range
 * Android 9, a 32-bit Android 12, and one too old for anything.
 */
class TtsEnginePlanTest {

    private fun modernAndroid12(
        googleInstalled: Boolean = true,
        googleEnabled: Boolean = true,
        armV82: Boolean = true,
        ramMb: Int = 6144,
    ) = DeviceFacts(
        sdkInt = 31,
        abis = listOf("arm64-v8a", "armeabi-v7a"),
        ramMb = ramMb,
        armV82 = armV82,
        googleTtsInstalled = googleInstalled,
        googleTtsEnabled = googleEnabled,
    )

    @Test
    fun `a current phone speaks with Google and keeps the other two as downloads`() {
        val plan = TtsEnginePlan.of(modernAndroid12())

        assertEquals(TtsAvailability.READY, plan.option(TtsEngineKind.GOOGLE).availability)
        assertEquals(TtsAvailability.DOWNLOADABLE, plan.option(TtsEngineKind.PHONON).availability)
        assertEquals(TtsAvailability.DOWNLOADABLE, plan.option(TtsEngineKind.KITTEN).availability)
        assertEquals("the engine already on the phone wins", TtsEngineKind.GOOGLE, plan.recommended?.kind)
        assertTrue("and it is the only one that can be selected", plan.option(TtsEngineKind.GOOGLE).selectable)
        assertFalse(plan.option(TtsEngineKind.PHONON).selectable)
    }

    @Test
    fun `an Android 8 phone with Google TTS is still a Google phone`() {
        val plan = TtsEnginePlan.of(modernAndroid12().copy(sdkInt = 26, armV82 = false))

        assertEquals(TtsAvailability.READY, plan.option(TtsEngineKind.GOOGLE).availability)
        assertEquals("no ARMv8.2 means no Phonon", TtsAvailability.INCOMPATIBLE, plan.option(TtsEngineKind.PHONON).availability)
        assertEquals(
            listOf(TtsBlocker.ARM_V82_REQUIRED),
            plan.option(TtsEngineKind.PHONON).blockers,
        )
        assertEquals(
            "Kitten needs Android 12, so a 26 phone cannot even download it",
            TtsAvailability.INCOMPATIBLE,
            plan.option(TtsEngineKind.KITTEN).availability,
        )
    }

    @Test
    fun `without a usable Google engine the phone falls back to Phonon`() {
        val disabled = TtsEnginePlan.of(modernAndroid12(googleEnabled = false))
        assertEquals(TtsAvailability.INCOMPATIBLE, disabled.option(TtsEngineKind.GOOGLE).availability)
        assertEquals(listOf(TtsBlocker.ENGINE_DISABLED), disabled.option(TtsEngineKind.GOOGLE).blockers)
        assertEquals(TtsEngineKind.PHONON, disabled.recommended?.kind)

        val missing = TtsEnginePlan.of(modernAndroid12(googleInstalled = false))
        assertEquals(listOf(TtsBlocker.ENGINE_NOT_INSTALLED), missing.option(TtsEngineKind.GOOGLE).blockers)
        assertEquals(TtsEngineKind.PHONON, missing.recommended?.kind)
    }

    @Test
    fun `a 32-bit phone cannot run Google's engine whatever the Android version`() {
        val plan = TtsEnginePlan.of(
            modernAndroid12().copy(abis = listOf("armeabi-v7a")),
        )

        assertEquals(TtsAvailability.INCOMPATIBLE, plan.option(TtsEngineKind.GOOGLE).availability)
        assertEquals(listOf(TtsBlocker.ARM64_REQUIRED), plan.option(TtsEngineKind.GOOGLE).blockers)
        assertEquals("Phonon is offered instead", TtsEngineKind.PHONON, plan.recommended?.kind)
    }

    @Test
    fun `a large enough phone fails Phonon on RAM alone, at the boundary`() {
        val enough = TtsEnginePlan.of(modernAndroid12(googleInstalled = false, ramMb = 2048))
        assertEquals(TtsAvailability.DOWNLOADABLE, enough.option(TtsEngineKind.PHONON).availability)

        val oneMbShort = TtsEnginePlan.of(modernAndroid12(googleInstalled = false, ramMb = 2047))
        assertEquals(TtsAvailability.INCOMPATIBLE, oneMbShort.option(TtsEngineKind.PHONON).availability)
        assertEquals(listOf(TtsBlocker.RAM_TOO_LOW), oneMbShort.option(TtsEngineKind.PHONON).blockers)
        assertEquals("what is left is the small model", TtsEngineKind.KITTEN, oneMbShort.recommended?.kind)
    }

    @Test
    fun `a phone with no engine and no supported model has no voice at all`() {
        // A Huawei on Android 10: no Google engine, 1.5 GB of RAM, no ARMv8.2. Every row is refused,
        // and the screen has to say so in one sentence instead of leaving three reasons to add up.
        val huawei = DeviceFacts(
            sdkInt = 29,
            abis = listOf("arm64-v8a", "armeabi-v7a"),
            ramMb = 1500,
            armV82 = false,
            googleTtsInstalled = false,
            googleTtsEnabled = false,
        )
        val plan = TtsEnginePlan.of(huawei)

        assertTrue(plan.options.none { it.playable })
        assertFalse("no voice today", plan.speaksToday)
        assertFalse(
            "and no download would give it one: the only model with a runtime needs Android 12",
            plan.speaksAfterDownload,
        )
        assertTrue("so the screen must say the phone has no voice", plan.hasNoPath)
    }

    @Test
    fun `the same phone on Android 12 has a voice after one download`() {
        val huaweiNewer = DeviceFacts(
            sdkInt = 31,
            abis = listOf("arm64-v8a"),
            ramMb = 1500,
            armV82 = false,
            googleTtsInstalled = false,
            googleTtsEnabled = false,
        )
        val plan = TtsEnginePlan.of(huaweiNewer)

        assertFalse("nothing speaks until the model is here", plan.speaksToday)
        assertTrue("but a download would be a voice", plan.speaksAfterDownload)
        assertFalse(plan.hasNoPath)
    }

    @Test
    fun `a phone that already speaks needs no path out`() {
        val plan = TtsEnginePlan.of(modernAndroid12())
        assertTrue(plan.speaksToday)
        assertFalse(plan.hasNoPath)
    }

    @Test
    fun `a phone too old for everything is offered nothing`() {
        val plan = TtsEnginePlan.of(
            DeviceFacts(
                sdkInt = 24,
                abis = listOf("armeabi-v7a"),
                ramMb = 1024,
                armV82 = false,
                googleTtsInstalled = false,
                googleTtsEnabled = false,
            ),
        )

        assertNull(plan.recommended)
        assertTrue(plan.options.all { it.availability == TtsAvailability.INCOMPATIBLE })
        assertTrue("and no download is offered either", plan.hasNoPath)
        assertEquals(
            "every reason is named, not just the first",
            listOf(TtsBlocker.ANDROID_TOO_OLD, TtsBlocker.ARM64_REQUIRED, TtsBlocker.ENGINE_NOT_INSTALLED),
            plan.option(TtsEngineKind.GOOGLE).blockers,
        )
    }

    @Test
    fun `a downloaded model is a voice only once it is on disk`() {
        // The bug this pins: the row offered a download, the model installed, and no engine existed to
        // pick because the plan had no idea the file was there.
        val downloading = TtsEnginePlan.of(modernAndroid12(), kittenInstalled = false)
        assertEquals(
            TtsAvailability.DOWNLOADABLE,
            downloading.option(TtsEngineKind.KITTEN).availability,
        )
        assertFalse(downloading.option(TtsEngineKind.KITTEN).playable)

        val installed = TtsEnginePlan.of(modernAndroid12(), kittenInstalled = true)
        assertEquals(TtsAvailability.READY, installed.option(TtsEngineKind.KITTEN).availability)
        assertTrue("a model that is here can be chosen", installed.option(TtsEngineKind.KITTEN).selectable)
        assertTrue(installed.option(TtsEngineKind.KITTEN).playable)
        assertTrue("and it carries no reason against it", installed.option(TtsEngineKind.KITTEN).blockers.isEmpty())
    }

    @Test
    fun `an installed model does not make an unsupported phone speak`() {
        val plan = TtsEnginePlan.of(modernAndroid12().copy(sdkInt = 30), kittenInstalled = true)
        assertEquals(
            TtsAvailability.INCOMPATIBLE,
            plan.option(TtsEngineKind.KITTEN).availability,
        )
        assertFalse(plan.option(TtsEngineKind.KITTEN).playable)
        assertEquals(
            listOf(TtsBlocker.ANDROID_TOO_OLD),
            plan.option(TtsEngineKind.KITTEN).blockers,
        )
    }

    @Test
    fun `the downloaded voice is a choice with no package name of its own`() {
        assertEquals(
            1,
            TtsEnginePlan.of(modernAndroid12(), kittenInstalled = false).options.count {
                it.kind == TtsEngineKind.KITTEN
            },
        )
        assertTrue(TtsEnginePlan.KITTEN_PACKAGE.isNotBlank())
    }

    @Test
    fun `a ready engine carries no blockers`() {
        val plan = TtsEnginePlan.of(modernAndroid12())
        assertTrue(plan.option(TtsEngineKind.GOOGLE).blockers.isEmpty())
        assertEquals("one recommendation, never two", 1, plan.options.count { it.recommended })
    }
}
