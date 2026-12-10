package org.token.english

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.token.english.data.local.AppDatabase
import org.token.english.data.local.entity.LessonEntity
import org.token.english.data.repository.LessonRepositoryImpl
import org.token.english.data.repository.ProgressRepositoryImpl
import org.token.english.domain.engine.DefaultMasteryEngine
import org.token.english.domain.engine.LearnerStart
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.LessonAttempt

/**
 * A restored install is not a new install (`v15 §I-8/§I-9`), proven on real Room.
 *
 * The restore path is the one where the app can be wrong without crashing: Auto Backup restores
 * `english.db` and skips `datastore/`, so the learner's history arrives while the preferences that
 * describe it do not. Two reads decide what happens next — is there any learner evidence at all, and
 * which band did the learner finish? — and both are SQL, so they are checked against a real SQLite
 * engine rather than a fake that would answer however it was written to.
 *
 * What a JVM test cannot do is run Auto Backup itself; the device half (a real restore on a phone)
 * stays in `docs/testing.md`.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RestoreRecoveryTest {

    private lateinit var db: AppDatabase
    private lateinit var progress: ProgressRepositoryImpl
    private lateinit var lessons: LessonRepositoryImpl

    private val now = 1_760_000_000_000L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        progress = ProgressRepositoryImpl(
            contentDao = db.contentDao(),
            reviewDao = db.reviewDao(),
            progressDao = db.progressDao(),
            masteryEngine = DefaultMasteryEngine(),
            database = db,
        )
        lessons = LessonRepositoryImpl(db.contentDao(), db.reviewDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a fresh database holds no learner evidence`() = runBlocking {
        // The content tables are seeded on every install and are not evidence: a phone nobody has
        // used still gets the whole bundle.
        seedLessons("a1.test.01" to "A1")

        assertFalse("content is not a learner", progress.hasLearnerData())
        assertTrue(lessons.completedLevels().isEmpty())
        assertTrue(
            "a new install is still greeted by the intro",
            LearnerStart.needsIntro(firstLaunchFlag = true, hasLearnerData = progress.hasLearnerData()),
        )
    }

    @Test
    fun `one restored answer makes the install restored, not new`() = runBlocking {
        seedLessons("a1.test.01" to "A1")
        lessons.recordAttempt(
            LessonAttempt(
                lessonId = "a1.test.01",
                stageId = "teach",
                exerciseId = "a1.test.01.ex.01",
                answer = "hello",
                correct = true,
                at = now,
            ),
        )

        assertTrue("answer history is learner evidence", progress.hasLearnerData())
        assertFalse(
            "a learner with history must not be walked through onboarding again",
            LearnerStart.needsIntro(firstLaunchFlag = true, hasLearnerData = progress.hasLearnerData()),
        )
    }

    @Test
    fun `the resume band comes from finished lessons only`() = runBlocking {
        seedLessons("a1.test.01" to "A1", "b1.test.01" to "B1", "b2.test.01" to "B2")

        db.contentDao().ensureLessonState("a1.test.01")
        db.contentDao().markLessonCompleted("a1.test.01", now)
        db.contentDao().ensureLessonState("b1.test.01")
        db.contentDao().markLessonCompleted("b1.test.01", now)
        // Opened and left: a lesson nobody finished is not evidence of a band.
        db.contentDao().ensureLessonState("b2.test.01")

        assertEquals(setOf(LearningLevel.A1, LearningLevel.B1), lessons.completedLevels())
        assertEquals(
            "the restored learner resumes at the furthest level they actually finished",
            LearningLevel.B1,
            LearnerStart.resumeLevel(lessons.completedLevels()),
        )
    }

    /** One content write, the same shape the seeder uses (`replaceContent` is one transaction). */
    private suspend fun seedLessons(vararg idAndLevel: Pair<String, String>) {
        db.contentDao().replaceContent(
            lessons = idAndLevel.mapIndexed { index, (id, level) ->
                LessonEntity(
                    id = id,
                    level = level,
                    title = "Lesson $id",
                    titleFa = "درس $id",
                    topic = "test",
                    estimatedMinutes = 10,
                    orderIndex = index,
                    grammarTipFa = null,
                )
            },
            vocabulary = emptyList(),
            exercises = emptyList(),
            knowledge = emptyList(),
        )
    }
}
