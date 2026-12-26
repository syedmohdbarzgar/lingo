package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.domain.engine.AdaptiveLearningPlanner
import org.token.english.domain.engine.ClassifiedAnswer
import org.token.english.domain.engine.DefaultKnowledgeEngine
import org.token.english.domain.engine.DefaultKnowledgeGraph
import org.token.english.domain.engine.KnowledgeGates
import org.token.english.domain.engine.MissCategory
import org.token.english.domain.engine.MissProfile
import org.token.english.domain.engine.MissTaxonomy
import org.token.english.domain.engine.PrerequisiteEngine
import org.token.english.domain.model.ExerciseFormat
import org.token.english.domain.model.KnowledgeItem
import org.token.english.domain.model.KnowledgeState
import org.token.english.domain.model.KnowledgeType
import org.token.english.domain.model.LearningActionType
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.Skill

/**
 * The planner is the product (audit §5/§21): it turns learner state into an ordered,
 * justified "study this now". These tests cover the four simulated learners from
 * audit §18 so the *decisions* are proven before any surface renders them.
 */
class AdaptiveLearningPlannerTest {

    private fun item(
        id: String,
        prerequisites: List<String> = emptyList(),
        skills: List<Skill> = listOf(Skill.GRAMMAR),
    ) = KnowledgeItem(
        id = id,
        type = KnowledgeType.GRAMMAR,
        title = id,
        titleFa = id,
        level = LearningLevel.A1,
        prerequisites = prerequisites,
        lessonIds = listOf("l1"),
        skills = skills,
    )

    private val hour = 3_600_000L

    /**
     * A node the learner has answered: strong mastery **plus** the evidence the gate now
     * asks for — three in a row, two formats, and a retest a day after the first hit.
     * Defaults describe a secured node so a test can say `0.9f` and mean "known"; the
     * gates themselves are tested over their edges in `KnowledgeEngineTest`.
     */
    private fun state(
        itemId: String,
        mastery: Float,
        firstCorrectAt: Long? = 0L,
        lastReviewedAt: Long? = firstCorrectAt?.plus(25 * hour),
        consecutiveCorrect: Int = 3,
        formats: List<ExerciseFormat> = listOf(
            ExerciseFormat.MULTIPLE_CHOICE,
            ExerciseFormat.FILL_BLANK,
        ),
    ) = KnowledgeState(
        itemId = itemId,
        mastery = mastery,
        exposureCount = 1,
        consecutiveCorrect = consecutiveCorrect,
        consecutiveIncorrect = 0,
        intervalDays = 0,
        easeFactor = 2.5f,
        repetitions = 0,
        lapses = 0,
        lastReviewedAt = lastReviewedAt,
        nextReviewAt = 0L,
        firstCorrectAt = firstCorrectAt,
        distinctTypesCorrect = formats.fold(0) { acc, f -> acc or f.bit },
    )

    // a (root) → b → c, d independent root
    private val graph = DefaultKnowledgeGraph(
        listOf(item("c", listOf("b")), item("a"), item("b", listOf("a")), item("d")),
    )
    private val planner = AdaptiveLearningPlanner(graph, PrerequisiteEngine(graph))

    /**
     * @param now the planner's clock. Defaults to "well after every state in these
     *   tests", so a node that owes a retest is due for it unless a test says otherwise.
     */
    private fun plan(
        states: List<KnowledgeState> = emptyList(),
        due: Int = 0,
        focus: List<KnowledgeItem> = emptyList(),
        todayStudySeconds: Long = 0L,
        now: Long = 30 * hour,
        missProfile: MissProfile? = null,
    ) = planner.plan(
        states = states,
        dueReviewCount = due,
        focusItems = focus,
        targetMinutes = 15,
        todayStudySeconds = todayStudySeconds,
        now = now,
        missProfile = missProfile,
    )

    /** A profile built through the real fold, so these tests read the same window logic. */
    private fun mix(misses: Int, category: MissCategory, hits: Int = 0): MissProfile? =
        MissTaxonomy.profile(
            buildList {
                repeat(misses) { add(ClassifiedAnswer(category, correct = false, at = 0L)) }
                repeat(hits) { add(ClassifiedAnswer(category, correct = true, at = 0L)) }
            },
        )

    // --- scenario 4: good knowledge, long absence ------------------------------

