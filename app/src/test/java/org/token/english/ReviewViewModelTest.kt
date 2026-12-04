package org.token.english

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.token.english.domain.engine.Sm2ReviewScheduler
import org.token.english.domain.engine.StudyTimePolicy
import org.token.english.domain.model.Exercise
import org.token.english.domain.model.ExerciseFormat
import org.token.english.domain.model.KnowledgeItem
import org.token.english.domain.model.KnowledgeState
import org.token.english.domain.model.KnowledgeType
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.ReviewContentType
import org.token.english.domain.model.ReviewItem
import org.token.english.domain.model.ReviewResult
import org.token.english.domain.model.ReviewState
import org.token.english.domain.model.Skill
import org.token.english.domain.model.VocabularyItem
import org.token.english.domain.usecase.GetDueKnowledgeReviewsUseCase
import org.token.english.domain.usecase.GetDueNodeCardsUseCase
import org.token.english.domain.usecase.GetFocusPlanUseCase
import org.token.english.domain.usecase.SubmitExerciseUseCase
import org.token.english.domain.usecase.SubmitReviewUseCase
import org.token.english.feature.review.ReviewEvent
import org.token.english.feature.review.ReviewPhase
import org.token.english.feature.review.ReviewViewModel

/**
 * ReviewViewModel tests (checklist B-6): the SRS write on a grade and the
 * in-session re-queue of an AGAIN card.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val contentId = "a1.test.word.hello"

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val card = ReviewItem(
        contentId = contentId,
        contentType = ReviewContentType.VOCABULARY,
        state = ReviewState.NEW,
        dueAt = 0L,
        intervalDays = 0,
        easeFactor = Sm2ReviewScheduler.DEFAULT_EASE,
        repetitions = 0,
        lapses = 0,
        lastReviewedAt = null,
    )

    private val word = VocabularyItem(
        id = contentId,
        word = "hello",
        translation = "سلام",
        definition = null,
        pronunciation = null,
        level = LearningLevel.A1,
        partOfSpeech = "interjection",
        examples = emptyList(),
        collocations = emptyList(),
        lessonId = "a1.test.lesson-01",
    )

    private class Harness {
        val reviews = FakeReviewRepository()
        val vocabulary = FakeVocabularyRepository()
        val progress = FakeProgressRepository()
        val knowledge = FakeKnowledgeRepository()
        val lessons = FakeLessonRepository()
        val audio = FakeAudioPlayer()
        val speaker = RecordingSpeaker()

        fun build(foreground: () -> Boolean = { true }): ReviewViewModel {
            val due = GetDueKnowledgeReviewsUseCase(knowledge, GetFocusPlanUseCase(knowledge, lessons))
            return ReviewViewModel(
                reviewRepository = reviews,
                vocabularyRepository = vocabulary,
                progressRepository = progress,
                submitReview = SubmitReviewUseCase(reviews, Sm2ReviewScheduler(), progress, knowledge),
                getDueKnowledgeReviews = due,
                getDueNodeCards = GetDueNodeCardsUseCase(due, lessons, knowledge),
                submitExercise = SubmitExerciseUseCase(progress, knowledge),
                audioPlayer = audio,
                speaker = speaker,
                isAppInForeground = foreground,
            )
        }
    }

    private fun Harness.withDueCard(): Harness {
        reviews.dueFlow.value = listOf(card)
        vocabulary.allFlow.value = listOf(word)
        return this
    }

    /** One curriculum node whose own schedule is due, with a drillable exercise. */
    private fun Harness.withDueNode(
        itemId: String = "grammar.test",
        exercises: List<Exercise>? = null,
    ): Harness {
        val lessonId = word.lessonId!!
        knowledge.itemsFlow.value = listOf(
            KnowledgeItem(
                id = itemId,
                type = KnowledgeType.GRAMMAR,
                title = "Verb be",
                titleFa = "فعل be",
                level = LearningLevel.A1,
                prerequisites = emptyList(),
                lessonIds = listOf(lessonId),
                skills = listOf(Skill.GRAMMAR),
            ),
        )
        knowledge.statesFlow.value = listOf(
            KnowledgeState(
                itemId = itemId,
                mastery = 0.7f,
                exposureCount = 2,
                consecutiveCorrect = 1,
                consecutiveIncorrect = 0,
                intervalDays = 0,
                easeFactor = 2.5f,
                repetitions = 1,
                lapses = 0,
                lastReviewedAt = 0L,
                nextReviewAt = 0L,
            ),
        )
        lessons.exercises[lessonId] = exercises ?: listOf(
            Exercise.MultipleChoice(
                id = "a1.test.ex.01",
                lessonId = lessonId,
                question = "Choose",
                questionFa = null,
                options = listOf("is", "are"),
                correctIndex = 0,
                skill = Skill.GRAMMAR,
            ),
        )
        return this
    }

    @Test
    fun `grading a card writes the schedule and finishes the session`() {
        val h = Harness().withDueCard()
        val vm = h.build()
        assertEquals(1, vm.state.value.queue.size)

        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.Reveal)
        vm.onEvent(ReviewEvent.Grade(ReviewResult.GOOD))

        assertEquals(ReviewPhase.DONE, vm.state.value.phase)
        assertEquals(1, h.reviews.attempts.size)
        assertEquals(ReviewResult.GOOD, h.reviews.attempts.first().result)
        assertTrue("the next schedule is persisted", h.reviews.scheduled.isNotEmpty())
        assertTrue("a GOOD grade moves the vocabulary meter", h.progress.attempts.contains(Skill.VOCABULARY to true))
        assertEquals(
            "the grade reaches the graph through the word's own lesson",
            listOf(Triple(word.lessonId, Skill.VOCABULARY, true)),
            h.knowledge.recalled,
        )
    }

    private fun vocabularyNode(itemId: String, lessonId: String) = KnowledgeItem(
        id = itemId,
        type = KnowledgeType.VOCABULARY,
        title = "Airport",
        titleFa = "فرودگاه",
        level = LearningLevel.A2,
        prerequisites = emptyList(),
        lessonIds = listOf(lessonId),
        skills = listOf(Skill.VOCABULARY, Skill.LISTENING),
    )

    @Test
    fun `a card from a lesson that gained its vocabulary node in v65 reaches the tab and is credited to it`() {
        // a2.airport is one of the 35 lessons that shipped words while owning only grammar
        // nodes; v65 gave each of them a VOCABULARY node titled by its own lesson. This is
        // the tab's half of that promise: the card is in the queue the learner sees, and
        // its grade is attributed to the word's own lesson (which is what resolves to that
        // node — `KnowledgeEngineTest` pins the same-type rule, `EvidenceTransactionTest`
        // the rolled-back write on real Room).
        val h = Harness()
        val airportWord = word.copy(lessonId = "a2.airport")
        h.reviews.dueFlow.value = listOf(card)
        h.vocabulary.allFlow.value = listOf(airportWord)
        h.knowledge.itemsFlow.value = listOf(vocabularyNode("vocab.airport", "a2.airport"))

        val vm = h.build()

        assertEquals(
            "the card of a v65 lesson is on the review screen, not stranded in the graph",
            listOf(airportWord.id),
            vm.state.value.queue.map { it.contentId },
        )

        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.Reveal)
        vm.onEvent(ReviewEvent.Grade(ReviewResult.GOOD))

        assertEquals(
            "the grade is credited to that lesson, where its vocabulary node lives",
            listOf(Triple("a2.airport", Skill.VOCABULARY, true)),
            h.knowledge.recalled,
        )
    }

    @Test
    fun `a due curriculum node is offered beside the cards, not instead of them`() {
        // review→graph pass: the node's own schedule is read too, so a due node whose
        // exercises exist is served by the focused drill — while the word cards on
        // screen stay exactly what they were.
        val h = Harness().withDueCard().withDueNode()

        val vm = h.build()

        assertEquals(listOf("grammar.test"), vm.state.value.dueReviews.map { it.itemId })
        assertEquals("the row opens the drill in the node's own lesson", word.lessonId, vm.state.value.dueReviews.single().lessonId)
        assertEquals("the cards are still there", 1, vm.state.value.queue.size)
        assertEquals("one node due, so the block hides nothing", 1, vm.state.value.dueTotal)
        assertEquals(0, vm.state.value.dueRemaining)
    }

    /**
     * [count] due grammar nodes, one per lesson, each with two askable shapes — so the
     * session asks more **questions** than there are **nodes** (P2 #6).
     */
    private fun Harness.withDueNodes(count: Int): Harness {
        val ids = (1..count).map { "grammar.n$it" }
        knowledge.itemsFlow.value = ids.map { id ->
            KnowledgeItem(
                id = id,
                type = KnowledgeType.GRAMMAR,
                title = id,
                titleFa = "«$id»",
                level = LearningLevel.A1,
                prerequisites = emptyList(),
                lessonIds = listOf("lesson.$id"),
                skills = listOf(Skill.GRAMMAR),
            )
        }
        knowledge.statesFlow.value = ids.map { id ->
            KnowledgeState(
                itemId = id,
                mastery = 0.7f,
                exposureCount = 2,
                consecutiveCorrect = 1,
                consecutiveIncorrect = 0,
                intervalDays = 0,
                easeFactor = 2.5f,
                repetitions = 1,
                lapses = 0,
                lastReviewedAt = 0L,
                nextReviewAt = 0L,
            )
        }
        ids.forEach { id ->
            lessons.exercises["lesson.$id"] = listOf(
                Exercise.MultipleChoice(
                    id = "lesson.$id.ex.01",
                    lessonId = "lesson.$id",
                    question = "Choose",
                    questionFa = null,
                    options = listOf("right", "wrong"),
                    correctIndex = 0,
                    skill = Skill.GRAMMAR,
                ),
                Exercise.FillBlank(
                    id = "lesson.$id.ex.02",
                    lessonId = "lesson.$id",
                    sentence = "I ______ ready.",
                    accepted = listOf("am"),
                    skill = Skill.GRAMMAR,
                ),
            )
        }
        return this
    }

    @Test
    fun `a writing node card is a shape pass, not evidence`() {
        // P1 #5 on the card surface too: the text is graded on its shape, so the card must
        // not spend the day's claim or move a node for prose nobody judged.
        val item = Exercise.Writing(
            id = "wr.01",
            lessonId = word.lessonId!!,
            prompt = "دو جمله بنویس",
            mustUse = listOf("have"),
            minWords = 8,
            minSentences = 2,
            accepted = listOf("I have a small family. My father is a teacher."),
            skill = Skill.WRITING,
        )
        val h = Harness().withDueNode(exercises = listOf(item))
        val vm = h.build()
        assertEquals(
            "the text is the block's only question",
            listOf("wr.01"),
            vm.state.value.nodeCards.map { it.exercise.id },
        )

        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.AnswerChanged("My family has five people. I have a brother."))
        vm.onEvent(ReviewEvent.SubmitNode)

        val outcome = vm.state.value.nodeOutcome!!
        assertTrue("the step passes", outcome.correct)
        assertTrue("as a shape claim", outcome.structureOnly)
        assertTrue("no meter rose", h.progress.attempts.isEmpty())
        assertTrue("no node was credited", h.knowledge.recorded.isEmpty())
        assertTrue("and no claim was spent", h.progress.claimed.isEmpty())
    }

    @Test
    fun `the summary counts questions and nodes separately and says what the block hides`() {
        // P2 #6: the block is three nodes of five, and each node asks two shapes — so the
        // session's question count (six node questions) is not a node count of anything.
        val h = Harness().withDueCard().withDueNodes(count = 5)

        val vm = h.build()

        assertEquals("three rows, not five", 3, vm.state.value.dueReviews.size)
        assertEquals("five nodes are due", 5, vm.state.value.dueTotal)
        assertEquals("two are left for the next read", 2, vm.state.value.dueHidden)
        assertEquals(2, vm.state.value.dueRemaining)
        assertEquals("two shapes per node", 6, vm.state.value.nodeCards.size)
        assertEquals("from three nodes", 3, vm.state.value.nodeCardNodes)
        assertEquals("the session's total is questions", 1 + 6, vm.state.value.total)
    }

    /**
     * The number the list promises is the number the session starts with — including the
     * **second** shape a due node's block asks (`MAX_CARDS_PER_NODE`).
     *
     * On the phone the list said «۱۱ پرسش» and the session reached «مورد ۹ از ۱۵». The
     * growth after Start is the AGAIN re-ask (pinned above), but a count that omitted the
     * second shape would under-promise before the learner taps anything, so this holds the
     * state that would show it: three due nodes asking two shapes each, plus the word cards.
     * The summary's big number is `state.total` — the same expression the session's «از N»
     * reads — so parity at Start is the whole claim.
     */
    @Test
    fun `the list and the session agree on how many questions there are`() {
        val h = Harness().withDueCard().withDueNodes(count = 3)

        val vm = h.build()

        assertEquals("three nodes ask two shapes each, plus the word", 1 + 6, vm.state.value.total)
        assertEquals("from three nodes", 3, vm.state.value.nodeCardNodes)

        val promised = vm.state.value.total

        vm.onEvent(ReviewEvent.Start)

        assertEquals("starting the session re-counts nothing", promised, vm.state.value.total)
    }

    @Test
    fun `the finished block re-reads the graph so work left behind is discoverable`() {
        val h = Harness().withDueCard().withDueNode()
        val vm = h.build()

        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.Reveal)
        vm.onEvent(ReviewEvent.Grade(ReviewResult.GOOD))
        val exercise = vm.state.value.currentNodeCard!!.exercise as Exercise.MultipleChoice
        vm.onEvent(ReviewEvent.SelectNodeOption(exercise.correctIndex))
        vm.onEvent(ReviewEvent.SubmitNode)
        vm.onEvent(ReviewEvent.NextNode)
        assertEquals(ReviewPhase.DONE, vm.state.value.phase)

        // The drill the row opened is what the session finished: the graph owes nothing.
        h.knowledge.statesFlow.value = emptyList()
        vm.onEvent(ReviewEvent.ShowDue)

        assertEquals(ReviewPhase.SUMMARY, vm.state.value.phase)
        assertTrue("the stale row is gone instead of shown twice", vm.state.value.dueReviews.isEmpty())
        assertEquals("and the backlog agrees", 0, vm.state.value.dueTotal)
    }

    @Test
    fun `a resumed summary re-reads both queues`() {
        // Both reads only ran in `init`; work finished elsewhere (the focused drill, a
        // card graded on another tab) left the screen showing what was already done.
        val h = Harness()
        val vm = h.build()
        assertTrue("nothing due at first", vm.state.value.queue.isEmpty())
        assertTrue(vm.state.value.dueReviews.isEmpty())

        h.withDueCard().withDueNode()
        vm.onScreenResumed()

        assertEquals("the cards are read again", 1, vm.state.value.queue.size)
        assertEquals(listOf("grammar.test"), vm.state.value.dueReviews.map { it.itemId })
    }

    @Test
    fun `resuming mid-session never resets the card the learner is on`() {
        val h = Harness().withDueCard()
        val vm = h.build()
        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.Reveal)

        // The disk says otherwise — a completed drill, an empty queue — but the session
        // on screen is the learner's, so a resume must not touch it.
        h.reviews.dueFlow.value = emptyList()
        h.withDueNode()
        vm.onScreenResumed()

        assertEquals(ReviewPhase.SESSION, vm.state.value.phase)
        assertTrue("the revealed card stays revealed", vm.state.value.revealed)
        assertEquals(1, vm.state.value.queue.size)
        assertTrue("the graph half is not grafted onto a running session", vm.state.value.dueReviews.isEmpty())
    }

    @Test
    fun `the finished session returns to the due list instead of stranding it`() {
        val h = Harness().withDueCard().withDueNode()
        val vm = h.build()

        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.Reveal)
        vm.onEvent(ReviewEvent.Grade(ReviewResult.GOOD))
        // The word cards are done but the session is not: the graph's own question is
        // next (graph-card pass), and answering it is what ends the session.
        assertEquals(ReviewPhase.SESSION, vm.state.value.phase)
        assertTrue(vm.state.value.askingNode)
        val exercise = vm.state.value.currentNodeCard!!.exercise as Exercise.MultipleChoice
        vm.onEvent(ReviewEvent.SelectNodeOption(exercise.correctIndex))
        vm.onEvent(ReviewEvent.SubmitNode)
        vm.onEvent(ReviewEvent.NextNode)
        assertEquals(ReviewPhase.DONE, vm.state.value.phase)
        assertEquals("the node is still owed after the cards", 1, vm.state.value.dueReviews.size)

        vm.onEvent(ReviewEvent.ShowDue)

        assertEquals(ReviewPhase.SUMMARY, vm.state.value.phase)
        assertEquals(listOf("grammar.test"), vm.state.value.dueReviews.map { it.itemId })
    }

    @Test
    fun `an AGAIN card comes back later in the same session`() {
        val h = Harness().withDueCard()
        val vm = h.build()

        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.Reveal)
        vm.onEvent(ReviewEvent.Grade(ReviewResult.AGAIN))

        assertEquals("the card is re-queued", 2, vm.state.value.queue.size)
        assertEquals(1, vm.state.value.againCount)
        assertEquals(ReviewPhase.SESSION, vm.state.value.phase)
        assertTrue("an AGAIN grade does not credit mastery", h.progress.attempts.contains(Skill.VOCABULARY to false))
    }

    /**
     * The screen's denominator is a live number: «دوباره» appends the card, so the session
     * asks more questions than the summary promised. On the phone that read as a count that
     * does not add up (11 at Start, 15 by the ninth card), so the state names the re-asks —
     * this pins that the extra questions and the counter are the same number.
     */
    @Test
    fun `a re-asked card grows the total by exactly the re-asks`() {
        val h = Harness().withDueCard()
        val vm = h.build()

        vm.onEvent(ReviewEvent.Start)
        val promised = vm.state.value.total
        assertEquals("one card is one question at the start", 1, promised)

        vm.onEvent(ReviewEvent.Reveal)
        vm.onEvent(ReviewEvent.Grade(ReviewResult.AGAIN))

        assertEquals("the session now asks one more question", promised + 1, vm.state.value.total)
        assertEquals("and says so", 1, vm.state.value.requeuedCount)
    }

    /**
     * The growth is bounded, so the progress line cannot run away: one card comes back at
     * most [MAX_IN_SESSION_REQUEUES] = 2 times, and the counter stops with it.
     */
    @Test
    fun `a card is re-asked at most twice however many times it is graded again`() {
        val h = Harness().withDueCard()
        val vm = h.build()

        vm.onEvent(ReviewEvent.Start)
        repeat(3) {
            vm.onEvent(ReviewEvent.Reveal)
            vm.onEvent(ReviewEvent.Grade(ReviewResult.AGAIN))
        }

        assertEquals("the queue grew by two re-asks and no more", 3, vm.state.value.queue.size)
        assertEquals(2, vm.state.value.requeuedCount)
        assertEquals("the total agrees with the queue", 3, vm.state.value.total)
    }

    @Test
    fun `study time follows interactions - an idle screen stops crediting`() {
        val h = Harness().withDueCard()
        val vm = h.build()
        val t0 = System.currentTimeMillis()

        vm.onEvent(ReviewEvent.Start)
        vm.onStudyTick(nowMs = t0 + 5_000)
        assertEquals("a recently active session credits a tick", StudyTimePolicy.TICK_SECONDS, h.progress.studySeconds)

        vm.onStudyTick(nowMs = t0 + StudyTimePolicy.IDLE_CAP_MILLIS + 60_000)
        assertEquals("an abandoned screen credits nothing more", StudyTimePolicy.TICK_SECONDS, h.progress.studySeconds)

        vm.onEvent(ReviewEvent.Reveal)
        vm.onStudyTick(nowMs = System.currentTimeMillis())
        assertEquals("acting again reopens the window", 2 * StudyTimePolicy.TICK_SECONDS, h.progress.studySeconds)
    }

    @Test
    fun `no study time is credited while the app is backgrounded`() {
        val h = Harness().withDueCard()
        val vm = h.build(foreground = { false })

        vm.onStudyTick(nowMs = System.currentTimeMillis())
        assertEquals(0L, h.progress.studySeconds)
    }

    @Test
    fun `a due node's own exercise is asked after the word cards, and its answer is evidence`() {
        // graph-card pass: the session no longer ends with the last word. A node whose
        // schedule is due is asked its own exercise — the question the lesson would ask
        // — so the format mask can finally be confirmed by review practice.
        val h = Harness().withDueCard().withDueNode()
        val vm = h.build()
        assertEquals(1, vm.state.value.nodeCards.size)

        vm.onEvent(ReviewEvent.Start)
        vm.onEvent(ReviewEvent.Reveal)
        vm.onEvent(ReviewEvent.Grade(ReviewResult.GOOD))

        assertEquals("the session goes on to the graph's question", ReviewPhase.SESSION, vm.state.value.phase)
        assertTrue(vm.state.value.askingNode)

        val exercise = vm.state.value.currentNodeCard!!.exercise as Exercise.MultipleChoice
        vm.onEvent(ReviewEvent.SelectNodeOption(exercise.correctIndex))
        // The word card's own grade is a transaction too; the card's write is the next one.
        val writesBefore = h.progress.transactions
        vm.onEvent(ReviewEvent.SubmitNode)

        assertTrue("an answer is graded, not self-assessed", vm.state.value.nodeOutcome!!.correct)
        assertEquals(
            "the node is credited through the lesson's own answer path",
            listOf(word.lessonId to true),
            h.knowledge.recorded,
        )
        assertEquals(
            "the format the card asked in is confirmed — what a word card may never do",
            listOf(Skill.GRAMMAR to ExerciseFormat.MULTIPLE_CHOICE),
            h.knowledge.recordedSkills,
        )
        assertTrue(
            "the day's claim is taken, so repeating the answer is not new evidence",
            h.progress.claimed.containsKey(exercise.id),
        )
        assertEquals(
            "the evidence names the node the card was asked for, not every node of its type",
            listOf("grammar.test"),
            h.knowledge.recordedTargets,
        )
        assertEquals(
            "claim, node and meter are written as one transaction (P1 #3)",
            writesBefore + 1,
            h.progress.transactions,
        )

        vm.onEvent(ReviewEvent.NextNode)

        assertEquals(ReviewPhase.DONE, vm.state.value.phase)
        assertEquals("both halves count as reviewed", 2, vm.state.value.gradedCount)
    }

    @Test
    fun `a wrong node answer names the authored answer and still takes the next question`() {
        // No word cards at all: with only a due node the graph is the whole session, and
        // the node card is the first question rather than the second.
        val h = Harness().withDueNode()
        val vm = h.build()

        vm.onEvent(ReviewEvent.Start)
        val exercise = vm.state.value.currentNodeCard!!.exercise as Exercise.MultipleChoice
        vm.onEvent(ReviewEvent.SelectNodeOption((exercise.correctIndex + 1) % exercise.options.size))
        vm.onEvent(ReviewEvent.SubmitNode)

        val outcome = vm.state.value.nodeOutcome!!
        assertFalse(outcome.correct)
        assertEquals(
            "the banner has a real answer to name, not a generic miss",
            exercise.options[exercise.correctIndex],
            outcome.correctAnswer,
        )
        assertEquals("a miss is still written to the graph", listOf(word.lessonId to false), h.knowledge.recorded)

        vm.onEvent(ReviewEvent.NextNode)
        assertEquals(ReviewPhase.DONE, vm.state.value.phase)
    }

    @Test
    fun `a due node's listening question is heard, then typed and graded`() {
        // listening-card pass: a node whose mask lacks `listening` is now asked a
        // listening item — the card plays the item's own line, the learner types what
        // they heard, and the answer credits the format it was asked in. Without the
        // card's player that question could not be asked at all.
        val lessonId = word.lessonId!!
        val heard = "The gate is closed."
        val h = Harness().withDueNode(
            exercises = listOf(
                Exercise.Listening(
                    id = "a1.test.ex.01",
                    lessonId = lessonId,
                    audioText = heard,
                    accepted = listOf(heard),
                    skill = Skill.LISTENING,
                ),
            ),
        )
        val vm = h.build()
        assertEquals(listOf("a1.test.ex.01"), vm.state.value.nodeCards.map { it.exercise.id })

        vm.onEvent(ReviewEvent.Start)
        assertTrue("nothing plays until the learner asks for it", h.audio.spoken.isEmpty())

        vm.onEvent(ReviewEvent.PlayNodeAudio)

        assertEquals("the card speaks the item's own line", listOf(heard), h.audio.spoken)
        assertFalse("a finished line leaves the card not playing", vm.state.value.isPlayingNodeAudio)

        vm.onEvent(ReviewEvent.AnswerChanged(heard))
        vm.onEvent(ReviewEvent.SubmitNode)

        assertTrue(vm.state.value.nodeOutcome!!.correct)
        assertEquals(
            "the answer credits the shape the card asked in",
            listOf(Skill.LISTENING to ExerciseFormat.LISTENING),
            h.knowledge.recordedSkills,
        )
    }

    @Test
    fun `a voice installed while the tab was away lets the card speak`() {
        // Same defect as the lesson's, on the card that tells the learner to install a voice: the
        // engine's "no English voice" was final, so returning from the device's settings left the
        // transcript fallback standing. Resume re-asks the player.
        val lessonId = word.lessonId!!
        val heard = "The gate is closed."
        val h = Harness().withDueNode(
            exercises = listOf(
                Exercise.Listening(
                    id = "a1.test.ex.01",
                    lessonId = lessonId,
                    audioText = heard,
                    accepted = listOf(heard),
                    skill = Skill.LISTENING,
                ),
            ),
        )
        h.audio.isEnglishAvailable.value = false
        val vm = h.build()
        vm.onEvent(ReviewEvent.Start)
        assertEquals(false, vm.state.value.nodeAudioAvailable)

        h.audio.availabilityOnRefresh = true
        vm.onScreenResumed()

        assertEquals("the player is re-asked on resume", 1, h.audio.refreshes)
        assertEquals(true, vm.state.value.nodeAudioAvailable)
        vm.onEvent(ReviewEvent.PlayNodeAudio)
        assertEquals("and the card can now be heard", listOf(heard), h.audio.spoken)
    }

    @Test
    fun `a listening card answered with its transcript on screen writes nothing`() {
        // P0 listening audit: the card reports that the line was readable, and that report has
        // to survive the trip into the write. A copy of the question gets a verdict and the
        // session moves on, but no claim, no meter, no node — and the day's claim stays free
        // for a real listen.
        val lessonId = word.lessonId!!
        val heard = "The gate is closed."
        val h = Harness().withDueNode(
            exercises = listOf(
                Exercise.Listening(
                    id = "a1.test.ex.01",
                    lessonId = lessonId,
                    audioText = heard,
                    accepted = listOf(heard),
                    skill = Skill.LISTENING,
                ),
            ),
        )
        val vm = h.build()
        vm.onEvent(ReviewEvent.Start)

        vm.onEvent(ReviewEvent.NodeTranscriptShown(true))
        vm.onEvent(ReviewEvent.AnswerChanged(heard))
        vm.onEvent(ReviewEvent.SubmitNode)

        val outcome = vm.state.value.nodeOutcome!!
        assertTrue("the learner still gets a verdict", outcome.correct)
        assertTrue("and it says why nothing was recorded", outcome.transcriptShown)
        assertEquals("no format was confirmed", emptyList<Any>(), h.knowledge.recordedSkills)
        assertEquals("and the meter did not move", emptyList<Any>(), h.progress.attempts)
        assertFalse("the flag is consumed with the answer", vm.state.value.nodeTranscriptShown)
    }

    @Test
    fun `a node missing two shapes is asked twice, in the authored order`() {
        // A node whose schedule keeps coming round was asked its choice item every time
        // (one card per node), so the second format the gate needs was never proven.
        // The block asks one question per missing shape, at most two — and both are
        // questions of the same due node, not a second node.
        val lessonId = word.lessonId!!
        val h = Harness().withDueNode(
            exercises = listOf(
                Exercise.FillBlank(
                    id = "a1.test.ex.01",
                    lessonId = lessonId,
                    sentence = "I ______ here.",
                    accepted = listOf("live"),
                    skill = Skill.GRAMMAR,
                ),
                Exercise.Translation(
                    id = "a1.test.ex.02",
                    lessonId = lessonId,
                    prompt = "من اینجا زندگی می‌کنم.",
                    accepted = listOf("I live here."),
                    skill = Skill.GRAMMAR,
                ),
            ),
        )
        val vm = h.build()
        assertEquals(
            "one card per missing shape, in the order the lesson authored them",
            listOf("a1.test.ex.01", "a1.test.ex.02"),
            vm.state.value.nodeCards.map { it.exercise.id },
        )

        vm.onEvent(ReviewEvent.Start)
        assertEquals("a1.test.ex.01", vm.state.value.currentNodeCard!!.exercise.id)
        vm.onEvent(ReviewEvent.AnswerChanged("live"))
        vm.onEvent(ReviewEvent.SubmitNode)
        assertTrue(vm.state.value.nodeOutcome!!.correct)

        vm.onEvent(ReviewEvent.NextNode)

        assertEquals("the node's second shape is still to be proven", ReviewPhase.SESSION, vm.state.value.phase)
        assertTrue(vm.state.value.askingNode)
        assertEquals("a1.test.ex.02", vm.state.value.currentNodeCard!!.exercise.id)

        vm.onEvent(ReviewEvent.AnswerChanged("I live here."))
        vm.onEvent(ReviewEvent.SubmitNode)
        assertTrue(vm.state.value.nodeOutcome!!.correct)
        vm.onEvent(ReviewEvent.NextNode)
        assertEquals("only after the last question does the session end", ReviewPhase.DONE, vm.state.value.phase)
    }
}
