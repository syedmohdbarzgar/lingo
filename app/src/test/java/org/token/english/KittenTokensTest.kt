package org.token.english

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.token.english.core.audio.kitten.KittenTokens

/**
 * The graph accepts almost any id sequence, so a wrong recipe here does not fail — it speaks. That is
 * why the recipe is pinned against the reference implementation rather than against the graph's
 * willingness to run.
 */
class KittenTokensTest {

    private val vocab = mapOf("a" to 12, "b" to 13, " " to 16, "," to 3)

    @Test
    fun `a chunk is the start token, the phonemes, the end token and a closing start`() {
        assertArrayEquals(
            longArrayOf(0, 12, 13, 10, 0),
            KittenTokens.of("ab", vocab),
        )
    }

    @Test
    fun `symbols the alphabet lacks are dropped, and a bare bracket becomes a comma`() {
        assertArrayEquals(longArrayOf(0, 12, 3, 13, 10, 0), KittenTokens.of("a(bZ", vocab))
    }

    @Test
    fun `an empty string still yields the control tokens`() {
        assertArrayEquals(longArrayOf(0, 10, 0), KittenTokens.of("", vocab))
    }

    @Test
    fun `the style row is the token count, clamped to the pack`() {
        assertEquals(4, KittenTokens.styleIndex(tokenCount = 5, rows = 510))
        assertEquals(0, KittenTokens.styleIndex(tokenCount = 1, rows = 510))
        assertEquals(509, KittenTokens.styleIndex(tokenCount = 900, rows = 510))
    }
}