    @Test
    fun `due reviews always lead the day`() {
        val decision = plan(
            states = listOf(state("a", 0.9f)),
            due = 12,
            focus = listOf(item("b", listOf("a"))),
        )
        assertEquals(LearningActionType.REVIEW, decision.actions.first().type)
        assertEquals(12, decision.dueReviewCount)
        // Persian digits in UI copy (design audit, item 4): the reason reads «۱۲ ...».
        assertTrue(decision.actions.first().reasonFa.contains(org.token.english.core.common.persianDigits(12)))
    }

    @Test
    fun `no due cards means no review block`() {
        val decision = plan(due = 0, focus = listOf(item("a")))
        assertTrue(decision.actions.none { it.type == LearningActionType.REVIEW })
    }

    // --- budget: a spent day ---------------------------------------------------

    @Test
    fun `a met daily goal collapses the plan to the review block alone`() {
        // Checklist B-2: once today's target is spent, nothing else fits the budget —
        // the plan is the review block (retention is never dropped for budget) and
        // nothing more, even with a weak node in the focus lesson.
        val decision = plan(
            states = listOf(state("a", 0.2f), state("b", 0.9f)),
            due = 3,
            focus = listOf(item("a")),
            todayStudySeconds = 15 * 60L,
        )
        assertEquals(listOf(LearningActionType.REVIEW), decision.actions.map { it.type })
        assertEquals("no budget is left to spend", 0, decision.remainingMinutes)
    }

    @Test
    fun `a met goal with nothing due leaves the plan empty rather than inventing work`() {
        val decision = plan(todayStudySeconds = 15 * 60L)
        assertTrue(decision.actions.isEmpty())
    }

    // --- scenario 1: always correct -------------------------------------------

    @Test
    fun `a fully strong focus lesson opens a new unlocked unit`() {
        val decision = plan(
            states = listOf(state("a", 0.9f), state("b", 0.9f), state("c", 0.9f)),
            focus = listOf(item("c", listOf("b"))),
        )
        // c needs no practice, so the planner advances to the next unlocked root.
        assertEquals(listOf(LearningActionType.LEARN), decision.actions.map { it.type })
        assertEquals("d", decision.actions.first().itemId)
    }

    @Test
    fun `a strong number with no recorded answer is still practised`() {
        // The planner reads KnowledgeGates.isSecured, not the float: a stored mastery
        // that never came from an answer is not evidence (checklist 2.1), so the node
        // keeps its practice slot instead of counting as secured.
        val decision = plan(
            states = listOf(state("a", 0.9f), state("b", 0.9f, firstCorrectAt = null)),
            focus = listOf(item("b", listOf("a"))),
        )
        assertEquals(listOf(LearningActionType.PRACTISE), decision.actions.map { it.type })
        assertEquals("b", decision.actions.first().itemId)
    }

    // --- a strong node that owes a retest (checklist 3, chapter 1) ------------

    @Test
    fun `a strong node answered moments ago is not sent back into the same drill`() {
        // Seven correct answers in one sitting cross the mastery bar without ever
        // testing a delayed recall. Asking for more today would re-run what the learner
        // just passed, so the plan leaves the node alone until the delay is up.
        val decision = plan(
            states = listOf(
                state(
                    itemId = "a",
                    mastery = 0.9f,
                    firstCorrectAt = 0L,
                    lastReviewedAt = 1 * hour,
                    consecutiveCorrect = 7,
                    formats = listOf(ExerciseFormat.MULTIPLE_CHOICE),
                ),
            ),
            focus = listOf(item("a")),
            now = 2 * hour,
        )
        // The day is not empty (an unrelated unlocked unit may still be offered); what
        // matters is that the waiting node is not sent back into scrutiny today.
        assertTrue(
            "no action for a node that has not had time to be retested",
            decision.actions.none { it.itemId == "a" },
        )
    }

    @Test
    fun `a strong node whose retest delay has passed gets a retest action`() {
        val decision = plan(
            states = listOf(
                state(
                    itemId = "a",
                    mastery = 0.9f,
                    firstCorrectAt = 0L,
                    lastReviewedAt = 1 * hour,
                    consecutiveCorrect = 7,
                    formats = listOf(ExerciseFormat.MULTIPLE_CHOICE),
                ),
            ),
            focus = listOf(item("a")),
            now = 40 * hour,
        )
        assertEquals(listOf(LearningActionType.RETEST), decision.actions.map { it.type })
        val retest = decision.actions.first()
        assertEquals("a", retest.itemId)
        assertEquals("the session runs in the node's lesson", "l1", retest.lessonId)
        assertEquals("بازآزمایی برای تثبیت", retest.reasonFa)
        assertEquals(AdaptiveLearningPlanner.RETEST_MINUTES, retest.estimatedMinutes)
    }

