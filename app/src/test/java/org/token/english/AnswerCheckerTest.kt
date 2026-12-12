package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.domain.model.AnswerChecker
import org.token.english.domain.model.Exercise
import org.token.english.domain.model.Skill

class AnswerCheckerTest {

    private fun fillBlank(vararg accepted: String) = Exercise.FillBlank(
        id = "x",
        lessonId = "l",
        sentence = "I'm happy.",
        accepted = accepted.toList(),
    )

    /**
     * A vocabulary-tagged blank. The near-miss hint is a *spelling* signal, so it
     * only applies where the learner is spelling a word (A-2b) — a plain blank
     * falls back to the GRAMMAR heuristic and never reaches ALMOST.
     */
    private fun vocabBlank(vararg accepted: String) = Exercise.FillBlank(
        id = "x",
        lessonId = "l",
        sentence = "I'm happy.",
        accepted = accepted.toList(),
        skill = Skill.VOCABULARY,
    )

    @Test
    fun `curly apostrophe equals straight apostrophe`() {
        assertEquals("i'm", AnswerChecker.normalize("I\u2019m"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("I'm"), "I\u2019m"))
    }

    @Test
    fun `contractions equal their expanded form in both directions`() {
        assertTrue(AnswerChecker.isCorrect(fillBlank("I am happy"), "I'm happy"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("I'm happy"), "I am happy"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("do not stop"), "don't stop"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("it is fine"), "it's fine"))
    }

    @Test
    fun `an apostrophe-ambiguous contraction accepts both readings`() {
        // A-2c: `'s` is is/has and `'d` is would/had. The learner may type the
        // contraction or either expansion; grading cannot know which they meant.
        assertTrue(AnswerChecker.isCorrect(fillBlank("he has finished"), "He's finished"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("he is finished"), "He's finished"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("I had left"), "I'd left"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("I would leave"), "I'd leave"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("They had gone"), "They'd gone"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("it has broken"), "it's broken"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("who has seen it"), "who's seen it"))
        // An unambiguous contraction still matches only its own reading.
        assertFalse(AnswerChecker.isCorrect(fillBlank("he is here"), "he has here"))
    }

    @Test
    fun `both expansion readings are exposed as variants`() {
        assertEquals(setOf("he is", "he has"), AnswerChecker.expansionVariants("he's"))
        assertEquals(setOf("hello there"), AnswerChecker.expansionVariants("hello there"))
        // Two ambiguous contractions in one sentence cross-product their readings.
        assertTrue(
            AnswerChecker.expansionVariants(AnswerChecker.normalize("He's gone and I'd left"))
                .any { "he has" in it && "i had" in it },
        )
    }

    @Test
    fun `arabic yeh and kaf normalize to persian forms`() {
        // كتاب — kaf U+0643 instead of Persian U+06A9 (Arabic keyboard layout).
        val arabicKaf = "\u0643\u062a\u0627\u0628"
        val persianKaf = "\u06a9\u062a\u0627\u0628"
        assertTrue(AnswerChecker.isCorrect(fillBlank(persianKaf), arabicKaf))
        assertEquals(AnswerChecker.normalize(persianKaf), AnswerChecker.normalize(arabicKaf))

        // میروم — yeh U+064A instead of Persian U+06CC.
        val arabicYeh = "\u0645\u064a\u0631\u0648\u0645"
        val persianYeh = "\u0645\u06cc\u0631\u0648\u0645"
        assertTrue(AnswerChecker.matchesAny(listOf(persianYeh), arabicYeh))
        assertEquals(AnswerChecker.normalize(persianYeh), AnswerChecker.normalize(arabicYeh))
    }

    @Test
    fun `matchesAny rejects blanks and wrong answers`() {
        assertFalse(AnswerChecker.matchesAny(listOf("hello"), ""))
        assertFalse(AnswerChecker.matchesAny(listOf("hello"), "   "))
        assertFalse(AnswerChecker.matchesAny(listOf("hello"), "goodbye"))
    }

