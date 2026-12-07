package org.token.english

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenAudio

/**
 * Between the graph and the speaker: where a chunk starts and ends, and the file the app plays.
 * None of this fails loudly when it is wrong — it clicks, or it clips, or the file plays at half
 * speed — so it is checked as arithmetic.
 */
class KittenAudioTest {

    @Test
    fun `the first chunk keeps its onset and every later chunk drops the pause`() {
        // 100 samples over 5 frames: 20 samples a frame, 2 frames of lead and 2 of trail.
        val wave = FloatArray(100) { 0.5f }
        val durations = longArrayOf(2, 1, 2)
        val first = KittenAudio.trim(wave, durations, keepStart = true)
        assertEquals("only the trail is cut", 80, first.size)
        val later = KittenAudio.trim(wave, durations, keepStart = false)
        assertEquals("lead and trail are both cut", 60, later.size)
    }

    @Test
    fun `a chunk too short to trim is left whole`() {
        val wave = FloatArray(3) { 1f }
        val trimmed = KittenAudio.trim(wave, longArrayOf(1, 1), keepStart = false)
        assertEquals(3, trimmed.size)
    }

    @Test
    fun `both ends fade to silence so a chunk cannot click`() {
        val wave = FloatArray(2400) { 1f }
        val faded = KittenAudio.fade(wave)
        assertEquals(0f, faded.first(), 0f)
        assertEquals(0f, faded.last(), 0f)
        assertEquals("the middle is untouched", 1f, faded[1200], 0f)
    }

    @Test
    fun `writing clips out of range samples instead of wrapping them`() {
        val clipped = KittenAudio.clip(floatArrayOf(-2f, 0.5f, 3f))
        assertArrayEquals(floatArrayOf(-1f, 0.5f, 1f), clipped, 0f)
    }

    @Test
    fun `the wav file is mono 16-bit pcm at the model's rate`() {
        val bytes = KittenAudio.wavBytes(floatArrayOf(0f, 0.5f, -0.5f), 24_000)
        val header = String(bytes.copyOfRange(0, 4), Charsets.US_ASCII)
        assertEquals("RIFF", header)
        assertEquals("WAVE", String(bytes.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals("fmt ", String(bytes.copyOfRange(12, 16), Charsets.US_ASCII))
        assertEquals(44 + 3 * 2, bytes.size)
        fun le32(at: Int): Int = (bytes[at].toInt() and 0xFF) or
            ((bytes[at + 1].toInt() and 0xFF) shl 8) or
            ((bytes[at + 2].toInt() and 0xFF) shl 16) or
            ((bytes[at + 3].toInt() and 0xFF) shl 24)
        fun le16(at: Int): Int = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)
        assertEquals(1, le16(20))
        assertEquals(1, le16(22))
        assertEquals(24_000, le32(24))
        assertEquals(2, le16(32))
        assertEquals(16, le16(34))
        assertEquals(6, le32(40))
        assertEquals(0, le16(44))
        // 0.5 * 32767 rounds to 16384; -0.5 * 32767 rounds back to -16383.
        assertEquals(16_384, le16(46))
        // Signed 16-bit: the two bytes of -16383 read as 49153 unsigned.
        assertEquals(-16_383, le16(48).toShort().toInt())
    }

    @Test
    fun `the gap between chunks is the reference's 150 milliseconds`() {
        assertEquals(3600, KittenAudio.gap(24_000).size)
        assertTrue(KittenAudio.gap(24_000).all { it == 0f })
    }
}