    @Test
    fun `the day after a same-sitting streak is a retest, and passing it opens the next unit`() {
        // The whole chapter in one story (checklist 3, chapter 1), with a real engine
        // and an injected clock: the streak is not enough on the day it happened, the
        // node waits for the next day, then a retest in a second format secures it and
        // the dependent unit becomes learnable.
        val engine = DefaultKnowledgeEngine()
        val day = 24 * hour

        var known = engine.applyAttempt("a", null, true, 0L, ExerciseFormat.MULTIPLE_CHOICE)
        repeat(7) { i ->
            known = engine.applyAttempt("a", known, true, 1_000L * (i + 1), ExerciseFormat.MULTIPLE_CHOICE)
        }
        assertFalse("eight quick hits are still one shape on one day", KnowledgeGates.isSecured(known))

        // Same day: nothing to do about it yet.
        val sameDay = plan(states = listOf(known), focus = listOf(item("a")), now = 2 * hour)
        assertTrue(sameDay.actions.none { it.itemId == "a" })

        // The next day: the engine asks for the retest instead of more of the same.
        val nextDay = plan(states = listOf(known), focus = listOf(item("a")), now = day)
        assertEquals(listOf(LearningActionType.RETEST), nextDay.actions.map { it.type })

        // Passing it in a second format is what the gate was waiting for.
        var retested = engine.applyAttempt("a", known, true, day, ExerciseFormat.FILL_BLANK)
        retested = engine.applyAttempt("a", retested, true, day + 1_000L, ExerciseFormat.FILL_BLANK)
        assertTrue("a delayed retest in a second format secures the node", KnowledgeGates.isSecured(retested))

        // …and the plan moves on to the unit it was blocking.
        val after = plan(states = listOf(retested), focus = listOf(item("b", listOf("a"))), now = day + 2 * hour)
        assertEquals(listOf(LearningActionType.LEARN), after.actions.map { it.type })
        assertEquals("b", after.actions.first().itemId)
    }

    @Test
    fun `a retest does not also open a new unit on the same day`() {
        val decision = plan(
            states = listOf(
                state(
                    itemId = "a",
                    mastery = 0.9f,
                    firstCorrectAt = 0L,
                    lastReviewedAt = 1 * hour,
                    consecutiveCorrect = 7,
                    formats = listOf(ExerciseFormat.MULTIPLE_CHOICE),
                ),
            ),
            focus = listOf(item("a")),
            now = 40 * hour,
        )
        assertEquals(
            "the day is about finishing what is nearly known",
            listOf(LearningActionType.RETEST),
            decision.actions.map { it.type },
        )
    }

    @Test
    fun `an unseen focus node is simply learned`() {
        val decision = plan(states = listOf(state("a", 0.9f)), focus = listOf(item("b", listOf("a"))))
        assertEquals(listOf(LearningActionType.LEARN), decision.actions.map { it.type })
        assertEquals("b", decision.actions.first().itemId)
    }

    // --- scenario 2: always wrong → prerequisite check + remediation ----------

    @Test
    fun `a weak prerequisite is remediated before the dependent node`() {
        val decision = plan(
            states = listOf(state("a", 0.2f)),
            focus = listOf(item("b", listOf("a"))),
        )
        assertEquals(listOf(LearningActionType.REMEDIATE), decision.actions.map { it.type })
        assertEquals("a", decision.actions.first().itemId)
        assertTrue("the reason names the dependent node", decision.actions.first().reasonFa.contains("b"))
    }

    @Test
    fun `an unseen prerequisite is started before the dependent node`() {
        val decision = plan(states = emptyList(), focus = listOf(item("b", listOf("a"))))
        assertEquals(LearningActionType.REMEDIATE, decision.actions.first().type)
        assertEquals("a", decision.actions.first().itemId)
    }

    @Test
    fun `remediation outranks a new unit in the same plan`() {
        val decision = plan(
            states = listOf(state("a", 0.2f)),
            focus = listOf(item("b", listOf("a")), item("d")),
        )
        val ordered = decision.actions.map { it.type }
        assertEquals(
            "remediate first, then learn",
            listOf(LearningActionType.REMEDIATE, LearningActionType.LEARN),
            ordered,
        )
    }

    // --- scenario 3: good recognition, shaky consolidation --------------------

