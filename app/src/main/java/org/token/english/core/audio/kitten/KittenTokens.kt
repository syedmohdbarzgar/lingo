package org.token.english.core.audio.kitten

/**
 * What the graph is fed: the training recipe, not an invention.
 *
 * Kitten TTS 2 was trained on `[0] + phoneme ids + [10, 0]` (start token, end token, then a closing
 * pad), and both of the model's runtimes — ONNX and PyTorch — are invoked with exactly that shape.
 * A different order still produces audio; it just produces the wrong audio, so the recipe lives here
 * where a test can hold it.
 */
object KittenTokens {

    /** The token a chunk starts on. */
    const val START_TOKEN = 0

    /** The token that ends the phonemes; its own frames are cut from the audio. */
    const val END_TOKEN = 10

    /** The longest phoneme string the model was trained on (its training lists' p90). */
    const val MAX_PHONEMES = 350

    /**
     * Phonemes -> ids, bracketed by the start and end tokens.
     *
     * A symbol the vocab lacks is dropped rather than mapped to a random row — the same rule the
     * text front end applies — and a bare `(`/`)` becomes a comma, which is what the model's own
     * converter does with them.
     */
    fun of(phonemes: String, vocab: Map<String, Int>): LongArray {
        val ids = ArrayList<Long>(phonemes.length + 3)
        for (symbol in phonemes) {
            val id = vocab[symbol.toString()]
                ?: if (symbol == '(' || symbol == ')') vocab[","] else null
            if (id != null) ids += id.toLong()
        }
        val tokens = LongArray(ids.size + 3)
        tokens[0] = START_TOKEN.toLong()
        ids.forEachIndexed { index, id -> tokens[index + 1] = id }
        tokens[ids.size + 1] = END_TOKEN.toLong()
        tokens[ids.size + 2] = START_TOKEN.toLong()
        return tokens
    }

    /**
     * Which style row a chunk of [tokenCount] tokens uses.
     *
     * The pack holds one 256-wide vector per input length; a longer chunk than the pack covers takes
     * its last row, because speaking with a slightly stale style beats refusing to speak.
     */
    fun styleIndex(tokenCount: Int, rows: Int): Int {
        require(rows > 0) { "a voice pack cannot be empty" }
        return (tokenCount - 1).coerceIn(0, rows - 1)
    }
}
