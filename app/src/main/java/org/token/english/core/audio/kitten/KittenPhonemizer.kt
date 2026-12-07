package org.token.english.core.audio.kitten

import java.text.Normalizer

/**
 * English text -> the phoneme string the model speaks.
 *
 * Written from the reference front end, not from taste:
 *  - the text is NFKD-folded (`café` -> `cafe`, the typographic apostrophe -> `'`), digits are read
 *    one by one as words (`2024` -> `two zero two four`), and only letters reach the dictionary;
 *  - a word is looked up in the archive's CMU lexicon; a word it does not know is **counted and
 *    skipped** rather than spelled out letter by letter, because `kˈeɪ`-`viː`-... is not a voice
 *    anyone understands, and the caller can tell the learner which words were not said;
 *  - punctuation the model's alphabet has a row for is kept and attached to the word before it, which
 *    is what gives the model its pauses; anything else is dropped;
 *  - symbols outside the alphabet are filtered out, exactly as the reference does, so the graph never
 *    receives an id it does not have.
 *
 * Everything here is pure: the voice, the archive and the runtime are somebody else's problem.
 */
class KittenPhonemizer(
    private val lexicon: KittenLexicon,
    private val vocab: Map<String, Int>,
) {

    data class Spoken(
        /** What the graph is asked to say, punctuation included. */
        val phonemes: String,
        /** Words that were said, in order — useful to a screen that wants to show the transcript. */
        val said: List<String>,
        /** Words nothing could pronounce; never silently dropped from the report. */
        val skipped: List<String>,
        /** Phoneme symbols the alphabet has no row for; usually empty for English. */
        val dropped: List<Char>,
    ) {
        val isEmpty: Boolean get() = phonemes.isEmpty()
    }

    fun phonemize(text: String): Spoken {
        val said = ArrayList<String>()
        val skipped = ArrayList<String>()
        // Marks with no alphabet row are dropped on sight; the report keeps them visible.
        val droppedMarks = ArrayList<Char>()
        val out = StringBuilder()
        var spaceBeforeNextWord = false

        fun appendWord(phonemes: String) {
            if (phonemes.isEmpty()) return
            if (out.isNotEmpty() && spaceBeforeNextWord) out.append(' ')
            out.append(phonemes)
            spaceBeforeNextWord = true
        }

        fun appendPunctuation(symbol: Char) {
            // A mark with nothing to lean on is silence, not a sentence.
            if (out.isEmpty()) return
            out.append(symbol)
            spaceBeforeNextWord = true
        }

        for (piece in PIECES.findAll(normalize(text))) {
            val digits = piece.groupValues[1]
            val letters = piece.groupValues[2]
            val other = piece.groupValues[3]
            when {
                digits.isNotEmpty() -> {
                    for (digit in digits) {
                        val word = DIGIT_WORDS[digit.digitToInt()]
                        val phonemes = lexicon.phonemes(word)
                        if (phonemes == null) skipped += word else {
                            appendWord(phonemes)
                            said += word
                        }
                    }
                }
                letters.isNotEmpty() -> {
                    val word = letters.trim('\'', '-', '.')
                    if (word.isEmpty()) continue
                    val phonemes = lexicon.phonemes(word)
                    if (phonemes == null) {
                        skipped += word
                    } else {
                        appendWord(phonemes)
                        said += word
                    }
                }
                else -> {
                    val symbol = other.firstOrNull() ?: continue
                    if (symbol.isWhitespace()) continue
                    if (symbol.toString() in vocab) {
                        appendPunctuation(symbol)
                    } else {
                        droppedMarks += symbol
                    }
                }
            }
        }

        val raw = out.toString()
        // `String.filter` returns a String, so the symbols are collected as characters first.
        val dropped = (droppedMarks + raw.toList().filter { it.toString() !in vocab }).distinct()
        val filtered = if (dropped.isEmpty()) raw else raw.filter { it.toString() in vocab }
        return Spoken(filtered, said, skipped, dropped)
    }

    /**
     * Cuts a long text into pieces the model can take.
     *
     * Its training lists were ≤ [KittenTokens.MAX_PHONEMES] phonemes, and a longer chunk is outside
     * anything it was trained on: split at a sentence end when there is one, otherwise at a space.
     */
    fun chunks(text: String, max: Int = KittenTokens.MAX_PHONEMES): List<String> =
        chunkReport(text, max).chunks

    /**
     * The chunks **and** the words that will be missing from them.
     *
     * One pass, because both answers come from the same phonemisation: a caller that asked twice would
     * risk reporting one sentence's missing words against another's audio.
     */
    fun chunkReport(text: String, max: Int = KittenTokens.MAX_PHONEMES): ChunkReport {
        val spoken = phonemize(text)
        var remaining = spoken.phonemes
        if (remaining.isEmpty()) return ChunkReport(emptyList(), spoken.skipped)
        val chunks = ArrayList<String>()
        while (remaining.length > max) {
            val sentence = remaining.lastIndexOf(". ", startIndex = max).takeIf { it > 0 }
            val cut = sentence ?: remaining.lastIndexOf(' ', startIndex = max).takeIf { it > 0 } ?: max
            chunks += remaining.substring(0, cut + 1).trim()
            remaining = remaining.substring(cut + 1).trim()
        }
        if (remaining.isNotEmpty()) chunks += remaining
        return ChunkReport(chunks.filter { it.isNotEmpty() }, spoken.skipped)
    }

    /** What one sentence produced: the pieces the model is asked to say, and what it cannot say. */
    data class ChunkReport(val chunks: List<String>, val skipped: List<String>)

    companion object {
        private const val DIGIT_WORDS_SOURCE = "zero one two three four five six seven eight nine"
        val DIGIT_WORDS: List<String> = DIGIT_WORDS_SOURCE.split(' ')

        // "don't" and "well-known" arrive as one word. A full stop is deliberately **not** part of
        // the word: it is a mark the model pauses on, so it must survive as its own piece.
        private val PIECES = Regex("""(\d+)|([a-z][a-z'’\-]*)|(.)""")

        /**
         * The typographic characters NFKD leaves alone. Without this, `Søren` reaches the dictionary
         * as `s` and `ren` — the reference's own note, and its own table.
         */
        private val TRANSLIT = mapOf(
            'ø' to 'o', 'Ø' to 'O', 'ß' to "ss", 'æ' to "ae", 'Æ' to "AE",
            'œ' to "oe", 'Œ' to "OE", 'ł' to 'l', 'Ł' to 'L', 'đ' to 'd', 'Đ' to 'D',
            '’' to '\'',
        )

        fun normalize(text: String): String {
            val folded = StringBuilder(text.length)
            for (character in text) {
                val replaced = TRANSLIT[character]
                when (replaced) {
                    null -> folded.append(character)
                    is Char -> folded.append(replaced)
                    is String -> folded.append(replaced)
                }
            }
            val decomposed = Normalizer.normalize(folded, Normalizer.Form.NFKD)
            val stripped = StringBuilder(decomposed.length)
            for (character in decomposed) {
                // NFKD just separated the accents; the base letter stays, the mark does not.
                if (Character.getType(character) != Character.NON_SPACING_MARK.toInt()) {
                    stripped.append(character)
                }
            }
            return stripped.toString().lowercase()
        }
    }
}