    @Test
    fun `a met but not strong focus node is practised`() {
        val decision = plan(
            states = listOf(state("a", 0.9f), state("b", 0.55f)),
            focus = listOf(item("b", listOf("a"))),
        )
        assertEquals(listOf(LearningActionType.PRACTISE), decision.actions.map { it.type })
        assertEquals("b", decision.actions.first().itemId)
    }

    // --- determinism, caps and empties ----------------------------------------

    @Test
    fun `the plan is deterministic and never exceeds the action cap`() {
        val states = List(10) { state("n$it", 0.1f) }
        val focus = List(10) { item("n$it") }
        val a = plan(states = states, due = 3, focus = focus)
        val b = plan(states = states, due = 3, focus = focus)
        assertEquals(a, b)
        assertTrue(a.actions.size <= AdaptiveLearningPlanner.MAX_ACTIONS)
    }

    @Test
    fun `a brand new learner is offered the first unlocked root`() {
        val decision = plan()
        assertEquals(listOf(LearningActionType.LEARN), decision.actions.map { it.type })
        assertEquals("a", decision.actions.first().itemId)
        assertEquals(0, decision.dueReviewCount)
    }

    @Test
    fun `the same prerequisite is not remediated twice for two dependents`() {
        val shared = DefaultKnowledgeGraph(
            listOf(item("p"), item("x", listOf("p")), item("y", listOf("p"))),
        )
        val p = AdaptiveLearningPlanner(shared, PrerequisiteEngine(shared))
        val decision = p.plan(
            states = emptyList(),
            dueReviewCount = 0,
            focusItems = listOf(item("x", listOf("p")), item("y", listOf("p"))),
            targetMinutes = 15,
            todayStudySeconds = 0L,
            now = 30 * hour,
        )
        assertFalse(decision.actions.isEmpty())
        assertEquals(
            "one remediation for the shared prerequisite",
            1,
            decision.actions.count { it.type == LearningActionType.REMEDIATE },
        )
    }

    // --- time budget (checklist B-2) -----------------------------------------

    @Test
    fun `a large review block is kept and its estimate capped`() {
        // 30 due cards would estimate 30 minutes against a 10-minute target: the
        // old per-action filter dropped the whole block. It must survive, capped
        // at half the target, so the rest of the day still has a slot.
        val decision = planner.plan(
            states = emptyList(),
            dueReviewCount = 30,
            focusItems = listOf(item("a")),
            targetMinutes = 10,
            todayStudySeconds = 0L,
            now = 30 * hour,
        )
        val review = decision.actions.first()
        assertEquals(LearningActionType.REVIEW, review.type)
        assertEquals(30, decision.dueReviewCount)
        assertTrue(
            "review estimate is capped at half the target, was ${review.estimatedMinutes}",
            review.estimatedMinutes <= 5,
        )
        assertTrue(
            "a lesson still fits after the capped review block",
            decision.actions.any { it.type != LearningActionType.REVIEW },
        )
    }

    @Test
    fun `the plan never exceeds the user's daily target`() {
        // The invariant across every combination of target, backlog and time
        // already spent (P0: the day must never be planned longer than its goal).
        val focus = listOf(item("a"), item("d"))
        val states = listOf(state("a", 0.1f), state("d", 0.1f))
        for (target in listOf(1, 2, 5, 8, 10, 15, 30, 60)) {
            for (due in listOf(0, 3, 30, 300)) {
                for (spentSeconds in listOf(0L, 61L, 300L, 600L, 3600L, 86_400L)) {
                    val decision = planner.plan(
                        states = states,
                        dueReviewCount = due,
                        focusItems = focus,
                        targetMinutes = target,
                        todayStudySeconds = spentSeconds,
                        now = 30 * hour,
                    )
                    assertTrue(
                        "target=$target due=$due spent=$spentSeconds planned " +
                            "${decision.estimatedTotalMinutes} minutes",
                        decision.estimatedTotalMinutes <= target,
                    )
                }
            }
        }
    }

    @Test
    fun `a partially spent minute already counts against the budget`() {
        // 61 seconds is two elapsed minutes, not one: rounding down would hand the
        // plan a minute the learner has already used.
        val decision = planner.plan(
            states = listOf(state("a", 0.1f)),
            dueReviewCount = 0,
            focusItems = listOf(item("a")),
            targetMinutes = 10,
            todayStudySeconds = 61L,
            now = 30 * hour,
        )
        assertEquals(
            "8 minutes of budget remain after 61s",
            8,
            decision.remainingMinutes + decision.estimatedTotalMinutes,
        )
    }

