package org.token.english.domain.model

import kotlin.random.Random

/**
 * One section of a lesson's grammar teaching page (checklist A-8, option 1:
 * a multi-section format inside the existing `grammarTipFa` string — no schema
 * change, no Room migration).
 *
 * Format inside the raw string:
 *
 * ```
 * ## قاعده
 * 2–4 plain-Persian sentences…
 *
 * ## جدول
 * I am / you are / he is
 *
 * ## مثال‌ها
 * I am a student. — من دانشجو هستم.
 *
 * ## خطاهای رایج
 * نبودن فعل be در فارسی…
 * ```
 *
 * A string without any `## ` header is the legacy single tip and parses to one
 * [GrammarSectionKind.TIP] section, so unexpanded lessons render exactly as
 * before. The parser is total: unknown headers become [GrammarSectionKind.CUSTOM],
 * empty sections are dropped, and nothing here can throw on authored content.
 */
enum class GrammarSectionKind { TIP, RULE, QUICK_CHECK, TABLE, EXAMPLES, MISTAKES, CUSTOM }

/**
 * The short check question right after a lesson's rule (content v119), stored
 * inside the existing `grammarTipFa` string under `## پرسش کوتاه`:
 *
 * ```
 * ## پرسش کوتاه
 * questionFa: کدام جمله درست است؟
 * option: I am a student.
 * option: I a student am.
 * ...
 * answer: 1
 * explanationFa 2: «I a student am.» ترتیب جمله را رعایت نمی‌کند؛ ...
 * ```
 *
 * `answer` and the `explanationFa` keys are 1-based option numbers in the
 * authored text; [correctIndex] and the map keys are 0-based like the rest of
 * the code. Every wrong option must carry its own `explanationFa` line — a
 * question without one for any wrong option parses to null rather than showing
 * a check that cannot explain a miss.
 */
data class GrammarCheck(
    val questionFa: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanationsFa: Map<Int, String>,
) {
    /** Persian explanation for the option at [index], authored per option. */
    fun explanationFor(index: Int): String? = explanationsFa[index]
}

/**
 * Deterministic display order for a quick check, seeded by the lesson id (the same
 * rule as [Exercise.MultipleChoice.shuffledForDisplay]). The correct index and each
 * option's explanation move with their option, so the authored answer can never be
 * guessed from its position and a shuffled option keeps the note written for it.
 */
fun GrammarCheck.shuffledForDisplay(seed: String): GrammarCheck {
    if (options.size < 2) return this
    val correct = correctIndex.coerceIn(0, options.lastIndex)
    val order = options.indices.shuffled(Random(seed.hashCode()))
    val oldToNew = order.withIndex().associate { (newIndex, oldIndex) -> oldIndex to newIndex }
    return copy(
        options = order.map { options[it] },
        correctIndex = oldToNew[correct] ?: correct,
        explanationsFa = explanationsFa.mapKeys { (oldIndex, _) -> oldToNew[oldIndex] ?: oldIndex },
    )
}

/** Total parser for the `## پرسش کوتاه` section; null when absent or incomplete. */
fun parseGrammarCheck(raw: String?): GrammarCheck? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    val lines = text.split('\n').map { it.trim() }
    val start = lines.indexOfFirst { it.startsWith(HEADER_PREFIX) && "پرسش" in it }
    if (start < 0) return null
    var question = ""
    val options = mutableListOf<String>()
    val explanations = mutableMapOf<Int, String>()
    var answer = 0
    var i = start + 1
    while (i < lines.size && !lines[i].startsWith(HEADER_PREFIX)) {
        val line = lines[i]
        when {
            line.startsWith("questionFa:") -> question = line.removePrefix("questionFa:").trim()
            line.startsWith("option:") -> options += line.removePrefix("option:").trim()
            line.startsWith("answer:") -> answer = line.removePrefix("answer:").trim().toIntOrNull() ?: 0
            line.startsWith("explanationFa ") -> {
                val rest = line.removePrefix("explanationFa ")
                val colon = rest.indexOf(':')
                if (colon > 0) {
                    val number = rest.substring(0, colon).trim().toIntOrNull()
                    val body = rest.substring(colon + 1).trim()
                    if (number != null && body.isNotEmpty()) explanations[number - 1] = body
                }
            }
        }
        i += 1
    }
    if (question.isEmpty() || options.size < 2 || options.any { it.isEmpty() }) return null
    val correct = answer - 1
    if (correct !in options.indices) return null
    val wrong = options.indices.filter { it != correct }
    if (wrong.any { explanations[it].isNullOrBlank() }) return null
    return GrammarCheck(
        questionFa = question,
        options = options,
        correctIndex = correct,
        explanationsFa = explanations.filterKeys { it in options.indices },
    )
}

data class GrammarSection(
    val kind: GrammarSectionKind,
    val title: String,
    val lines: List<String>,
) {
    /** Body text — what the short "after a miss" explanation shows. */
    fun asText(): String = lines.joinToString(" ")
}

/** Splits [raw] into sections; null/blank → empty list. */
fun parseGrammarTip(raw: String?): List<GrammarSection> {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return emptyList()

    val lines = text.split('\n')
    if (lines.none { it.startsWith(HEADER_PREFIX) }) {
        // Legacy plain tip — one section, exactly what the UI showed before A-8.
        return listOf(GrammarSection(GrammarSectionKind.TIP, TIP_TITLE, lines.map { it.trim() }.filter { it.isNotEmpty() }))
    }

    val sections = mutableListOf<GrammarSection>()
    var title: String? = null
    val body = mutableListOf<String>()
    fun flush() {
        val header = title ?: return
        val content = body.toList()
        body.clear()
        if (content.isEmpty()) return
        sections += GrammarSection(kindFor(header), header, content)
    }
    lines.forEach { line ->
        if (line.startsWith(HEADER_PREFIX)) {
            flush()
            title = line.removePrefix(HEADER_PREFIX).trim()
        } else if (title != null) {
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) body += trimmed
        }
        // Lines before the first header are ignored (nothing may precede "## ").
    }
    flush()
    return sections
}

private const val HEADER_PREFIX = "## "
private const val TIP_TITLE = "نکتهٔ گرامری"

/** Maps an authored header to a kind by its Persian keywords; unknown → CUSTOM. */
private fun kindFor(header: String): GrammarSectionKind = when {
    "پرسش" in header -> GrammarSectionKind.QUICK_CHECK
    "قاعده" in header -> GrammarSectionKind.RULE
    "جدول" in header -> GrammarSectionKind.TABLE
    "مثال" in header -> GrammarSectionKind.EXAMPLES
    "خطا" in header || "اشتباه" in header -> GrammarSectionKind.MISTAKES
    else -> GrammarSectionKind.CUSTOM
}