    @Test
    fun `multiple choice still compares against the correct option only`() {
        val exercise = Exercise.MultipleChoice(
            id = "x",
            lessonId = "l",
            question = "q",
            questionFa = null,
            options = listOf("alpha", "beta"),
            correctIndex = 1,
        )
        assertTrue(AnswerChecker.isCorrect(exercise, "Beta!"))
        assertFalse(AnswerChecker.isCorrect(exercise, "alpha"))
    }

    // --- A-2: digit normalization -------------------------------------------

    @Test
    fun `digits match their word form in both directions`() {
        assertTrue(AnswerChecker.isCorrect(fillBlank("three"), "3"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("3"), "three"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("twenty"), "20"))
        // Digits inside a sentence normalize too.
        assertTrue(
            AnswerChecker.matchesAny(listOf("i have three books"), "I have 3 books."),
        )
        // Words that merely start with digits stay untouched.
        assertFalse(AnswerChecker.isCorrect(fillBlank("1st"), "1"))
        // Out-of-range numbers keep their digits (no map entry).
        assertTrue(AnswerChecker.matchesAny(listOf("100"), "100"))
    }

    /**
     * The listening items ask for numbers and their authored answers are words
     * (`twenty-six`). The digit table stopped at 20 and the tens, so `26` never became
     * the word form and a correct number was graded wrong — the alphabet item accepted
     * `twenty-six` and `26`, and every other number item accepted only the words.
     */
    @Test
    fun `compound numbers 21 to 99 read the same as digits and hyphens`() {
        assertEquals("twenty six", AnswerChecker.normalize("26"))
        assertEquals("twenty six", AnswerChecker.normalize("twenty-six"))
        assertEquals("twenty six", AnswerChecker.normalize("twenty six"))
        assertEquals("ninety nine", AnswerChecker.normalize("99"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("twenty-six"), "26"))
        assertTrue(AnswerChecker.isCorrect(fillBlank("twenty four"), "twenty-four"))
        // A hyphen that is not a number still separates two words.
        assertEquals("decision-making", AnswerChecker.normalize("decision-making"))
        // The bundled alphabet item, through a Persian keyboard.
        assertTrue(
            AnswerChecker.matchesAny(listOf("twenty-six", "twenty six", "26"), "\u06F2\u06F6"),
        )
    }

    /**
     * A-2b latent collision: the old normalizer stripped every dot and comma, so a
     * decimal collapsed into a whole number (`3.5` → `35`). Nothing in the bundle
     * has a price or a time yet, but the first price lesson would silently grade
     * `3.5` as `35`.
     */
    @Test
    fun `persian and arabic-indic digits answer a number question`() {
        // Bundle 84–90 turned the listening items into questions, and many of their answers are
        // one number. A Persian keyboard types ۰–۹ and an Arabic one ٠–٩, so both have to reach
        // the same reading as `9` — otherwise a correct answer is marked wrong for its script.
        assertEquals("nine", AnswerChecker.normalize("\u06F9"))
        assertEquals("twelve", AnswerChecker.normalize("\u0661\u0662"))
        // 26 is a compound, so it reaches the same word form an authored `twenty-six`
        // has — an ASCII `26` and a Persian `۲۶` read the same.
        assertEquals("twenty six", AnswerChecker.normalize("\u06F2\u06F6"))
        val answer = Exercise.Listening(
            id = "x",
            lessonId = "l",
            audioText = "The lecture starts at nine.",
            accepted = listOf("nine", "9"),
            questionFa = "سخنرانی ساعت چند شروع می‌شود؟",
        )
        assertTrue("a Persian ۹ answers a nine", AnswerChecker.isCorrect(answer, "\u06F9"))
        assertFalse("and it is not a free pass", AnswerChecker.isCorrect(answer, "\u06F8"))
    }

    @Test
    fun `a decimal point between digits is never swallowed`() {
        assertEquals("3.5", AnswerChecker.normalize("3.5"))
        assertFalse(AnswerChecker.matchesAny(listOf("35"), "3.5"))
        assertFalse(AnswerChecker.matchesAny(listOf("3.5"), "35"))
        // A sentence-final dot is still punctuation: `3.` ≡ `three`.
        assertEquals("three", AnswerChecker.normalize("3."))
        assertTrue(AnswerChecker.matchesAny(listOf("three"), "3."))
        // Ordinals stay glued to their letters (never `thirtyth`).
        assertEquals("20th", AnswerChecker.normalize("20th"))
        assertEquals("three", AnswerChecker.normalize("3"))
    }