    @Test
    fun `review still leads the day once the goal is met`() {
        // todayStudySeconds already exceeds the target → availableMinutes == 0.
        // The day must not read as empty: retention work is still surfaced.
        val decision = planner.plan(
            states = emptyList(),
            dueReviewCount = 4,
            focusItems = listOf(item("a")),
            targetMinutes = 10,
            todayStudySeconds = 15 * 60L,
            now = 30 * hour,
        )
        assertEquals(listOf(LearningActionType.REVIEW), decision.actions.map { it.type })
        assertEquals(0, decision.remainingMinutes)
    }

    @Test
    fun `the plan stops at the first action that does not fit`() {
        // 12-minute target: review is capped to 5, then two 5-minute lessons fit
        // (10) and the third would overflow — the plan must end there, not skip it
        // for a cheaper later action.
        val focus = listOf(item("a"), item("d"))
        val decision = planner.plan(
            states = listOf(state("a", 0.1f), state("d", 0.1f)),
            dueReviewCount = 3,
            focusItems = focus,
            targetMinutes = 12,
            todayStudySeconds = 0L,
            now = 30 * hour,
        )
        assertEquals(LearningActionType.REVIEW, decision.actions.first().type)
        assertTrue(decision.actions.size <= 3)
        assertTrue(decision.estimatedTotalMinutes <= 12)
    }

    // --- roadmap: the miss mix steers, inside one priority ----------------------

    private val vocab = item("v", skills = listOf(Skill.VOCABULARY))
    private val grammarNode = item("g", skills = listOf(Skill.GRAMMAR))
    private val skillsGraph = DefaultKnowledgeGraph(listOf(grammarNode, vocab))
    private val skillsPlanner = AdaptiveLearningPlanner(skillsGraph, PrerequisiteEngine(skillsGraph))

    private fun twoSkillsPlan(missProfile: MissProfile?, due: Int = 0) = skillsPlanner.plan(
        states = listOf(state("g", 0.5f), state("v", 0.5f)),
        dueReviewCount = due,
        // Authored order puts the grammar node first, and so does the id tie-break.
        focusItems = listOf(grammarNode, vocab),
        targetMinutes = 15,
        todayStudySeconds = 0L,
        now = 30 * hour,
        missProfile = missProfile,
    )

    @Test
    fun `a vocabulary gap puts the vocabulary node first among equally urgent work`() {
        val steered = twoSkillsPlan(mix(misses = 4, category = MissCategory.VOCABULARY, hits = 1))
        val unsteered = twoSkillsPlan(null)

        assertEquals("0.5 mastery, so both are practice", unsteered.actions.map { it.itemId }, listOf("g", "v"))
        assertEquals(
            "the gap is the only thing separating two equally urgent actions",
            listOf("v", "g"),
            steered.actions.map { it.itemId },
        )
    }

    @Test
    fun `the promoted action names the gap, and no other action does`() {
        val decision = twoSkillsPlan(mix(misses = 4, category = MissCategory.VOCABULARY, hits = 1))
        val promoted = decision.actions.first { it.itemId == "v" }

        assertTrue(
            "the learner should read why this one moved up: ${promoted.reasonFa}",
            promoted.reasonFa.endsWith("ضعف اخیر: واژگان"),
        )
        assertEquals(1, decision.actions.count { it.reasonFa.contains("ضعف اخیر") })
    }

    @Test
    fun `a window with no miss in it steers nothing`() {
        // "Weakest" of a clean window is not a weakness: five right answers must leave
        // the plan exactly as the graph wrote it.
        val clean = twoSkillsPlan(mix(misses = 0, category = MissCategory.VOCABULARY, hits = 5))

        assertEquals(listOf("g", "v"), clean.actions.map { it.itemId })
        assertTrue(clean.actions.none { it.reasonFa.contains("ضعف اخیر") })
    }

    @Test
    fun `the mix orders the day only after the graph's urgency`() {
        // A due review block still leads and a broken prerequisite still outranks
        // practice: the mix decides the order *within* a priority, never across one.
        val decision = twoSkillsPlan(
            missProfile = mix(misses = 9, category = MissCategory.GRAMMAR),
            due = 6,
        )

        assertEquals(LearningActionType.REVIEW, decision.actions.first().type)
        assertTrue(decision.actions.drop(1).all { it.type == LearningActionType.PRACTISE })
    }
}
