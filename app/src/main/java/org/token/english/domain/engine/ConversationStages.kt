package org.token.english.domain.engine

import org.token.english.domain.model.AnswerChecker

/**
 * The three rungs of a conversation turn, in order: say the model back, choose the
 * right reply, then write your own sentence that uses the turn's required words.
 *
 * Pure Kotlin: no Android, no recogniser, no microphone. The last rung is a typed
 * sentence graded on words the device can check itself, so it works on any phone
 * even when the speech model is missing.
 */
enum class ConversationStage {
    /** Rung 1: repeat the authored reply (spoken or typed). */
    REPEAT,
    /** Rung 2: pick the right reply from four options. */
    CHOOSE,
    /** Rung 3: write a short sentence that uses the required words. */
    PRODUCE,
}

/** What the free-sentence rung found in the learner's text. */
data class FreeSentenceCheck(
    val wordCount: Int,
    val minWords: Int,
    /** Authored required words the sentence does not contain yet. */
    val missingWords: List<String>,
) {
    val wordsMet: Boolean get() = wordCount >= minWords
    val met: Boolean get() = wordCount > 0 && wordsMet && missingWords.isEmpty()
}

object ConversationStages {

    /** Shortest free sentence that is still a sentence rather than a single word. */
    const val MIN_FREE_SENTENCE_WORDS = 3

    /**
     * Words that carry no meaning of their own for a required-word cue: pronouns,
     * auxiliaries, articles, prepositions, courtesies. Kept small on purpose — a
     * content word the model uses should normally be one of the required words.
     */
    private val STOP_WORDS = setOf(
        "a", "an", "the", "and", "or", "but", "to", "of", "in", "on", "at", "for",
        "with", "by", "from", "as", "is", "am", "are", "was", "were", "be", "been",
        "being", "do", "does", "did", "have", "has", "had", "will", "would", "can",
        "could", "should", "must", "may", "might", "shall", "i", "me", "my", "you",
        "your", "he", "him", "his", "she", "her", "it", "its", "we", "us", "our",
        "they", "them", "their", "this", "that", "these", "those", "there", "here",
        "yes", "no", "not", "so", "very", "too", "just", "please", "thanks", "thank",
        "okay", "ok", "well", "um", "uh", "what", "who", "where", "when", "why", "how",
    )

    /** Wrong replies used when a lesson has too few other turns to draw from. */
    private val FALLBACK_DISTRACTORS = listOf(
        "I don't know.",
        "Maybe next week.",
        "Thank you very much.",
        "See you later.",
        "That sounds difficult.",
    )

    /** Normalised, contraction-expanded, dialect-folded words of [text]. */
    fun words(text: String): List<String> =
        AnswerChecker.expandContractions(AnswerChecker.normalize(text))
            .split(' ')
            .filter { it.isNotEmpty() }
            .map(AnswerChecker::unifyDialect)

    /**
     * One or two content words the turn's own reply uses, in the order the reply
     * says them. Short replies fall back to their only meaningful word; an empty
     * answer has none.
     */
    fun requiredWords(answer: String): List<String> {
        val tokens = words(answer).distinct()
        val content = tokens.filter { it !in STOP_WORDS && it.length >= 3 }
        val pool = content.ifEmpty { tokens.filter { it !in STOP_WORDS }.ifEmpty { tokens } }
        if (pool.isEmpty()) return emptyList()
        val widest = pool.sortedByDescending { it.length }.take(2).toSet()
        return pool.filter { it in widest }.take(2)
    }

    /** A free sentence must reach this many words: at least three, and more than its cues. */
    fun minWords(required: List<String>): Int =
        maxOf(MIN_FREE_SENTENCE_WORDS, required.size + 1)

    /** Checks the free sentence: every required word present and the word floor reached. */
    fun checkFreeSentence(
        answer: String,
        required: List<String>,
        minWords: Int = minWords(required),
    ): FreeSentenceCheck {
        val tokens = words(answer)
        val missing = required.filter { word -> tokens.none { it == word } }
        return FreeSentenceCheck(wordCount = tokens.size, minWords = minWords, missingWords = missing)
    }

    /**
     * Four reply options for the choice rung: the authored reply plus three wrong
     * replies. Other turns of the same lesson are the first source of distractors
     * (the turn's own accepted alternatives are never distractors — they are also
     * correct), with [FALLBACK_DISTRACTORS] filling any gap. The correct option's
     * slot comes from [seed] so it is stable for one turn and not always first.
     */
    fun choiceOptions(
        correct: String,
        accepted: List<String>,
        pool: List<String>,
        seed: String,
    ): List<String> {
        val banned = accepted.map { AnswerChecker.normalize(it) }.toMutableSet()
        banned += AnswerChecker.normalize(correct)
        val chosen = mutableListOf<String>()
        for (candidate in pool + FALLBACK_DISTRACTORS) {
            if (chosen.size == 3) break
            val trimmed = candidate.trim()
            val key = AnswerChecker.normalize(trimmed)
            if (key.isNotEmpty() && banned.add(key)) chosen += trimmed
        }
        val options = (listOf(correct.trim()) + chosen).toMutableList()
        if (options.size > 1) {
            val target = seed.fold(0) { acc, ch -> (acc * 31 + ch.code) and 0x7fffffff } % options.size
            val first = options[0]
            options[0] = options[target]
            options[target] = first
        }
        return options
    }
}