    // --- A-2: near-miss (almost) verdict -------------------------------------

    @Test
    fun `one edit away from a long word is almost, not correct`() {
        val ex = vocabBlank("welcome")
        assertEquals(AnswerChecker.Verdict.ALMOST, AnswerChecker.grade(ex, "welcom"))
        assertEquals(AnswerChecker.Verdict.ALMOST, AnswerChecker.grade(ex, "welcoe"))
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(ex, "Welcome!"))
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(ex, "goodbye"))
        // "almost" is never an accept — isCorrect must stay false.
        assertFalse(AnswerChecker.isCorrect(ex, "welcom"))
    }

    @Test
    fun `near-miss ignores short words where one edit changes the word`() {
        // car/cat are 3 letters — one edit must NOT count as almost.
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(vocabBlank("car"), "cat"))
        // Two edits are wrong even on long words (h→y substitution + w insertion).
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(vocabBlank("hello"), "yellow"))
    }

    /**
     * A-2b: a grammar item must never claim the learner made a spelling slip. The
     * canonical pair is `listen` / `listens` — one letter apart, but the error is a
     * missing third-person `-s`, so "check the spelling" sends them looking in the
     * wrong place. The item's own explanation says what the form should have been.
     */
    @Test
    fun `a grammar blank never reports a near-miss spelling`() {
        val thirdPerson = Exercise.FillBlank(
            id = "x",
            lessonId = "l",
            sentence = "She ______ to music every evening.",
            accepted = listOf("listens"),
        )
        assertEquals(Skill.GRAMMAR, AnswerChecker.skillOf(thirdPerson))
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(thirdPerson, "listen"))
        // ...while the same edit on a *vocabulary* target is still a spelling hint.
        assertEquals(
            AnswerChecker.Verdict.ALMOST,
            AnswerChecker.grade(vocabBlank("listens"), "listen"),
        )

        // A grammar target is judged as a form: the correct form is still correct.
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(thirdPerson, "Listens."))
    }

    /**
     * The other half of A-2b: a typo on a *word-choice* blank is still a spelling
     * slip, so the hint must survive there. `My ______ is a teacher.` is a
     * vocabulary blank and ships with `skill: VOCABULARY` exactly so this holds —
     * the fallback default (GRAMMAR) used to swallow it.
     */
    @Test
    fun `a typo on a vocabulary blank is still a spelling hint`() {
        val wordChoice = Exercise.FillBlank(
            id = "a1.family.ex.03",
            lessonId = "a1.family.lesson-01",
            sentence = "My ______ is a teacher.",
            accepted = listOf("mother", "mum", "mom"),
            skill = Skill.VOCABULARY,
        )
        assertEquals(AnswerChecker.Verdict.ALMOST, AnswerChecker.grade(wordChoice, "mothr"))
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(wordChoice, "Mother."))

        // The same typo kind against a form blank stays a plain miss.
        val formBlank = Exercise.FillBlank(
            id = "a1.articles.ex.05",
            lessonId = "a1.articles.lesson-01",
            sentence = "Please close ______ door.",
            accepted = listOf("the"),
            skill = Skill.GRAMMAR,
        )
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(formBlank, "tha"))
    }

    @Test
    fun `list-based grade matches exercise-based rules for review production`() {
        // The review session grades a bare word (no Exercise) — same verdicts.
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("welcome"), "Welcome!"))
        assertEquals(AnswerChecker.Verdict.ALMOST, AnswerChecker.grade(listOf("welcome"), "welcom"))
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(listOf("welcome"), "hi"))
        // Digits and multi-word phrases behave like the lesson path.
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("three"), "3"))
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(listOf("look forward"), "lok forward"))
    }

    @Test
    fun `near-miss never fires for multiple choice or multi-word answers`() {
        val mc = Exercise.MultipleChoice(
            id = "x", lessonId = "l", question = "q", questionFa = null,
            options = listOf("welcome", "goodbye"), correctIndex = 0,
        )
        // Options are picked, not typed — no almost state in MC.
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(mc, "welcom"))

        // Sentence-length answers stay exact: edit distance over a phrase
        // would bless sloppy paraphrases as "almost".
        val translation = Exercise.Translation(
            id = "x", lessonId = "l", prompt = "سلام", accepted = listOf("hello world"),
        )
        assertEquals(AnswerChecker.Verdict.WRONG, AnswerChecker.grade(translation, "hello wrld"))
    }

    @Test
    fun `skill tagging wins over the heuristic`() {
        val tagged = Exercise.MultipleChoice(
            id = "x",
            lessonId = "l",
            question = "What does \"apple\" mean?",
            questionFa = null,
            options = listOf("\u0628\u0627\u0628", "\u0645\u0648\u0632"),
            correctIndex = 0,
            skill = Skill.READING,
        )
        assertEquals(Skill.READING, AnswerChecker.skillOf(tagged))
    }

    @Test
    fun `heuristic classifies persian-option mc as vocabulary and blanks as grammar`() {
        val vocabMc = Exercise.MultipleChoice(
            id = "x",
            lessonId = "l",
            question = "What does \"apple\" mean?",
            questionFa = null,
            options = listOf("\u0633\u06cc\u0628", "\u0645\u0648\u0632"),
            correctIndex = 0,
        )
        assertEquals(Skill.VOCABULARY, AnswerChecker.skillOf(vocabMc))

        val grammarMc = Exercise.MultipleChoice(
            id = "x",
            lessonId = "l",
            question = "She ____ to work.",
            questionFa = null,
            options = listOf("go", "goes"),
            correctIndex = 1,
        )
        assertEquals(Skill.GRAMMAR, AnswerChecker.skillOf(grammarMc))

        assertEquals(
            Skill.WRITING,
            AnswerChecker.skillOf(
                Exercise.Translation(id = "x", lessonId = "l", prompt = "\u0633\u0644\u0627\u0645", accepted = listOf("hello")),
            ),
        )
    }

    // --- P1-4: neither variety of English is "the wrong spelling" ------------

    @Test
    fun `a US spelling is accepted for a UK answer and the reverse`() {
        // The bundle teaches British English (`neighbour`, `practise`, `favourite`,
        // `grey`), so before this the American learner who spelled correctly was
        // shown a miss — the worst mistake a grader can make.
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("neighbour"), "neighbor"))
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("color"), "colour"))
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("practise"), "practice"))
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("organized"), "organised"))
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("grey"), "gray"))
        assertEquals(AnswerChecker.Verdict.CORRECT, AnswerChecker.grade(listOf("travelling"), "traveling"))
    }

    @Test
    fun `dialect folding works inside a sentence, next to a contraction`() {
        assertTrue(
            AnswerChecker.matchesAny(
                listOf("My favourite colour isn't grey."),
                "my favorite color is not gray",
            ),
        )
        assertTrue(
            AnswerChecker.matchesAny(
                listOf("My neighbor organized the neighbourhood party."),
                "my neighbour organised the neighbourhood party",
            ),
        )
    }

    @Test
    fun `folding a dialect pair never accepts a different word`() {
        // The table only ever joins forms with the same meaning, so it cannot turn
        // a wrong answer into a right one: these share no entry.
        assertFalse(AnswerChecker.matchesAny(listOf("neighbour"), "stranger"))
        assertFalse(AnswerChecker.matchesAny(listOf("colour"), "collar"))
        // Inflections are listed explicitly, so an unlisted form is not guessed.
        assertFalse(AnswerChecker.matchesAny(listOf("practice"), "practical"))
    }

    @Test
    fun `a dialect word that is only one letter off is still ALMOST, not CORRECT`() {
        // Canonicalising is a matching rule, not a spell-check: `practiceing` is not
        // a valid inflection of either variety and must not pass.
        assertEquals(
            AnswerChecker.Verdict.ALMOST,
            AnswerChecker.grade(listOf("practicing"), "practiceing"),
        )
    }
}
