package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.kitten.KittenLexicon
import org.token.english.core.audio.kitten.KittenPhonemizer

/**
 * The front end: what the learner's sentence turns into before the graph sees it.
 *
 * The strings in these cases are the archive's own dictionary values (`hello -> həlˈO`,
 * `there -> ðˈɛɹ`), so a change in how words are joined or punctuation attached is visible here
 * instead of being audible only on a phone.
 */
class KittenPhonemizerTest {

    private val lexicon = KittenLexicon(
        mapOf(
            "hello" to "həlˈO",
            "there" to "ðˈɛɹ",
            "world" to "wˈɜɹld",
            "teacher" to "tˈiːʧɚ",
            "well" to "wˈɛl",
            "known" to "nˈOn",
            "two" to "tˈuː",
            "four" to "fˈɔɹ",
        ),
    )

    private val vocab = mapOf(
        " " to 16, "." to 4, "," to 3, "!" to 5, "?" to 6,
        "h" to 1, "ə" to 2, "l" to 3, "ˈ" to 4, "O" to 5, "ð" to 6, "ɛ" to 7, "ɹ" to 8,
        "w" to 9, "ɜ" to 10, "d" to 11, "t" to 12, "i" to 13, "ː" to 14, "ʧ" to 15, "ɚ" to 17,
        "n" to 18, "u" to 19, "f" to 20, "ɔ" to 21, "z" to 22, "o" to 23, "r" to 24,
        // digits are spoken as words, so their letters must exist too
        "m" to 25, "e" to 26, "a" to 27, "b" to 28, "c" to 29, "g" to 30, "j" to 31, "k" to 32,
        "p" to 33, "q" to 34, "s" to 35, "v" to 36, "x" to 37, "y" to 38,
    )

    private fun phonemizer() = KittenPhonemizer(lexicon, vocab)

    @Test
    fun `words are joined by a space and punctuation hangs off the word before it`() {
        val spoken = phonemizer().phonemize("Hello there.")
        assertEquals("həlˈO ðˈɛɹ.", spoken.phonemes)
        assertEquals(listOf("hello", "there"), spoken.said)
        assertTrue(spoken.skipped.isEmpty())
    }

    @Test
    fun `a word the dictionary lacks is reported and the rest of the sentence still speaks`() {
        val spoken = phonemizer().phonemize("Hello zzz there")
        assertEquals("həlˈO ðˈɛɹ", spoken.phonemes)
        assertEquals(listOf("zzz"), spoken.skipped)
    }

    @Test
    fun `digits are read one by one as words`() {
        val spoken = phonemizer().phonemize("two 4")
        assertEquals("tˈuː fˈɔɹ", spoken.phonemes)
        assertEquals(listOf("two", "four"), spoken.said)
    }

    @Test
    fun `a possessive borrows its stem, and a compound is said part by part`() {
        assertEquals("tˈiːʧɚz", phonemizer().phonemize("teacher's").phonemes)
        assertEquals("wˈɛl nˈOn", phonemizer().phonemize("well-known").phonemes)
    }

    @Test
    fun `accents and typographic apostrophes fold before the lookup`() {
        assertEquals("cafe", KittenPhonemizer.normalize("Café"))
        assertEquals("soren", KittenPhonemizer.normalize("Søren"))
        assertEquals("it's", KittenPhonemizer.normalize("it’s"))
    }

    @Test
    fun `a mark with no alphabet row never reaches the graph`() {
        // '؛' is not in this alphabet; '?' is.
        val spoken = phonemizer().phonemize("Hello؛ there?")
        assertEquals("həlˈO ðˈɛɹ?", spoken.phonemes)
        assertTrue(spoken.dropped.contains('؛'))
    }

    @Test
    fun `a sentence longer than the model was trained on is cut into chunks`() {
        val long = List(80) { "hello" }.joinToString(" ")
        val chunks = phonemizer().chunks(long, max = 40)
        assertTrue("it must be split, not sent whole", chunks.size > 1)
        chunks.forEach { assertTrue("a chunk of ${it.length} phonemes is over the limit", it.length <= 40) }
        assertFalse(chunks.any { it.isBlank() })
    }

    @Test
    fun `the report names what a sentence leaves out, in one pass`() {
        // The same phonemisation answers both questions, so a screen cannot show one sentence's
        // missing words against another sentence's audio.
        val report = phonemizer().chunkReport("Hello zzz there zzz")
        assertEquals(listOf("həlˈO ðˈɛɹ"), report.chunks)
        assertEquals(listOf("zzz", "zzz"), report.skipped)
    }

    @Test
    fun `a long sentence keeps its report when it is cut into chunks`() {
        val long = List(40) { "hello" }.joinToString(" ") + " zzz"
        val report = phonemizer().chunkReport(long, max = 40)
        assertTrue(report.chunks.size > 1)
        assertEquals(listOf("zzz"), report.skipped)
    }

    @Test
    fun `nothing sayable yields no chunks instead of an empty utterance`() {
        assertTrue(phonemizer().chunks("zzz zzz").isEmpty())
        assertTrue(phonemizer().phonemize("").isEmpty)
    }
}
