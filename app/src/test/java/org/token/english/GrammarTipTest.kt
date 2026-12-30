package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.domain.model.GrammarSectionKind
import org.token.english.domain.model.parseGrammarCheck
import org.token.english.domain.model.parseGrammarTip
import org.token.english.domain.model.shuffledForDisplay

/**
 * A-8 stage 1: `grammarTipFa` may be a legacy plain tip or the multi-section
 * format (`## قاعده` …). The parser is total — authored content must never
 * crash the intro, and legacy lessons must render exactly as before.
 */
class GrammarTipTest {

    @Test
    fun `legacy plain tip becomes one TIP section with the original title`() {
        val raw = "سلام‌ها به زمان روز بستگی دارند: Good morning تا ظهر."
        val sections = parseGrammarTip(raw)

        assertEquals(1, sections.size)
        val tip = sections.single()
        assertEquals(GrammarSectionKind.TIP, tip.kind)
        assertEquals("نکتهٔ گرامری", tip.title)
        assertEquals(raw, tip.lines.joinToString(" "))
    }

    @Test
    fun `multi-section tip splits into kinds by header keyword`() {
        val raw = """
            ## قاعده
            برای کارهای تکراری از زمان حال ساده استفاده کن.

            ## جدول
            I go / you go / he goes

            ## مثال‌ها
            I go to work. — من به سر کار می‌روم.
            She goes to school. — او به مدرسه می‌رود.

            ## خطاهای رایج
            گذاشتن s برای I و we اشتباه است.
        """.trimIndent()

        val sections = parseGrammarTip(raw)
        assertEquals(listOf("قاعده", "جدول", "مثال‌ها", "خطاهای رایج"), sections.map { it.title })
        assertEquals(
            listOf(
                GrammarSectionKind.RULE,
                GrammarSectionKind.TABLE,
                GrammarSectionKind.EXAMPLES,
                GrammarSectionKind.MISTAKES,
            ),
            sections.map { it.kind },
        )
        assertEquals("I go / you go / he goes", sections[1].lines.single())
        assertEquals(2, sections[2].lines.size)
        // Blank lines inside are dropped; edge content is trimmed.
        sections.forEach { section -> assertTrue(section.lines.none { it.isBlank() }) }
    }

    @Test
    fun `unknown header becomes CUSTOM and empty sections are dropped`() {
        val raw = """
            ## تمرین آزاد
            هر جمله‌ای بنویس.

            ## جدول
        """.trimIndent()

        val sections = parseGrammarTip(raw)
        assertEquals(1, sections.size)
        assertEquals(GrammarSectionKind.CUSTOM, sections[0].kind)
        assertEquals("تمرین آزاد", sections[0].title)
    }

    @Test
    fun `blank input yields no sections`() {
        assertTrue(parseGrammarTip(null).isEmpty())
        assertTrue(parseGrammarTip("").isEmpty())
        assertTrue(parseGrammarTip("   \n  ").isEmpty())
    }

    @Test
    fun `lines before the first header are ignored not fatal`() {
        val sections = parseGrammarTip("مقدمه‌ای که نباید بیاید\n## قاعده\nقانون.")
        assertEquals(1, sections.size)
        assertEquals(listOf("قانون."), sections[0].lines)
    }

    @Test
    fun `summary is the rule section for sectioned tips and the whole tip otherwise`() {
        val sectioned = parseGrammarTip("## قاعده\nقانون کوتاه.\n## مثال‌ها\nA — الف.")
        assertEquals("قانون کوتاه.", sectioned.first().asText())

        val legacy = parseGrammarTip("نکتهٔ قدیمی.")
        assertEquals("نکتهٔ قدیمی.", legacy.first().asText())
    }

    @Test
    fun `quick check parses options and one explanation per wrong option`() {
        val raw = """
            ## قاعده
            فعل be با I به am می‌آید.
            ## پرسش کوتاه
            questionFa: کدام جمله درست است؟
            option: I am a student.
            option: I is a student.
            option: I are a student.
            option: I be a student.
            answer: 1
            explanationFa 1: با I فعل am می‌آید.
            explanationFa 2: «I is» با فاعل I نمی‌خواند؛ is برای he/she/it است.
            explanationFa 3: «I are» درست نیست؛ are برای you/we/they است.
            explanationFa 4: «I be» بدون فعل کمکی درست نیست.
            ## جدول
            I am / you are
        """.trimIndent()

        assertEquals(GrammarSectionKind.QUICK_CHECK, parseGrammarTip(raw)[1].kind)
        val check = parseGrammarCheck(raw)!!
        assertEquals("کدام جمله درست است؟", check.questionFa)
        assertEquals(4, check.options.size)
        assertEquals(0, check.correctIndex)
        assertEquals("«I is» با فاعل I نمی‌خواند؛ is برای he/she/it است.", check.explanationFor(1))
        assertEquals("«I are» درست نیست؛ are برای you/we/they است.", check.explanationFor(2))
        assertEquals("«I be» بدون فعل کمکی درست نیست.", check.explanationFor(3))
    }

    @Test
    fun `quick check display order is stable per lesson and moves options with answers and notes`() {
        val raw = """
            ## قاعده
            فعل be با I به am می‌آید.
            ## پرسش کوتاه
            questionFa: کدام جمله درست است؟
            option: I am a student.
            option: I is a student.
            option: I are a student.
            option: I be a student.
            answer: 1
            explanationFa 1: با I فعل am می‌آید.
            explanationFa 2: «I is» با فاعل I نمی‌خواند؛ is برای he/she/it است.
            explanationFa 3: «I are» درست نیست؛ are برای you/we/they است.
            explanationFa 4: «I be» بدون فعل کمکی درست نیست.
        """.trimIndent()
        val check = parseGrammarCheck(raw)!!
        val shown = check.shuffledForDisplay("a1.test.grammar-01")

        assertEquals("the same lesson always gets the same order", shown, check.shuffledForDisplay("a1.test.grammar-01"))
        assertEquals(check.options.sorted(), shown.options.sorted())
        assertEquals(check.options[check.correctIndex], shown.options[shown.correctIndex])
        for ((oldIndex, option) in check.options.withIndex()) {
            val newIndex = shown.options.indexOf(option)
            assertEquals("the note travels with its option", check.explanationFor(oldIndex), shown.explanationFor(newIndex))
        }
        assertTrue(
            "display order must not always keep the authored order",
            (0..24).any { seed -> check.shuffledForDisplay("seed-$seed").options != check.options },
        )
    }

    @Test
    fun `quick check missing a wrong-option explanation parses to null`() {
        val raw = """
            ## قاعده
            قانون.
            ## پرسش کوتاه
            questionFa: کدام جمله درست است؟
            option: I am a student.
            option: I is a student.
            option: I are a student.
            option: I be a student.
            answer: 1
            explanationFa 2: is برای he/she/it است.
            explanationFa 3: are برای you/we/they است.
        """.trimIndent()

        assertEquals(null, parseGrammarCheck(raw))
        assertEquals(null, parseGrammarCheck("## قاعده\nقانون کوتاه."))
    }
}
