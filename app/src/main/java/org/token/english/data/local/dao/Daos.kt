package org.token.english.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.token.english.data.local.entity.ConversationDoneEntity
import org.token.english.data.local.entity.DimensionMasteryEntity
import org.token.english.data.local.entity.ExerciseEntity
import org.token.english.data.local.entity.KnowledgeItemEntity
import org.token.english.data.local.entity.KnowledgeStateEntity
import org.token.english.data.local.entity.LessonEntity
import org.token.english.data.local.entity.LessonStateEntity
import org.token.english.data.local.entity.ReviewAttemptEntity
import org.token.english.data.local.entity.ReviewItemEntity
import org.token.english.data.local.entity.LessonAttemptEntity
import org.token.english.data.local.entity.QuestionAttemptEntity
import org.token.english.data.local.entity.SkillMasteryEntity
import org.token.english.data.local.entity.StudySessionEntity
import org.token.english.data.local.entity.VocabularyEntity

/** One-row aggregate behind [ReviewDao.observeAttemptAggregate]. */
data class AttemptAggregate(val total: Int, val correct: Int)

/**
 * Review totals per reviewed content type (P2 skill tracks). The skill a grade
 * exercised lives on the *item*, not the attempt row, so the count joins the two
 * rather than guessing which track a grade belongs to.
 */
data class AttemptsByContentType(val contentType: String, val total: Int, val correct: Int)

/**
 * One graded card joined to the kind of content it reviewed (miss taxonomy). The type
 * is nullable because the join is a LEFT join: a grade whose item has since left the
 * queue still happened and must not be dropped from the window.
 */
data class GradedCardRow(val timestamp: Long, val result: String, val contentType: String?)

@Dao
interface ContentDao {
    // Lessons
    @Query("SELECT * FROM lesson ORDER BY orderIndex ASC")
    fun observeLessons(): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lesson WHERE id = :id")
    suspend fun getLesson(id: String): LessonEntity?

    @Query("SELECT * FROM lesson_state")
    fun observeLessonStates(): Flow<List<LessonStateEntity>>

    @Query("SELECT COUNT(*) FROM lesson_state WHERE completed = 1")
    fun observeCompletedLessonCount(): Flow<Int>

    /**
     * The levels of the finished lessons, for a restored install's resume band (`v15 §I-9`).
     *
     * Joined rather than stored on `lesson_state`: the level is a property of the authored
     * lesson, and a content update that re-bands a lesson should move the answer with it.
     */
    @Query(
        "SELECT DISTINCT lesson.level FROM lesson " +
            "INNER JOIN lesson_state ON lesson_state.lessonId = lesson.id " +
            "WHERE lesson_state.completed = 1",
    )
    suspend fun completedLessonLevels(): List<String>

    @Query("INSERT OR IGNORE INTO lesson_state (lessonId, currentIndex, completed, completedAt) VALUES (:lessonId, 0, 0, NULL)")
    suspend fun ensureLessonState(lessonId: String)

    @Query("UPDATE lesson_state SET currentIndex = :index WHERE lessonId = :lessonId")
    suspend fun updateLessonIndex(lessonId: String, index: Int)

    @Query("UPDATE lesson_state SET completed = 1, completedAt = :at WHERE lessonId = :lessonId")
    suspend fun markLessonCompleted(lessonId: String, at: Long)

    @Query(
        "UPDATE lesson_state SET stage = :stage, completedStages = :completed, " +
            "skippedStages = :skipped, stageCompletedAt = :completedAt WHERE lessonId = :lessonId",
    )
    suspend fun updateLessonStage(
        lessonId: String,
        stage: String,
        completed: String,
        skipped: String,
        completedAt: String,
    )

    @Query("SELECT * FROM lesson_state WHERE lessonId = :lessonId")
    suspend fun getLessonState(lessonId: String): LessonStateEntity?

    // The learner's own answer history (Phase 2, Room v9): append-only, one row per
    // answer given, so a reopened step can resume on the first question it has no
    // answer for and the answers themselves outlive the process.
    @Insert
    suspend fun insertLessonAttempt(item: LessonAttemptEntity)

    @Query("SELECT * FROM lesson_attempt WHERE lessonId = :lessonId ORDER BY at ASC, id ASC")
    suspend fun getLessonAttempts(lessonId: String): List<LessonAttemptEntity>

