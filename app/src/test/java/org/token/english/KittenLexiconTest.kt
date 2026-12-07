package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.token.english.core.audio.kitten.KittenLexicon

/** The lookup the front end leans on: exact, possessive, compound — and an honest null. */
class KittenLexiconTest {

    private val lexicon = KittenLexicon(
        mapOf(
            "hello" to "həlˈO",
            "cat" to "kˈæt",
            "bus" to "bˈʌs",
            "teacher" to "tˈiːʧɚ",
            "well" to "wˈɛl",
            "known" to "nˈOn",
        ),
    )

    @Test
    fun `a known word is returned as the dictionary wrote it`() {
        assertEquals("həlˈO", lexicon.phonemes("hello"))
        assertEquals("the lookup is case-folded", "kˈæt", lexicon.phonemes("CAT"))
    }

    @Test
    fun `a possessive takes the ending its stem's last phoneme needs`() {
        assertEquals("tˈiːʧɚz", lexicon.phonemes("teacher's"))
        assertEquals("a voiceless stem ends in s", "kˈæts", lexicon.phonemes("cat's"))
        assertEquals("a sibilant stem gets the syllabic ending", "bˈʌsᵻz", lexicon.phonemes("bus's"))
    }

    @Test
    fun `a compound is said part by part, and fails as a whole when a part is unknown`() {
        assertEquals("wˈɛl nˈOn", lexicon.phonemes("well-known"))
        assertNull(lexicon.phonemes("well-zzz"))
    }

    @Test
    fun `an unknown word is null, never a letter-by-letter guess`() {
        assertNull(lexicon.phonemes("zzz"))
        assertNull(lexicon.phonemes(""))
    }

    @Test
    fun `a broken document yields no lexicon`() {
        assertNull(KittenLexicon.parse("{"))
        assertNull(KittenLexicon.parse("{}"))
    }
}
