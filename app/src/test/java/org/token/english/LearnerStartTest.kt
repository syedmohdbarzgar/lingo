package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.domain.engine.LearnerStart
import org.token.english.domain.model.LearningLevel

/**
 * The restore decision (`v15 §I-8/§I-9`), as a rule a screen cannot state for itself.
 *
 * Auto Backup carries the database and not the settings file, so `isFirstLaunch` is a *missing key*
 * on a restored phone, not a statement about the learner. The rule has to hold from both ends: never
 * greet a restored learner with the intro (the placement test it leads to folds fresh answers into
 * the restored skill meters), and never skip the intro on an install that holds nothing.
 *
 * The band half is the same story from the other side — the chosen CEFR level lives in the same
 * excluded file, so a restored B2 learner would resume on the A1 shelf unless the finished lessons
 * are read as evidence.
 */
class LearnerStartTest {

    @Test
    fun `a first launch with nothing learned opens the intro`() {
        assertTrue(LearnerStart.needsIntro(firstLaunchFlag = true, hasLearnerData = false))
    }

    @Test
    fun `a restored install does not open the intro again`() {
        // The bug this rule exists for: the flag says first launch, the database says "hundreds of
        // answers". The database wins.
        assertFalse(LearnerStart.needsIntro(firstLaunchFlag = true, hasLearnerData = true))
    }

    @Test
    fun `an install that already finished onboarding never sees it again`() {
        assertFalse(LearnerStart.needsIntro(firstLaunchFlag = false, hasLearnerData = false))
        assertFalse(LearnerStart.needsIntro(firstLaunchFlag = false, hasLearnerData = true))
    }

    @Test
    fun `the resume band is the furthest finished level`() {
        assertEquals(
            LearningLevel.B2,
            LearnerStart.resumeLevel(listOf(LearningLevel.A1, LearningLevel.B2, LearningLevel.A2)),
        )
        assertEquals(LearningLevel.C1, LearnerStart.resumeLevel(listOf(LearningLevel.A1, LearningLevel.C1)))
        assertEquals(LearningLevel.A2, LearnerStart.resumeLevel(listOf(LearningLevel.A2)))
    }

    @Test
    fun `nothing finished means no band to infer`() {
        assertNull(
            "an install with no finished lesson must keep the stored band, not invent one",
            LearnerStart.resumeLevel(emptyList()),
        )
    }

    /**
     * `maxOrNull()` above is CEFR order only because the enum is declared in it. That is an
     * assumption one refactor (a display order, an alphabetical re-sort) would quietly break — and
     * the symptom would be a restored learner resuming in the wrong band, which no other test can
     * see.
     */
    @Test
    fun `the level enum is declared in cefr order`() {
        assertEquals(
            listOf("A1", "A2", "B1", "B2", "C1", "C2"),
            LearningLevel.entries.map { it.name },
        )
    }
}