    // The whole log, newest first, bounded by the caller (the miss taxonomy's window).
    // A full scan of `lesson_attempt` — tens of thousands of rows at most, no index —
    // which is what `docs/debt.md` already allows for single-screen reads.
    @Query("SELECT * FROM lesson_attempt ORDER BY at DESC, id DESC LIMIT :limit")
    suspend fun getRecentLessonAttempts(limit: Int): List<LessonAttemptEntity>

    @Query("DELETE FROM lesson_attempt")
    suspend fun clearLessonAttempts()

    // Vocabulary
    @Query("SELECT * FROM vocabulary ORDER BY word ASC")
    fun observeVocabulary(): Flow<List<VocabularyEntity>>

    @Query("SELECT * FROM vocabulary WHERE lessonId = :lessonId")
    suspend fun getVocabularyByLesson(lessonId: String): List<VocabularyEntity>

    @Query("SELECT * FROM vocabulary WHERE id = :id")
    suspend fun getVocabulary(id: String): VocabularyEntity?

    @Query("SELECT * FROM vocabulary WHERE word LIKE '%' || :query || '%' ESCAPE '\\' OR translation LIKE '%' || :query || '%' ESCAPE '\\'")
    suspend fun searchVocabulary(query: String): List<VocabularyEntity>

    @Query("SELECT COUNT(*) FROM vocabulary")
    suspend fun countVocabulary(): Int

    // Exercises
    @Query("SELECT * FROM exercise WHERE lessonId = :lessonId ORDER BY orderIndex ASC")
    suspend fun getExercises(lessonId: String): List<ExerciseEntity>

    /**
     * Lessons that ship a spoken dialogue. The lesson path needs to know *which*
     * lessons owe a conversation before it may move on — a lesson without a
     * dialogue can never hold the learner back.
     */
    @Query("SELECT DISTINCT lessonId FROM exercise WHERE type = 'speaking'")
    suspend fun lessonIdsWithDialogue(): List<String>

    // Knowledge graph
    @Query("SELECT * FROM knowledge_item ORDER BY id ASC")
    suspend fun getKnowledgeItems(): List<KnowledgeItemEntity>

    @Query("SELECT COUNT(*) FROM knowledge_item")
    suspend fun countKnowledgeItems(): Int

    // Content writes (seeding only)

