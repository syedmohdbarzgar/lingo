package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.token.english.content.ContentValidator
import java.io.File

/**
 * The content gate as a unit test (AGENTS.md §5): the SAME `ContentValidator`
 * that `./gradlew validateContent` executes before every build runs here on the
 * host JVM, so the suite and the build cannot disagree about what "valid content"
 * means — one implementation, two consumers.
 *
 * The mutation fixtures matter as much as the green run: a validator that never
 * fails would pass the bundle by accident, so each fixture breaks exactly one
 * rule and asserts the gate names it.
 */
class ContentValidationTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun contentDir(): File {
        val candidates = listOf(
            File("src/main/assets/content"),
            File("app/src/main/assets/content"),
        )
        return candidates.firstOrNull { it.exists() } ?: error("content directory not found")
    }

    // --- the real bundle -------------------------------------------------

    @Test
    fun `a grammar rule without its short check question fails the gate`() {
        val dir = writeValidBundle()
        val file = dir.resolve("lessons.json")
        val root = org.json.JSONObject(file.readText())
        val lesson = root.getJSONArray("lessons").getJSONObject(0)
        lesson.put("grammarTipFa", "## قاعده\nقانون کوتاه.\n## جدول\nI am")
        file.writeText(root.toString())

        val report = ContentValidator.validate(dir)
        assertTrue(
            report.errors.joinToString("\n"),
            report.errors.any { "پرسش کوتاه" in it },
        )
    }

    @Test
    fun `a quick check whose wrong option has no explanationFa fails the gate`() {
        val dir = writeValidBundle()
        val file = dir.resolve("lessons.json")
        val root = org.json.JSONObject(file.readText())
        val lesson = root.getJSONArray("lessons").getJSONObject(0)
        lesson.put(
            "grammarTipFa",
            "## قاعده\nقانون کوتاه.\n## پرسش کوتاه\nquestionFa: کدام جمله درست است؟\n" +
                "option: I am.\noption: I is.\noption: I are.\noption: I be.\nanswer: 1\n" +
                "explanationFa 2: is برای سوم‌شخص است.\nexplanationFa 3: are برای جمع است.",
        )
        file.writeText(root.toString())

        val report = ContentValidator.validate(dir)
        assertTrue(
            report.errors.joinToString("\n"),
            report.errors.any { "option(s) 4" in it && "explanationFa" in it },
        )
    }

    @Test
    fun `the bundled content passes the gate`() {
        val report = ContentValidator.validate(contentDir())
        assertTrue(report.errors.joinToString("\n"), report.errors.isEmpty())
        assertTrue("summary should count the bundle", report.summary.contains("Content validation passed"))
    }

    @Test
    fun `the bundle's comprehension listening items do not accept their transcript`() {
        // Measured 2026-12-10: 198 listening items, every one a dictation (`accepted` was the
        // line itself). Every level is comprehension now — 198 of 198 — so this pins the bundle and
        // proves each item answers a question instead of echoing the audio. A future item added in
        // dictation shape fails here rather than shipping a format that measures copying.
        val exercises = org.json.JSONObject(contentDir().resolve("exercises.json").readText())
            .getJSONArray("exercises")
        var comprehension = 0
        var dictation = 0
        for (index in 0 until exercises.length()) {
            val item = exercises.getJSONObject(index)
            if (item.optString("type") != "listening") continue
            val question = item.optString("questionFa")
            val heard = item.optString("text").lowercase().trim('.', '!', '?', ' ')
            val accepted = item.getJSONArray("accepted").let { answers ->
                (0 until answers.length()).map { answers.getString(it).lowercase().trim('.', '!', '?', ' ') }
            }
            if (question.isBlank()) {
                dictation++
            } else {
                comprehension++
                assertTrue(
                    "${item.optString("id")} accepts its transcript, so the question proves nothing",
                    heard !in accepted,
                )
                // A yes/no answer is a coin flip: half of the guesses pass and the item then
                // records understanding nobody showed. The 14 that did this were rewritten in
                // bundle 90 to ask for the fact behind the answer instead.
                assertTrue(
                    "${item.optString("id")} accepts only yes/no, so a guess can pass it",
                    accepted.any { it != "yes" && it != "no" },
                )
            }
        }
        assertEquals("every listening item asks a question now", 198, comprehension)
        assertEquals("and none is left as a dictation", 0, dictation)
    }

    // --- mutation fixtures: the gate must actually fail ------------------

    /**
     * A minimal but fully valid bundle: one lesson with one word, one exercise, one node,
     * plus the per-level floors v118 introduced — [writingItems] writing texts and
     * [readingPassages] passages (two questions each, [readingPassages] × 2 items).
     */
    private fun writeValidBundle(writingItems: Int = 8, readingPassages: Int = 10): File {
        // An unnamed folder, so a case that writes two bundles (the A2 band's failing
        // and passing sides) gets two directories instead of colliding on one name.
        val dir = tmp.newFolder()
        dir.resolve("lessons.json").writeText(
            """
            {"contentVersion": 1, "lessons": [
              {"id": "l1", "level": "A1", "title": "T", "titleFa": "ت", "topic": "greetings",
               "order": 1, "difficulty": 2, "estimatedMinutes": 5, "practiceGoal": "قول سلام"}
            ]}
            """.trimIndent(),
        )
        dir.resolve("vocabulary.json").writeText(
            """
            {"contentVersion": 1, "vocabulary": [
              {"id": "l1.word.hello", "lessonId": "l1", "word": "hello", "translation": "سلام",
               "level": "A1",
               "examples": [
                 {"en": "Hello there.", "fa": "سلام."},
                 {"en": "She said hello.", "fa": "او سلام گفت."}
               ]}
            ]}
            """.trimIndent(),
        )
        dir.resolve("exercises.json").writeText(
            """
            {"contentVersion": 1, "exercises": [
              {"id": "l1.ex.01", "lessonId": "l1", "type": "multiple_choice", "order": 1, "difficulty": 2,
               "question": "Which one?", "options": ["a", "b", "c", "d"], "correctIndex": 0,
               "explanationFa": "توضیح"},
              {"id": "l1.dlg.01", "lessonId": "l1", "type": "speaking", "order": 2, "difficulty": 2,
               "sceneFa": "کلاس", "partnerFa": "معلم", "prompt": "جواب بده",
               "question": "How are you?", "questionFa": "حالت چطور است؟",
               "accepted": ["I'm fine, thank you."], "skill": "SPEAKING", "explanationFa": "توضیح", "practicesGoal": true},
              {"id": "l1.dlg.02", "lessonId": "l1", "type": "speaking", "order": 3, "difficulty": 2,
               "sceneFa": "کلاس", "partnerFa": "معلم", "prompt": "جواب بده",
               "question": "Where are you from?", "questionFa": "اهل کجایی؟",
               "accepted": ["I'm from Tehran."], "skill": "SPEAKING", "explanationFa": "توضیح", "practicesGoal": true},
              {"id": "l1.dlg.03", "lessonId": "l1", "type": "speaking", "order": 4, "difficulty": 2,
               "sceneFa": "کلاس", "partnerFa": "معلم", "prompt": "جواب بده",
               "question": "Do you study here?", "questionFa": "اینجا درس می‌خوانی؟",
               "accepted": ["Yes, I do."], "skill": "SPEAKING", "explanationFa": "توضیح", "practicesGoal": true},
              {"id": "l1.dlg.04", "lessonId": "l1", "type": "speaking", "order": 5, "difficulty": 2,
               "sceneFa": "کلاس", "partnerFa": "معلم", "prompt": "جواب بده",
               "question": "See you tomorrow?", "questionFa": "فردا می‌بینمت؟",
               "accepted": ["See you tomorrow."], "skill": "SPEAKING", "explanationFa": "توضیح"}
            ]}
            """.trimIndent(),
        )
        dir.resolve("placement.json").writeText(
            """
            {"contentVersion": 1, "questions": [
              {"id": "placement.q01", "type": "multiple_choice", "level": "A1",
               "question": "Pick one?", "options": ["a", "b", "c", "d"], "correctIndex": 1,
               "skill": "GRAMMAR"}
            ]}
            """.trimIndent(),
        )
        dir.resolve("knowledge.json").writeText(
            """
            {"contentVersion": 1, "knowledge": [
              {"id": "k1", "type": "GRAMMAR", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["GRAMMAR"]}
            ]}
            """.trimIndent(),
        )
        addSkillFloors(dir, writingItems, readingPassages)
        return dir
    }

    /** Appends the v118 per-level floors to the fixture's exercises.json. */
    private fun addSkillFloors(dir: File, writingItems: Int, readingPassages: Int) {
        val items = mutableListOf<String>()
        for (i in 1..writingItems) {
            items += """{"id": "l1.w.$i", "lessonId": "l1", "type": "writing", "order": ${100 + i}, "difficulty": 2,
                "prompt": "متن $i را بنویس.", "mustUse": ["hello"], "minWords": 8, "minSentences": 2,
                "accepted": ["Hello there my friend. This is a short text."], "skill": "WRITING", "explanationFa": "توضیح"}"""
        }
        for (p in 1..readingPassages) {
            for (q in 1..2) {
                val index = (p - 1) * 2 + q
                items += """{"id": "l1.r.$index", "lessonId": "l1", "type": "multiple_choice", "order": ${200 + index}, "difficulty": 2,
                    "passage": "This is passage $p. It has three sentences. It is easy to read.",
                    "question": "Which detail belongs to passage $p, question $q?", "options": ["alpha", "beta", "gamma", "delta"],
                    "correctIndex": ${(index - 1) % 4}, "skill": "READING", "explanationFa": "توضیح"}"""
            }
        }
        val file = dir.resolve("exercises.json")
        file.writeText(file.readText().replace("\"exercises\": [", "\"exercises\": [\n${items.joinToString(",\n")},"))
    }

    private fun assertFails(dir: File, vararg expected: String) {
        val report = ContentValidator.validate(dir)
        assertTrue("expected the gate to fail, got: ${report.errors}", report.errors.isNotEmpty())
        val all = report.errors.joinToString("\n")
        expected.forEach { needle ->
            assertTrue("expected error mentioning <$needle>, got:\n$all", all.contains(needle))
        }
    }

    @Test
    fun `a valid fixture passes`() {
        val report = ContentValidator.validate(writeValidBundle())
        assertTrue(report.errors.joinToString("\n"), report.errors.isEmpty())
    }

    @Test
    fun `a level short of the writing floor fails`() {
        val dir = writeValidBundle(writingItems = 7)
        assertFails(dir, "level has 7 writing exercise(s) — needs at least 8")
    }

    @Test
    fun `a level short of the reading floor fails`() {
        val dir = writeValidBundle(readingPassages = 9)
        assertFails(dir, "level has 18 reading-passage exercise(s) — needs at least 20")
    }

    // --- the dialogue turn band -----------------------------------------

    private fun dialogueTurn(number: Int, question: String, answer: String) =
        """{"id": "l1.dlg.0$number", "lessonId": "l1", "type": "speaking", "order": ${number + 1}, "difficulty": 2,
            "sceneFa": "کلاس", "partnerFa": "معلم", "prompt": "جواب بده",
            "question": "$question", "questionFa": "سؤال",
            "accepted": ["$answer"], "skill": "SPEAKING", "explanationFa": "توضیح"}"""

    private fun a2Bundle(): File = writeValidBundle().also { dir ->
        dir.resolve("lessons.json").writeText(
            """
            {"contentVersion": 1, "lessons": [
              {"id": "l1", "level": "A2", "title": "T", "titleFa": "ت", "topic": "greetings",
               "order": 1, "difficulty": 2, "estimatedMinutes": 5, "practiceGoal": "قول سلام"}
            ]}
            """.trimIndent(),
        )
    }

    @Test
    fun `an A1 dialogue with a fifth turn fails`() {
        // A1 replies are single clauses, so the band is exactly four turns: the old
        // floor let a fifth turn through, and the docs already said four.
        val dir = writeValidBundle()
        withExercise(dir, dialogueTurn(5, "Are you a student?", "Yes, I am."))
        assertFails(dir, "lesson has 5 dialogue turns — A1 lesson needs exactly 4")
    }

    @Test
    fun `an A2 lesson with four or seven turns fails and five passes`() {
        // A2–C2 carry five or six: four is the drill the old floor rejected, seven
        // stretches one exchange past the authored band, and five is the valid middle.
        assertFails(a2Bundle(), "lesson has 4 dialogue turns — A2 lesson needs 5 or 6")

        val seven = a2Bundle()
        withExercise(
            seven,
            """${dialogueTurn(5, "Are you a student?", "Yes, I am.")},
               ${dialogueTurn(6, "Where do you live?", "I live in Tehran.")},
               ${dialogueTurn(7, "Do you like tea?", "Yes, I do.")}""",
        )
        assertFails(seven, "lesson has 7 dialogue turns — A2 lesson needs 5 or 6")

        val five = a2Bundle()
        withExercise(five, dialogueTurn(5, "Are you a student?", "Yes, I am."))
        val report = ContentValidator.validate(five)
        assertTrue("five turns is inside the A2 band: ${report.errors}", report.errors.isEmpty())
    }

    /** Appends an exercises.json entry to the minimal bundle, before the first item. */
    private fun withExercise(dir: File, entry: String) {
        val file = dir.resolve("exercises.json")
        file.writeText(file.readText().replace("\"exercises\": [", "\"exercises\": [\n$entry,"))
    }

    @Test
    fun `a writing item the learner could pass with one word fails`() {
        // The type's whole point is a floor and a shape: an item with no anchors and
        // a one-sentence floor is a production with a longer name, and a run-on would
        // pass it.
        val dir = writeValidBundle()
        withExercise(
            dir,
            """{"id": "l1.ex.02", "lessonId": "l1", "type": "writing", "order": 6, "difficulty": 2,
                "prompt": "بنویس", "mustUse": [], "minWords": 2, "minSentences": 1,
                "accepted": ["Hello there."], "explanationFa": "توضیح"}""",
        )

        assertFails(dir, "mustUse", "minSentences", "minWords", "must declare skill")
    }

    @Test
    fun `an exemplar the writing item itself would reject fails`() {
        // After a miss the learner is shown this text as the model: a model under the
        // item's own bar is feedback that contradicts the grade.
        val dir = writeValidBundle()
        withExercise(
            dir,
            """{"id": "l1.ex.02", "lessonId": "l1", "type": "writing", "order": 6, "difficulty": 2,
                "prompt": "بنویس", "mustUse": ["hello"], "minWords": 10, "minSentences": 2,
                "accepted": ["Hello there."], "skill": "WRITING", "explanationFa": "توضیح"}""",
        )

        assertFails(dir, "under minWords", "sentence(s)")
    }

    @Test
    fun `an exemplar that drops an anchor fails`() {
        // Floors alone let a model through that never uses the structure being graded:
        // the text after a miss would be a paragraph the item itself would mark wrong.
        val dir = writeValidBundle()
        withExercise(
            dir,
            """{"id": "l1.ex.02", "lessonId": "l1", "type": "writing", "order": 6, "difficulty": 2,
                "prompt": "بنویس", "mustUse": ["was collected"], "minWords": 8, "minSentences": 2,
                "accepted": ["The forms were taken yesterday. The nurse was kind."], "skill": "WRITING",
                "explanationFa": "توضیح"}""",
        )

        assertFails(dir, "does not use the anchor \"was collected\"")
    }

    @Test
    fun `an exemplar that separates an anchor's words fails`() {
        // Contiguity is what tells the passive `was collected` from `was never
        // collected`, and the grader compares adjacency: a model may not be looser.
        val dir = writeValidBundle()
        withExercise(
            dir,
            """{"id": "l1.ex.02", "lessonId": "l1", "type": "writing", "order": 6, "difficulty": 2,
                "prompt": "بنویس", "mustUse": ["was collected"], "minWords": 8, "minSentences": 2,
                "accepted": ["The forms was never collected. The nurse was kind."], "skill": "WRITING",
                "explanationFa": "توضیح"}""",
        )

        assertFails(dir, "contiguously and in order")
    }

    @Test
    fun `an exemplar that uses a multi-word anchor contiguously passes`() {
        // The check must not be a floor of "every anchor word appears somewhere":
        // `going to` in order is the structure the learner is asked for.
        val dir = writeValidBundle()
        withExercise(
            dir,
            """{"id": "l1.ex.02", "lessonId": "l1", "type": "writing", "order": 6, "difficulty": 2,
                "prompt": "بنویس", "mustUse": ["going to"], "minWords": 8, "minSentences": 2,
                "accepted": ["I am going to start a course. It takes six weeks."], "skill": "WRITING",
                "explanationFa": "توضیح"}""",
        )

        val report = ContentValidator.validate(dir)
        assertTrue(report.errors.joinToString("\n"), report.errors.isEmpty())
    }

    @Test
    fun `a well-formed writing item passes the gate`() {
        val dir = writeValidBundle()
        withExercise(
            dir,
            """{"id": "l1.ex.02", "lessonId": "l1", "type": "writing", "order": 6, "difficulty": 2,
                "prompt": "دو جمله بنویس", "mustUse": ["have"], "minWords": 8, "minSentences": 2,
                "accepted": ["I have a brother. He is a nurse."], "skill": "WRITING",
                "explanationFa": "توضیح"}""",
        )

        val report = ContentValidator.validate(dir)
        assertTrue(report.errors.joinToString("\n"), report.errors.isEmpty())
    }

    @Test
    fun `a dangling lessonId fails`() {
        val dir = writeValidBundle()
        val file = dir.resolve("exercises.json")
        file.writeText(file.readText().replace("\"l1\"", "\"l404\""))
        assertFails(dir, "lessonId \"l404\" is not a lesson")
    }

    @Test
    fun `an out-of-range correctIndex fails`() {
        val dir = writeValidBundle()
        val file = dir.resolve("exercises.json")
        file.writeText(file.readText().replace("\"correctIndex\": 0", "\"correctIndex\": 7"))
        assertFails(dir, "correctIndex 7 outside 0..3")
    }

    @Test
    fun `a duplicate id fails`() {
        val dir = writeValidBundle()
        // Two vocabulary rows sharing one primary key: Room would silently keep one.
        dir.resolve("vocabulary.json").writeText(
            """
            {"contentVersion": 1, "vocabulary": [
              {"id": "l1.word.hello", "lessonId": "l1", "word": "hello", "translation": "سلام",
               "level": "A1",
               "examples": [
                 {"en": "Hello there.", "fa": "سلام."},
                 {"en": "She said hello.", "fa": "او سلام گفت."}
               ]},
              {"id": "l1.word.hello", "lessonId": "l1", "word": "hallo", "translation": "سلام",
               "level": "A1",
               "examples": [
                 {"en": "Hallo there.", "fa": "سلام."},
                 {"en": "She said hallo.", "fa": "او سلام گفت."}
               ]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "duplicate id \"l1.word.hello\"")
    }

    @Test
    fun `disagreeing bundle versions fail`() {
        val dir = writeValidBundle()
        val file = dir.resolve("knowledge.json")
        file.writeText(file.readText().replace("\"contentVersion\": 1", "\"contentVersion\": 2"))
        assertFails(dir, "contentVersion", "files disagree")
    }

    @Test
    fun `a prerequisite cycle fails`() {
        val dir = writeValidBundle()
        // Two nodes that require each other cannot be ordered by KnowledgeGraph.
        dir.resolve("knowledge.json").writeText(
            """
            {"contentVersion": 1, "knowledge": [
              {"id": "k1", "type": "GRAMMAR", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": ["k2"], "lessons": ["l1"], "skills": ["GRAMMAR"]},
              {"id": "k2", "type": "GRAMMAR", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": ["k1"], "lessons": ["l1"], "skills": ["GRAMMAR"]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "participates in a prerequisite cycle")
    }

    @Test
    fun `a fill_blank without a skill tag fails`() {
        val dir = writeValidBundle()
        dir.resolve("exercises.json").writeText(
            """
            {"contentVersion": 1, "exercises": [
              {"id": "l1.ex.01", "lessonId": "l1", "type": "fill_blank", "order": 1, "difficulty": 2,
               "sentence": "I ___ a student.", "accepted": ["am"], "explanationFa": "توضیح"}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "fill_blank must declare skill")
    }

    @Test
    fun `an exercise without an authored difficulty fails`() {
        // The selector raises or lowers the level with this number; a missing value would
        // silently fall back to the middle, which is adaptation nobody authored.
        val dir = writeValidBundle()
        dir.resolve("exercises.json").writeText(
            """
            {"contentVersion": 1, "exercises": [
              {"id": "l1.ex.01", "lessonId": "l1", "type": "multiple_choice", "order": 1,
               "question": "Which one?", "options": ["a", "b", "c", "d"], "correctIndex": 0,
               "explanationFa": "توضیح"}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "difficulty is required")
    }

    @Test
    fun `a difficulty outside the authored scale fails`() {
        val dir = writeValidBundle()
        dir.resolve("exercises.json").writeText(
            """
            {"contentVersion": 1, "exercises": [
              {"id": "l1.ex.01", "lessonId": "l1", "type": "multiple_choice", "order": 1, "difficulty": 4,
               "question": "Which one?", "options": ["a", "b", "c", "d"], "correctIndex": 0,
               "explanationFa": "توضیح"}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "outside 1..3")
    }

    @Test
    fun `every bundled exercise carries a difficulty its own level allows`() {
        // The scale is relative to the lesson's level, so a level bounds it: A1/A2 has
        // no hard item, C1/C2 has no first encounter. Checked on the shipped bundle, not
        // on the seed — a hand edit is exactly what this rule must catch.
        val dir = contentDir()
        val lessonsJson = org.json.JSONObject(dir.resolve("lessons.json").readText()).getJSONArray("lessons")
        val levelByLesson = (0 until lessonsJson.length()).associate {
            val lesson = lessonsJson.getJSONObject(it)
            lesson.getString("id") to lesson.getString("level")
        }
        val exercises = org.json.JSONObject(dir.resolve("exercises.json").readText()).getJSONArray("exercises")
        val wrong = mutableListOf<String>()
        for (i in 0 until exercises.length()) {
            val exercise = exercises.getJSONObject(i)
            val level = levelByLesson[exercise.getString("lessonId")] ?: continue
            val floor = if (level == "C1" || level == "C2") 2 else 1
            val ceiling = if (level == "A1" || level == "A2") 2 else 3
            val difficulty = exercise.optInt("difficulty", 0)
            if (difficulty !in floor..ceiling) {
                wrong += "${exercise.getString("id")}: $level → $difficulty"
            }
        }
        assertTrue(
            "difficulty must sit inside its own level's band (A1/A2 ≤ 2, C1/C2 ≥ 2): ${wrong.take(10)}",
            wrong.isEmpty(),
        )
    }

    @Test
    fun `a typed placement item is held to the lesson exercise rules`() {
        val dir = writeValidBundle()
        dir.resolve("placement.json").writeText(
            """
            {"contentVersion": 1, "questions": [
              {"id": "placement.t01", "type": "fill_blank", "level": "A1",
               "sentence": "I ___ here.", "accepted": [], "skill": "GRAMMAR"}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "no accepted answers")
    }

    @Test
    fun `an audio question cannot enter placement`() {
        val dir = writeValidBundle()
        dir.resolve("placement.json").writeText(
            """
            {"contentVersion": 1, "questions": [
              {"id": "placement.q01", "type": "listening", "level": "A1",
               "question": "Listen", "text": "hello", "accepted": ["hello"],
               "options": ["a", "b", "c", "d"], "correctIndex": 0, "skill": "LISTENING"}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "not answerable here")
    }

    @Test
    fun `a lesson with no content fails coverage`() {
        val dir = writeValidBundle()
        dir.resolve("lessons.json").writeText(
            """
            {"contentVersion": 1, "lessons": [
              {"id": "l1", "level": "A1", "title": "T", "titleFa": "ت", "topic": "greetings",
               "order": 1, "difficulty": 2, "estimatedMinutes": 5, "practiceGoal": "قول سلام"},
              {"id": "l2", "level": "A1", "title": "T2", "titleFa": "ت۲", "topic": "numbers",
               "order": 2, "difficulty": 2, "estimatedMinutes": 5, "practiceGoal": "عددها"}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "lesson has no exercises", "lesson has no vocabulary", "no knowledge item teaches this lesson")
    }

    // --- Phase 3: the semantic rules -------------------------------------

    /**
     * Swaps the fixture's one choice item for [json] (one or more items), keeping the
     * four dialogue turns the coverage rule requires. Injecting into the written bundle
     * keeps each fixture to the rule it breaks.
     */
    private fun replaceFirstExercise(dir: File, json: String) {
        val file = dir.resolve("exercises.json")
        val original = file.readText()
        val start = original.indexOf("{\"id\": \"l1.ex.01\"")
        val end = original.indexOf("}, ", start).let {
            if (it >= 0) it + 1 else original.indexOf("},\n", start) + 1
        }
        require(start >= 0 && end > start) { "fixture exercise not found" }
        file.writeText(original.substring(0, start) + json + original.substring(end))
    }

    @Test
    fun `an accepted model under the item's own word floor fails`() {
        val dir = writeValidBundle()
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "sentence_production", "order": 6, "difficulty": 2, "prompt": "این جمله را بنویس.", "mustUse": ["evidence"], "minWords": 6, "accepted": ["the evidence holds"], "skill": "WRITING", "explanationFa": "توضیح"}""",
        )
        assertFails(dir, "under minWords 6")
    }

    @Test
    fun `a listening item whose accepted answers ignore the spoken text fails`() {
        val dir = writeValidBundle()
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "listening", "order": 6, "difficulty": 2, "text": "Close the door.", "accepted": ["shut the door"], "skill": "LISTENING", "explanationFa": "توضیح"}""",
        )
        assertFails(dir, "no accepted answer matches the spoken text")
    }

    @Test
    fun `a question about the audio that accepts the transcript fails`() {
        // The P0 finding, as a gate: a listening item that asks a question about the line
        // but still accepts the line itself can be passed by copying the transcript, so it
        // measures transcription and calls it comprehension.
        val dir = writeValidBundle()
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "listening", "order": 6, "difficulty": 2, "text": "Close the door.", "questionFa": "چه چیزی را ببندد؟", "accepted": ["close the door"], "skill": "LISTENING", "explanationFa": "توضیح"}""",
        )
        assertFails(dir, "accepts the transcript")
    }

    @Test
    fun `the same item with the answer to the question passes`() {
        // The other half of the rule: an answer that is NOT the transcript is what a
        // comprehension item is allowed to accept.
        val dir = writeValidBundle()
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "listening", "order": 6, "difficulty": 2, "text": "Close the door.", "questionFa": "چه چیزی را ببندد؟", "accepted": ["door"], "skill": "LISTENING", "explanationFa": "توضیح"}""",
        )
        val report = ContentValidator.validate(dir)
        assertTrue(
            "an answer to the question is not a transcript: ${report.errors}",
            report.errors.none { it.contains("accepts the transcript") || it.contains("matches the spoken text") },
        )
    }

    @Test
    fun `a hyphen and a number are the same answer`() {
        val dir = writeValidBundle()
        // "twenty-six" vs "twenty six" must not be a finding: the rule compares the
        // sentence, not its punctuation.
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "listening", "order": 6, "difficulty": 2, "text": "The alphabet has twenty-six letters.", "accepted": ["the alphabet has twenty six letters"], "skill": "LISTENING", "explanationFa": "توضیح"}""",
        )
        val report = ContentValidator.validate(dir)
        assertTrue(
            "a hyphenated word and its spaced form are the same answer: ${report.errors}",
            report.errors.none { it.contains("no accepted answer matches") },
        )
    }

    @Test
    fun `a question that already contains its own answer fails`() {
        val dir = writeValidBundle()
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "multiple_choice", "order": 6, "difficulty": 2, "question": "Which word is right?", "options": ["right", "left", "up", "down"], "correctIndex": 0, "skill": "VOCABULARY", "explanationFa": "توضیح"}""",
        )
        assertFails(dir, "question already contains the correct option")
    }

    @Test
    fun `the same recall question twice in the bundle fails`() {
        val dir = writeValidBundle()
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "word_recall", "order": 6, "difficulty": 2, "prompt": "سرفه", "accepted": ["cough"], "skill": "VOCABULARY", "explanationFa": "توضیح"},""" +
                """{"id": "l1.ex.02", "lessonId": "l1", "type": "word_recall", "order": 7, "difficulty": 2, "prompt": "سرفه", "accepted": ["cough"], "skill": "VOCABULARY", "explanationFa": "توضیح"}""",
        )
        assertFails(dir, "the same recall question is asked twice")
    }

    @Test
    fun `one entry cannot ship the same example twice`() {
        val dir = writeValidBundle()
        dir.resolve("vocabulary.json").writeText(
            """
            {"contentVersion": 1, "vocabulary": [
              {"id": "l1.word.hello", "lessonId": "l1", "word": "hello", "translation": "سلام",
               "level": "A1",
               "examples": [
                 {"en": "Hello there.", "fa": "سلام."},
                 {"en": "Hello there.", "fa": "سلام."}
               ]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "repeats an earlier example of the same word")
    }

    @Test
    fun `the same word cannot show the same example at two levels`() {
        val dir = writeValidBundle()
        // Two lessons, two entries for "menu", one sentence: the A2 entry exists to show
        // a harder context, so reusing the A1 sentence leaves that slot empty.
        dir.resolve("vocabulary.json").writeText(
            """
            {"contentVersion": 1, "vocabulary": [
              {"id": "l1.word.menu", "lessonId": "l1", "word": "menu", "translation": "منو",
               "level": "A1",
               "examples": [
                 {"en": "Can I see the menu, please?", "fa": "می‌شود منو را ببینم؟"},
                 {"en": "The menu is on the table.", "fa": "منو روی میز است."}
               ]},
              {"id": "l1.word.dish", "lessonId": "l1", "word": "dish", "translation": "غذا",
               "level": "A1",
               "examples": [
                 {"en": "This dish is hot.", "fa": "این غذا تند است."},
                 {"en": "The dish costs ten dollars.", "fa": "این غذا ده دالر است."}
               ]},
              {"id": "l1.word.menu2", "lessonId": "l1", "word": "menu", "translation": "منو",
               "level": "A2",
               "examples": [
                 {"en": "Can I see the menu, please?", "fa": "می‌شود منو را ببینم؟"},
                 {"en": "The menu lists the drinks.", "fa": "منو نوشیدنی‌ها را دارد."}
               ]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "repeats the one in l1.word.menu for the same word")
    }

    @Test
    fun `one item shipped in two lessons fails`() {
        val dir = writeValidBundle()
        replaceFirstExercise(
            dir,
            """{"id": "l1.ex.01", "lessonId": "l1", "type": "multiple_choice", "order": 6, "difficulty": 2, "question": "Where is the cat?", "options": ["on the mat", "in the box", "under the bed", "by the door"], "correctIndex": 0, "skill": "VOCABULARY", "explanationFa": "توضیح"},""" +
                """{"id": "l1.ex.02", "lessonId": "l1", "type": "multiple_choice", "order": 7, "difficulty": 2, "question": "Where is the cat?", "options": ["on the mat", "in the box", "under the bed", "by the door"], "correctIndex": 0, "skill": "VOCABULARY", "explanationFa": "توضیح"}""",
        )
        assertFails(dir, "the same item is shipped 2 times")
    }

    @Test
    fun `a word claimed by two vocabulary nodes of one lesson fails`() {
        // Three real lessons own two vocabulary nodes each, and a card is one word:
        // both nodes claiming it is the double credit `itemsForCard` exists to prevent.
        val dir = writeValidBundle()
        dir.resolve("knowledge.json").writeText(
            """
            {"contentVersion": 1, "knowledge": [
              {"id": "v1", "type": "VOCABULARY", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["VOCABULARY"], "words": ["hello"]},
              {"id": "v2", "type": "VOCABULARY", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["VOCABULARY"], "words": ["hello"]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "\"hello\" is claimed by [v1, v2]")
    }

    @Test
    fun `a word no vocabulary node of its lesson claims fails`() {
        // The other failure: the card is graded and moves nothing, which is what the
        // lesson's node list is for. A wrong `words` list fails here rather than on a
        // learner's review screen.
        val dir = writeValidBundle()
        dir.resolve("knowledge.json").writeText(
            """
            {"contentVersion": 1, "knowledge": [
              {"id": "v1", "type": "VOCABULARY", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["VOCABULARY"]},
              {"id": "v2", "type": "VOCABULARY", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["VOCABULARY"]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "\"hello\" belongs to no vocabulary node")
    }

    @Test
    fun `a node naming a word its lessons do not ship fails`() {
        val dir = writeValidBundle()
        dir.resolve("knowledge.json").writeText(
            """
            {"contentVersion": 1, "knowledge": [
              {"id": "v1", "type": "VOCABULARY", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["VOCABULARY"],
               "words": ["hello", "goodbye"]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "word \"goodbye\" is not shipped by any lesson")
    }

    @Test
    fun `a grammar node naming words fails`() {
        val dir = writeValidBundle()
        dir.resolve("knowledge.json").writeText(
            """
            {"contentVersion": 1, "knowledge": [
              {"id": "k1", "type": "GRAMMAR", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["GRAMMAR"], "words": ["hello"]},
              {"id": "v1", "type": "VOCABULARY", "level": "A1", "title": "T", "titleFa": "ت",
               "prerequisites": [], "lessons": ["l1"], "skills": ["VOCABULARY"], "words": ["hello"]}
            ]}
            """.trimIndent(),
        )
        assertFails(dir, "only a VOCABULARY node names words")
    }
}
