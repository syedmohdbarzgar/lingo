package org.token.english.core.audio.kitten

import org.json.JSONObject
import java.io.File

/**
 * The English word -> phonemes dictionary shipped inside the model archive
 * (`g2p-cmu_misaki_us.json`, 124,915 words).
 *
 * It is the second stage of the reference front end and the only one the app can run: the first is
 * misaki's own lexicon, which is not in the archive, and the third is a character-level BART whose
 * weights the app does not ship a runtime for. So a word this lexicon knows is spoken exactly as the
 * model was trained to hear it, and a word it does not know is **reported**, not mangled into letters.
 *
 * The two rules beyond a plain lookup are the reference's own: a possessive borrows its stem's ending,
 * and a hyphenated compound is said part by part.
 */
class KittenLexicon(private val words: Map<String, String>) {

    val size: Int get() = words.size

    /**
     * The phonemes for one spelled word, or null when the dictionary has never seen it.
     *
     * [word] is expected already lowercased and stripped of punctuation by [KittenPhonemizer]; the
     * hyphen rule lives here so both callers agree.
     */
    fun phonemes(word: String): String? {
        if (word.isEmpty()) return null
        if ('-' in word) {
            val parts = word.split('-').filter { it.isNotEmpty() }
            if (parts.size > 1) {
                val said = parts.map { phonemes(it) }
                return if (said.any { it == null }) null else said.joinToString(" ")
            }
        }
        exact(word)?.let { return it }
        // "teacher's": the dictionary has "teacher", and the ending follows the stem's last phoneme.
        if (word.endsWith("'s")) {
            val stem = exact(word.dropLast(2)) ?: return null
            return stem + possessiveEnding(stem)
        }
        return null
    }

    private fun exact(word: String): String? = words[word.lowercase()]

    private fun possessiveEnding(stem: String): String {
        val last = stem.lastOrNull() ?: return "z"
        return when (last) {
            in "ptkfθ" -> "s"
            in "szʃʒʧʤ" -> "ᵻz"
            else -> "z"
        }
    }

    companion object {
        /** Parses the bundled dictionary; null when the file is missing or is not an object of strings. */
        fun fromFile(file: File): KittenLexicon? {
            if (!file.isFile) return null
            return try {
                parse(file.readText())
            } catch (broken: Exception) {
                null
            }
        }

        fun parse(json: String): KittenLexicon? {
            val object0 = try {
                JSONObject(json)
            } catch (broken: Exception) {
                return null
            }
            val words = HashMap<String, String>(object0.length() * 2)
            for (key in object0.keys()) {
                val value = object0.optString(key)
                if (value.isNotEmpty()) words[key] = value
            }
            return words.takeIf { it.isNotEmpty() }?.let { KittenLexicon(it) }
        }
    }
}