    /**
     * Replaces all bundled content in ONE transaction — a crash mid-seed can
     * never leave the learner with a half-empty or mixed-version bundle.
     */
    @Transaction
    suspend fun replaceContent(
        lessons: List<LessonEntity>,
        vocabulary: List<VocabularyEntity>,
        exercises: List<ExerciseEntity>,
        knowledge: List<KnowledgeItemEntity>,
    ) {
        clearExercises()
        clearVocabulary()
        clearKnowledgeItems()
        clearLessons()
        insertLessons(lessons)
        insertVocabulary(vocabulary)
        insertExercises(exercises)
        insertKnowledgeItems(knowledge)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLessons(items: List<LessonEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVocabulary(items: List<VocabularyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercises(items: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledgeItems(items: List<KnowledgeItemEntity>)

    @Query("DELETE FROM lesson")
    suspend fun clearLessons()

    @Query("DELETE FROM vocabulary")
    suspend fun clearVocabulary()

    @Query("DELETE FROM exercise")
    suspend fun clearExercises()

    @Query("DELETE FROM knowledge_item")
    suspend fun clearKnowledgeItems()

    @Query("DELETE FROM lesson_state")
    suspend fun clearLessonStates()
}

@Dao
interface ReviewDao {
    @Query("SELECT * FROM review_item WHERE dueAt <= :now ORDER BY dueAt ASC")
    fun observeDue(now: Long): Flow<List<ReviewItemEntity>>

    @Query("SELECT COUNT(*) FROM review_item WHERE dueAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT * FROM review_item WHERE dueAt <= :now ORDER BY dueAt ASC LIMIT :limit")
    suspend fun getDue(now: Long, limit: Int): List<ReviewItemEntity>

    @Query("SELECT COUNT(*) FROM review_item WHERE dueAt <= :now")
    suspend fun countDue(now: Long): Int

    @Query("SELECT COUNT(*) FROM review_item WHERE introducedAt >= :since")
    suspend fun countIntroducedSince(since: Long): Int

    @Query("SELECT * FROM review_item WHERE contentId = :contentId")
    suspend fun getItem(contentId: String): ReviewItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: ReviewItemEntity)

    @Insert
    suspend fun insertAttempt(attempt: ReviewAttemptEntity)

    @Query("SELECT * FROM review_attempt WHERE contentId = :contentId ORDER BY timestamp ASC")
    suspend fun getAttempts(contentId: String): List<ReviewAttemptEntity>

    @Query("SELECT * FROM review_attempt")
    fun observeAttempts(): Flow<List<ReviewAttemptEntity>>

    /** Grades received today — `now` is evaluated by SQLite at query time. */
    @Query(
        "SELECT COUNT(*) FROM review_attempt WHERE timestamp >= " +
            "CAST(strftime('%s','now','localtime','start of day') AS INTEGER) * 1000",
    )
    fun observeAttemptCountToday(): Flow<Int>

    /**
     * Accuracy aggregate in one query: correct = GOOD/EASY (HARD and AGAIN are
     * deliberately NOT counted as correct — checklist P5; see StudyStats).
     */
    @Query(
        "SELECT COUNT(*) AS total, " +
            "COALESCE(SUM(CASE WHEN result IN ('GOOD','EASY') THEN 1 ELSE 0 END), 0) AS correct " +
            "FROM review_attempt",
    )
    fun observeAttemptAggregate(): Flow<AttemptAggregate>

    /**
     * Grades per reviewed content type, using the same "correct = GOOD/EASY" rule as
     * [observeAttemptAggregate] so the track accuracy and the review accuracy cannot
     * disagree about what a correct answer is.
     */
    @Query(
        "SELECT i.contentType AS contentType, COUNT(*) AS total, " +
            "COALESCE(SUM(CASE WHEN a.result IN ('GOOD','EASY') THEN 1 ELSE 0 END), 0) AS correct " +
            "FROM review_attempt a INNER JOIN review_item i ON i.contentId = a.contentId " +
            "GROUP BY i.contentType",
    )
    suspend fun attemptStatsByContentType(): List<AttemptsByContentType>

    /**
     * The most recent grades with their item's content type — the review half of the
     * miss taxonomy. `LEFT JOIN` keeps a grade whose item is gone; [GradedCardRow]
     * carries the null and the taxonomy skips it, which is honest about knowing a
     * card was graded without pretending to know what it trained.
     */
    @Query(
        "SELECT a.timestamp AS timestamp, a.result AS result, i.contentType AS contentType " +
            "FROM review_attempt a LEFT JOIN review_item i ON i.contentId = a.contentId " +
            "ORDER BY a.timestamp DESC, a.id DESC LIMIT :limit",
    )
    suspend fun recentGrades(limit: Int): List<GradedCardRow>

    @Query("SELECT COUNT(*) FROM review_item WHERE lastReviewedAt IS NOT NULL")
    fun observeWordsLearnedCount(): Flow<Int>

    @Query("SELECT * FROM review_item")
    fun observeItems(): Flow<List<ReviewItemEntity>>

    @Query("DELETE FROM review_item")
    suspend fun clearItems()

    @Query("DELETE FROM review_attempt")
    suspend fun clearAttempts()
}

@Dao
interface ProgressDao {
    // Is there any learner evidence at all? (`v15 §I-9`)
    //
    // Five plain `COUNT(*)` probes rather than one clever expression: Room will not infer a type for
    // an `EXISTS … OR …` or a count over a sub-select (it fails the DAO off the build), and the
    // repository short-circuits them, so the expensive-looking form is one query in the common case
    // and five only on an install that has never answered anything.
    //
    // These are the tables **only a learner** can write. The content tables are excluded on purpose:
    // they are seeded by the app itself and would answer "yes" on a phone nobody has used.
    @Query("SELECT COUNT(*) FROM lesson_attempt")
    suspend fun countLessonAttempts(): Int

    @Query("SELECT COUNT(*) FROM question_attempt")
    suspend fun countQuestionAttempts(): Int

    @Query("SELECT COUNT(*) FROM knowledge_state")
    suspend fun countKnowledgeStates(): Int

    @Query("SELECT COUNT(*) FROM conversation_done")
    suspend fun countConversationDone(): Int

    /** Graded cards: a learner who only ever reviews has evidence here and nowhere else. */
    @Query("SELECT COUNT(*) FROM review_attempt")
    suspend fun countReviewAttempts(): Int

    @Query("SELECT * FROM skill_mastery")
    fun observeMastery(): Flow<List<SkillMasteryEntity>>

    @Query("SELECT * FROM skill_mastery WHERE skill = :skill")
    suspend fun getMastery(skill: String): SkillMasteryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMastery(item: SkillMasteryEntity)

    /**
     * Atomic read-modify-write of one skill's mastery: the value handed to
     * [compute] is the row as it exists inside this transaction (`null` = no row
     * yet — the caller decides the seed), so two concurrent attempts can never
     * interleave between read and write.
     */
    @Transaction
    suspend fun updateMasteryAtomic(skill: String, compute: (Float?) -> Float) {
        val current = getMastery(skill)?.mastery
        upsertMastery(SkillMasteryEntity(skill, compute(current)))
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(item: StudySessionEntity)

    // Cross-session mastery per dimension (checklist B-1, Room v6): the rows a
    // new session seeds its MasteryProfile from.
    @Query("SELECT * FROM dimension_mastery")
    suspend fun getDimensions(): List<DimensionMasteryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDimension(item: DimensionMasteryEntity)

    @Query("DELETE FROM dimension_mastery")
    suspend fun clearDimensions()

    @Query("SELECT * FROM study_session WHERE dateKey = :dateKey")
    suspend fun getSession(dateKey: Int): StudySessionEntity?

    @Query("SELECT * FROM study_session ORDER BY dateKey DESC")
    fun observeSessions(): Flow<List<StudySessionEntity>>

    @Query("SELECT dateKey FROM study_session ORDER BY dateKey DESC")
    fun observeSessionKeys(): Flow<List<Int>>

    /** Today's study seconds — day id computed by SQLite at query time. */
    @Query("SELECT seconds FROM study_session WHERE dateKey = CAST(strftime('%Y%m%d','now','localtime') AS INTEGER)")
    fun observeTodaySeconds(): Flow<Long?>

    // The day's answer per exercise (Phase 1, Room v9): what makes "already answered
    // today" a stored fact instead of a session memory that dies with the process.
    @Query("SELECT * FROM question_attempt WHERE exerciseId = :exerciseId")
    suspend fun getAttempt(exerciseId: String): QuestionAttemptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempt(item: QuestionAttemptEntity)

    @Query("DELETE FROM question_attempt")
    suspend fun clearAttempts()



    /**
     * Claims today's evidence for one exercise, atomically.
     *
     * Returns `true` when this answer is the first of the day for this question, or
     * when it turns the day's miss into a hit: a learner who got it wrong and then
     * fixed it has earned the correction. A second *hit* the same day returns `false`
     * and leaves the stored row alone, which is what keeps a re-answer from moving
     * mastery again.
     */
    @Transaction
    suspend fun claimAttempt(
        exerciseId: String,
        lessonId: String,
        dayKey: Int,
        correct: Boolean,
        at: Long,
    ): Boolean {
        val existing = getAttempt(exerciseId)
        val sameDay = existing?.dayKey == dayKey
        if (sameDay && (existing?.correct == true || !correct)) return false
        upsertAttempt(
            QuestionAttemptEntity(
                exerciseId = exerciseId,
                lessonId = lessonId,
                dayKey = dayKey,
                correct = correct,
                at = at,
            ),
        )
        return true
    }

    @Query("DELETE FROM skill_mastery")
    suspend fun clearMastery()

    @Query("DELETE FROM study_session")
    suspend fun clearSessions()
}

/**
 * Lessons whose dialogue has been practised (Room v10).
 *
 * This is learner progress, so it lives with the rest of the progress: a fact in
 * the settings preferences file was excluded from Auto Backup along with the
 * subscription mirror, so a restore kept the finished lesson and forgot the
 * dialogue that unlocked it. [insert] ignores a repeat, which is what makes the
 * mark idempotent when a dialogue is replayed.
 */
@Dao
interface ConversationDao {
    @Query("SELECT lessonId FROM conversation_done")
    fun observeDone(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: ConversationDoneEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<ConversationDoneEntity>)

    @Query("DELETE FROM conversation_done")
    suspend fun clear()
}

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge_state")
    fun observeStates(): Flow<List<KnowledgeStateEntity>>

    @Query("SELECT * FROM knowledge_state WHERE itemId = :itemId")
    suspend fun getState(itemId: String): KnowledgeStateEntity?

    @Query("SELECT COUNT(*) FROM knowledge_state")
    suspend fun countPractised(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: KnowledgeStateEntity)

    /**
     * Atomic read-modify-write of one node's state — same pattern as skill
     * mastery: the value handed to [compute] is the row as it exists inside this
     * transaction, so two answers can never interleave between read and write.
     */
    @Transaction
    suspend fun updateAtomic(itemId: String, compute: (KnowledgeStateEntity?) -> KnowledgeStateEntity) {
        upsert(compute(getState(itemId)))
    }

    @Query("DELETE FROM knowledge_state")
    suspend fun clear()
}
