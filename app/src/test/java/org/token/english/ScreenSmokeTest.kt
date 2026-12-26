package org.token.english

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.token.english.core.billing.CompanionStatus
import org.token.english.core.billing.TrialAndSubscription
import org.token.english.core.common.ContentFailure
import org.token.english.core.common.ContentStatus
import org.token.english.core.common.persianMeasure
import org.token.english.domain.engine.AdaptiveExerciseSelector
import org.token.english.domain.engine.DefaultLearningPlanner
import org.token.english.domain.engine.DefaultMasteryProfileEngine
import org.token.english.domain.engine.Sm2ReviewScheduler
import org.token.english.domain.model.Exercise
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.LearningStage
import org.token.english.domain.model.Lesson
import org.token.english.domain.model.VocabularyItem
import org.token.english.domain.model.Skill
import org.token.english.domain.usecase.CompleteLessonUseCase
import org.token.english.domain.usecase.GetDueKnowledgeReviewsUseCase
import org.token.english.domain.usecase.GetDueNodeCardsUseCase
import org.token.english.domain.usecase.GetFocusPlanUseCase
import org.token.english.domain.usecase.SubmitExerciseUseCase
import org.token.english.domain.usecase.GetSkillProfilesUseCase
import org.token.english.domain.usecase.GetMissProfileUseCase
import org.token.english.domain.usecase.GetTodayPlanUseCase
import org.token.english.domain.usecase.SubmitReviewUseCase
import org.token.english.feature.home.HomeScreen
import org.token.english.feature.home.HomeViewModel
import org.token.english.feature.lesson.LessonEvent
import org.token.english.feature.lesson.LessonScreen
import org.token.english.feature.lesson.LessonViewModel
import org.token.english.feature.paywall.PaywallScreen
import org.token.english.feature.paywall.PaywallViewModel
import org.token.english.feature.review.ReviewScreen
import org.token.english.feature.review.ReviewViewModel
import org.token.english.feature.settings.SettingsScreen
import org.token.english.feature.settings.SettingsViewModel
import org.token.english.feature.settings.SoundScreen
import org.token.english.core.designsystem.AppTheme

/**
 * Screen-level smoke tests (checklist v15 B-6): one Compose assertion per main
 * screen, on the host JVM via Robolectric — there is no emulator here, and the
 * project's stance is that a dead androidTest suite would be a false signal.
 *
 * Each screen takes its ViewModel through the `vm` seam added for exactly this,
 * built from the same in-memory fakes the ViewModel tests use, so what is proven
 * here is the layer the ViewModel tests cannot reach: the screen renders its
 * state, and the companion offer / "update from Bazaar" copy actually appears on
 * Home, the paywall and (implicitly through the same rule) Settings.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ScreenSmokeTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        // Same deterministic main as the ViewModel tests: the screens' ViewModels
        // publish through viewModelScope, which must run eagerly here.
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** A live 7-day trial, so entitlement-dependent cards actually render. */
    private fun liveTrial() = TrialAndSubscription(
        trialStartedAt = System.currentTimeMillis(),
        subscriptionUntil = 0L,
        trialConsumedMs = 0L,
        trialLastWallMs = 0L,
        trialLastElapsedMs = 0L,
    )

    private fun choice(id: String, lessonId: String) = Exercise.MultipleChoice(
        id = id,
        lessonId = lessonId,
        question = "Choose",
        questionFa = null,
        options = listOf("right", "wrong"),
        correctIndex = 0,
        skill = Skill.GRAMMAR,
        explanation = "because",
    )

    @Test
    fun `home renders its plan and the update copy for an untrusted companion`() {
        val settings = FakeSettingsRepository(trial = liveTrial())
        val lessons = FakeLessonRepository()
        val progress = FakeProgressRepository()
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val companion = MutableStateFlow(CompanionStatus.UNTRUSTED)
        val planner = DefaultLearningPlanner()
        val vm = HomeViewModel(
            settingsRepository = settings,
            lessonRepository = lessons,
            conversationRepository = FakeConversationRepository(),
            progressRepository = progress,
            reviewRepository = reviews,
            studyStats = progress.statsFlow,
            planner = planner,
            getTodayPlan = GetTodayPlanUseCase(
                lessons, reviews, progress, settings, planner, knowledge,
                GetMissProfileUseCase(lessons, reviews),
            ),
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessons),
            getSkillProfiles = GetSkillProfilesUseCase(knowledge, progress, reviews),
            companionStatus = companion,
            refreshCompanion = { companion.value == CompanionStatus.TRUSTED },
            contentStatus = MutableStateFlow(ContentStatus.READY),
            contentFailure = MutableStateFlow(null),
            seedContent = {},
            rebuildDatabase = { true },
            restartApp = { true },
            accessTickMillis = 0,
            dueTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                HomeScreen(
                    vm = vm,
                    onOpenLesson = {},
                    onOpenSettings = {},
                    onOpenReview = {},
                    onOpenPaywall = {},
                    onOpenConversation = { _ -> },
                    onOpenFocus = { _, _ -> },
                )
            }
        }

        compose.onNodeWithText("آماده یادگیری امروز؟", substring = true).assertIsDisplayed()
        // N-3 at screen level: a Zaribar under an untrusted key must be told to
        // UPDATE it — the copy the ViewModel tests cannot see.
        compose.onNodeWithText("تأییدنشده", substring = true).assertIsDisplayed()
        // The card's own action is the download it describes, and the subscription is
        // the second choice rather than the only tap.
        compose.onNodeWithText("به‌روزرسانی از کافه بازار").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("مشاهدهٔ اشتراک").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a home whose bundle never landed says why and offers a retry`() {
        val lessons = FakeLessonRepository()
        val progress = FakeProgressRepository()
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val companion = MutableStateFlow(CompanionStatus.ABSENT)
        val planner = DefaultLearningPlanner()
        val vm = HomeViewModel(
            settingsRepository = FakeSettingsRepository(trial = liveTrial()),
            lessonRepository = lessons,
            conversationRepository = FakeConversationRepository(),
            progressRepository = progress,
            reviewRepository = reviews,
            studyStats = progress.statsFlow,
            planner = planner,
            getTodayPlan = GetTodayPlanUseCase(
                lessons, reviews, progress, FakeSettingsRepository(), planner, knowledge,
                GetMissProfileUseCase(lessons, reviews),
            ),
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessons),
            getSkillProfiles = GetSkillProfilesUseCase(knowledge, progress, reviews),
            companionStatus = companion,
            refreshCompanion = { false },
            contentStatus = MutableStateFlow(ContentStatus.FAILED),
            contentFailure = MutableStateFlow(null),
            seedContent = {},
            rebuildDatabase = { true },
            restartApp = { true },
            accessTickMillis = 0,
            dueTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                HomeScreen(
                    vm = vm,
                    onOpenLesson = {},
                    onOpenSettings = {},
                    onOpenReview = {},
                    onOpenPaywall = {},
                    onOpenConversation = { _ -> },
                    onOpenFocus = { _, _ -> },
                )
            }
        }

        compose.onNodeWithText("محتوای درس‌ها آماده نشد", substring = true).assertIsDisplayed()
        // The action exists, and the copy says the cause is local — never the network.
        compose.onNodeWithText("تلاش دوباره", substring = true).assertIsDisplayed()
        compose.onNodeWithText("این خطا به اینترنت مربوط نیست", substring = true).assertIsDisplayed()
        // A failed asset is not a broken file: the rebuild must not be offered here,
        // or a learner would wipe readable progress over a bundle that a retry fixes.
        compose.onNodeWithText("ساخت دوبارهٔ پایگاه داده", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a database room cannot open offers the rebuild behind a confirmation`() {
        val lessons = FakeLessonRepository()
        val progress = FakeProgressRepository()
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val companion = MutableStateFlow(CompanionStatus.ABSENT)
        val planner = DefaultLearningPlanner()
        var restarts = 0
        val vm = HomeViewModel(
            settingsRepository = FakeSettingsRepository(trial = liveTrial()),
            lessonRepository = lessons,
            conversationRepository = FakeConversationRepository(),
            progressRepository = progress,
            reviewRepository = reviews,
            studyStats = progress.statsFlow,
            planner = planner,
            getTodayPlan = GetTodayPlanUseCase(
                lessons, reviews, progress, FakeSettingsRepository(), planner, knowledge,
                GetMissProfileUseCase(lessons, reviews),
            ),
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessons),
            getSkillProfiles = GetSkillProfilesUseCase(knowledge, progress, reviews),
            companionStatus = companion,
            refreshCompanion = { false },
            contentStatus = MutableStateFlow(ContentStatus.FAILED),
            contentFailure = MutableStateFlow(ContentFailure.DATABASE_UNREADABLE),
            seedContent = {},
            rebuildDatabase = { true },
            restartApp = { restarts++; true },
            accessTickMillis = 0,
            dueTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                HomeScreen(
                    vm = vm,
                    onOpenLesson = {},
                    onOpenSettings = {},
                    onOpenReview = {},
                    onOpenPaywall = {},
                    onOpenConversation = { _ -> },
                    onOpenFocus = { _, _ -> },
                )
            }
        }

        // The only failure a retry cannot fix gets the rebuild…
        compose.onNodeWithText("ساخت دوبارهٔ پایگاه داده", substring = true).assertIsDisplayed()

        // …behind a confirmation that names what is lost, and nothing happens until it
        // is accepted (the tap that dismisses must not restart the app).
        compose.onNodeWithText("ساخت دوبارهٔ پایگاه داده", substring = true).performClick()
        compose.onNodeWithText("پایگاه داده از نو ساخته شود؟", substring = true).assertIsDisplayed()
        compose.onNodeWithText("انصراف", substring = true).performClick()
        assertEquals("dismissing the dialog repairs nothing", 0, restarts)
        compose.onNodeWithText("پایگاه داده از نو ساخته شود؟", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a lesson renders its first exercise`() {
        val lessonId = "a1.test.lesson-01"
        val lessonRepo = FakeLessonRepository(lessons = listOf(Lesson(lessonId, LearningLevel.A1, "t", "ت", "topic", 5, 1)))
            .apply { exercises[lessonId] = listOf(choice("$lessonId.ex.01", lessonId)) }
        val progress = FakeProgressRepository()
        val knowledge = FakeKnowledgeRepository()
        val vm = LessonViewModel(
            lessonId = lessonId,
            contentStatus = MutableStateFlow(ContentStatus.READY),
            seedContent = { true },
            lessonRepository = lessonRepo,
            progressRepository = progress,
            submitExercise = SubmitExerciseUseCase(progress, knowledge),
            completeLesson = CompleteLessonUseCase(lessonRepo, progress),
            audioPlayer = FakeAudioPlayer(),
            speaker = RecordingSpeaker(),
            voiceNote = FakeVoiceNote(),
            speechState = FakeSpeech().state,
            startRecognition = {},
            stopRecognition = {},
            isAppInForeground = { true },
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessonRepo),
            profileEngine = DefaultMasteryProfileEngine(),
            selector = AdaptiveExerciseSelector(),
            focusItemId = null,
        )

        compose.setContent {
            AppTheme {
                LessonScreen(lessonId = lessonId, onExit = {}, vm = vm)
            }
        }

        // The guided flow opens on the lesson's own first step, not mid-exercise.
        compose.onNodeWithText("زمان تقریبی", substring = true).assertIsDisplayed()

        vm.onEvent(LessonEvent.StartExercises)
        compose.onNodeWithText("Choose", substring = true).assertIsDisplayed()
    }

    /**
     * The writing step shows its criteria before the learner types (a word floor, a
     * sentence floor, the required structures), and a miss names the criterion left
     * open instead of only showing the exemplar. The grader is shape-only, so what the
     * screen says is exactly what it checked.
     */
    @Test
    fun `a writing exercise lists its criteria and names the missed one`() {
        val lessonId = "a1.test.lesson-01"
        val exemplar = "The order has not been delivered yet. I have contacted support twice. " +
            "I would like a full refund."
        val lessonRepo = FakeLessonRepository(lessons = listOf(Lesson(lessonId, LearningLevel.A1, "t", "ت", "topic", 5, 1)))
            .apply {
                exercises[lessonId] = listOf(
                    Exercise.Writing(
                        id = "$lessonId.ex.01",
                        lessonId = lessonId,
                        prompt = "یک شکایت رسمی کوتاه بنویس",
                        mustUse = listOf("has not been", "refund"),
                        minWords = 14,
                        minSentences = 3,
                        accepted = listOf(exemplar),
                        skill = Skill.WRITING,
                    ),
                )
            }
        val progress = FakeProgressRepository()
        val knowledge = FakeKnowledgeRepository()
        val vm = LessonViewModel(
            lessonId = lessonId,
            contentStatus = MutableStateFlow(ContentStatus.READY),
            seedContent = { true },
            lessonRepository = lessonRepo,
            progressRepository = progress,
            submitExercise = SubmitExerciseUseCase(progress, knowledge),
            completeLesson = CompleteLessonUseCase(lessonRepo, progress),
            audioPlayer = FakeAudioPlayer(),
            speaker = RecordingSpeaker(),
            voiceNote = FakeVoiceNote(),
            speechState = FakeSpeech().state,
            startRecognition = {},
            stopRecognition = {},
            isAppInForeground = { true },
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessonRepo),
            profileEngine = DefaultMasteryProfileEngine(),
            selector = AdaptiveExerciseSelector(),
            focusItemId = null,
        )

        compose.setContent {
            AppTheme {
                LessonScreen(lessonId = lessonId, onExit = {}, vm = vm)
            }
        }

        vm.onEvent(LessonEvent.StartExercises)
        compose.waitForIdle()
        // The criteria stand in front of the field, before anything is typed — in the
        // same Persian-digit form the count helpers build (design audit, item 4).
        compose.onNodeWithText(
            "حداقل ${persianMeasure(14, "واژه")} و ${persianMeasure(3, "جمله")}",
        ).assertIsDisplayed()
        compose.onNodeWithText("has not been", substring = true).assertIsDisplayed()

        // Too short and without either structure: the feedback names the word floor and
        // the unused structures, and stays silent about the sentence floor it did meet.
        compose.onNode(hasSetTextAction()).performTextInput("The parcel is late. I wrote twice. Nobody answered me.")
        compose.waitForIdle()
        // Submit through the ViewModel so the click does not depend on the button's offset
        // in the long scrolling page; the rendering under test is the feedback block.
        vm.onEvent(LessonEvent.Submit)
        compose.waitForIdle()
        compose.onNodeWithText(
            "${persianMeasure(10, "واژه")} از ${persianMeasure(14, "واژه")}",
            substring = true,
        ).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("ساختار استفاده نشده", substring = true).onFirst()
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("کف جمله", substring = true).assertDoesNotExist()
    }

    /**
     * The footer fix, pinned where the report came from: the vocabulary step is the long one, and
     * «ادامه» used to be the **last item of the scrolling column** — reachable only at the end of the
     * page and, at that offset, sitting inside the gesture strip. Two assertions, and the second is
     * the one that would fail if the button were still inside the scroll: after the page is dragged
     * up, a footer in the scroll has left the viewport, while a pinned one has not moved.
     */
    @Test
    fun `the lesson footer is pinned, so Continue is reachable on a long vocabulary page`() {
        val lessonId = "a1.test.lesson-01"
        val lessonRepo = FakeLessonRepository(
            lessons = listOf(Lesson(lessonId, LearningLevel.A1, "t", "ت", "topic", 5, 1)),
        ).apply {
            exercises[lessonId] = listOf(choice("$lessonId.ex.01", lessonId))
            // Long enough that the page really scrolls on a phone-sized viewport.
            vocabulary[lessonId] = (1..14).map { index ->
                VocabularyItem(
                    id = "$lessonId.w$index",
                    word = "word$index",
                    translation = "واژه$index",
                    definition = null,
                    pronunciation = null,
                    level = LearningLevel.A1,
                    partOfSpeech = null,
                    examples = emptyList(),
                    collocations = emptyList(),
                    lessonId = lessonId,
                )
            }
        }
        val knowledge = FakeKnowledgeRepository()
        val vm = LessonViewModel(
            lessonId = lessonId,
            contentStatus = MutableStateFlow(ContentStatus.READY),
            seedContent = { true },
            lessonRepository = lessonRepo,
            progressRepository = FakeProgressRepository(),
            submitExercise = SubmitExerciseUseCase(FakeProgressRepository(), knowledge),
            completeLesson = CompleteLessonUseCase(lessonRepo, FakeProgressRepository()),
            audioPlayer = FakeAudioPlayer(),
            speaker = RecordingSpeaker(),
            voiceNote = FakeVoiceNote(),
            speechState = FakeSpeech().state,
            startRecognition = {},
            stopRecognition = {},
            isAppInForeground = { true },
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessonRepo),
            profileEngine = DefaultMasteryProfileEngine(),
            selector = AdaptiveExerciseSelector(),
            focusItemId = null,
        )

        compose.setContent {
            AppTheme {
                LessonScreen(lessonId = lessonId, onExit = {}, vm = vm)
            }
        }

        // Walk the teaching steps until the vocabulary one — the step the report named. The count is
        // not hardcoded because the plan is the lesson's own (a lesson with no context step starts
        // elsewhere), and a wrong assumption would make this test pass on the wrong screen.
        var guard = 0
        while (vm.state.value.stageState?.active != LearningStage.VOCABULARY && guard++ < 8) {
            vm.onEvent(LessonEvent.Next())
        }
        compose.waitForIdle()
        assertEquals(
            "the vocabulary step is the long one the footer report was about",
            LearningStage.VOCABULARY,
            vm.state.value.stageState?.active,
        )
        compose.onNodeWithText("واژه‌های درس", substring = true).assertIsDisplayed()

        compose.onNodeWithText("ادامه").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        compose.onNodeWithText("ادامه").assertIsDisplayed()
    }

    @Test
    fun `an empty review queue says so instead of showing a blank screen`() {
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val lessons = FakeLessonRepository()
        val due = GetDueKnowledgeReviewsUseCase(knowledge, GetFocusPlanUseCase(knowledge, lessons))
        val vm = ReviewViewModel(
            reviewRepository = reviews,
            vocabularyRepository = FakeVocabularyRepository(),
            progressRepository = FakeProgressRepository(),
            submitReview = SubmitReviewUseCase(
                reviews,
                Sm2ReviewScheduler(),
                FakeProgressRepository(),
                knowledge,
            ),
            getDueKnowledgeReviews = due,
            getDueNodeCards = GetDueNodeCardsUseCase(due, lessons, knowledge),
            submitExercise = SubmitExerciseUseCase(FakeProgressRepository(), knowledge),
            audioPlayer = FakeAudioPlayer(),
            speaker = RecordingSpeaker(),
            isAppInForeground = { true },
        )

        compose.setContent {
            AppTheme {
                ReviewScreen(onBrowseVocabulary = {}, onGoHome = {}, vm = vm)
            }
        }

        compose.onNodeWithText("امروز مروری در کار نیست", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a due curriculum node is a row on the review screen and opens its drill`() {
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val lessons = FakeLessonRepository()
        val lessonId = "a1.test.lesson-01"
        knowledge.itemsFlow.value = listOf(
            org.token.english.domain.model.KnowledgeItem(
                id = "grammar.test",
                type = org.token.english.domain.model.KnowledgeType.GRAMMAR,
                title = "Verb be",
                titleFa = "فعل be",
                level = LearningLevel.A1,
                prerequisites = emptyList(),
                lessonIds = listOf(lessonId),
                skills = listOf(Skill.GRAMMAR),
            ),
        )
        knowledge.statesFlow.value = listOf(
            org.token.english.domain.model.KnowledgeState(
                itemId = "grammar.test",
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
        lessons.exercises[lessonId] = listOf(
            Exercise.MultipleChoice(
                id = "$lessonId.ex.01",
                lessonId = lessonId,
                question = "Choose",
                questionFa = null,
                options = listOf("is", "are"),
                correctIndex = 0,
                skill = Skill.GRAMMAR,
            ),
        )
        val due = GetDueKnowledgeReviewsUseCase(knowledge, GetFocusPlanUseCase(knowledge, lessons))
        val vm = ReviewViewModel(
            reviewRepository = reviews,
            vocabularyRepository = FakeVocabularyRepository(),
            progressRepository = FakeProgressRepository(),
            submitReview = SubmitReviewUseCase(
                reviews,
                Sm2ReviewScheduler(),
                FakeProgressRepository(),
                knowledge,
            ),
            getDueKnowledgeReviews = due,
            getDueNodeCards = GetDueNodeCardsUseCase(due, lessons, knowledge),
            submitExercise = SubmitExerciseUseCase(FakeProgressRepository(), knowledge),
            audioPlayer = FakeAudioPlayer(),
            speaker = RecordingSpeaker(),
            isAppInForeground = { true },
        )
        var opened: Pair<String, String>? = null

        compose.setContent {
            AppTheme {
                ReviewScreen(
                    onBrowseVocabulary = {},
                    onGoHome = {},
                    onOpenFocus = { lesson, item -> opened = lesson to item },
                    vm = vm,
                )
            }
        }

        compose.onNodeWithText("مرور هدفمند", substring = true).assertIsDisplayed()
        compose.onNodeWithText("مرور این بخش", substring = true).performScrollTo().performClick()

        assertEquals(lessonId to "grammar.test", opened)
    }

    /**
     * P2 #6's copy, on the rendered screen rather than only in the state behind it (the debt entry's
     * own residual). Five due nodes reach the list as a three-row block, and a block that does not say
     * so reads as the whole backlog: three rows out of five must name the cap and the two nodes the
     * block left behind, or "no more rows" reads as "nothing left".
     */
    @Test
    fun `the due block says how many nodes it left behind`() {
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val lessons = FakeLessonRepository()
        val lessonId = "a1.test.lesson-01"
        knowledge.itemsFlow.value = (1..5).map { n ->
            org.token.english.domain.model.KnowledgeItem(
                id = "grammar.n$n",
                type = org.token.english.domain.model.KnowledgeType.GRAMMAR,
                title = "Verb be $n",
                titleFa = "فعل be $n",
                level = LearningLevel.A1,
                prerequisites = emptyList(),
                lessonIds = listOf(lessonId),
                skills = listOf(Skill.GRAMMAR),
            )
        }
        knowledge.statesFlow.value = (1..5).map { n ->
            org.token.english.domain.model.KnowledgeState(
                itemId = "grammar.n$n",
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
        lessons.exercises[lessonId] = listOf(choice("$lessonId.ex.01", lessonId))
        val due = GetDueKnowledgeReviewsUseCase(knowledge, GetFocusPlanUseCase(knowledge, lessons))
        val vm = ReviewViewModel(
            reviewRepository = reviews,
            vocabularyRepository = FakeVocabularyRepository(),
            progressRepository = FakeProgressRepository(),
            submitReview = SubmitReviewUseCase(
                reviews,
                Sm2ReviewScheduler(),
                FakeProgressRepository(),
                knowledge,
            ),
            getDueKnowledgeReviews = due,
            getDueNodeCards = GetDueNodeCardsUseCase(due, lessons, knowledge),
            submitExercise = SubmitExerciseUseCase(FakeProgressRepository(), knowledge),
            audioPlayer = FakeAudioPlayer(),
            speaker = RecordingSpeaker(),
            isAppInForeground = { true },
        )

        compose.setContent {
            AppTheme {
                ReviewScreen(onBrowseVocabulary = {}, onGoHome = {}, vm = vm)
            }
        }

        // The row list is the bound, so this is what the learner sees.
        compose.onNodeWithText("مرور هدفمند", substring = true).assertIsDisplayed()
        compose.onNodeWithText("در این فهرست است", substring = true).performScrollTo().assertIsDisplayed()
        // The cap is spelled out (three rows of an eight-node probe) rather than implied.
        compose.onNodeWithText("انتخاب می‌کند", substring = true).assertExists()
        // And the work behind the block is named, which is the whole point of the pass.
        compose.onNodeWithText("دیگر هم سررسید است", substring = true).assertExists()
    }

    @Test
    fun `the paywall shows the plans and the free route for a learner without the companion`() {
        val vm = PaywallViewModel(
            billing = FakeBillingGateway(),
            settingsRepository = FakeSettingsRepository(),
            companionStatus = MutableStateFlow(CompanionStatus.ABSENT),
            refreshCompanion = { false },
            refreshEntitlements = {},
            accessTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                PaywallScreen(
                    onClose = {},
                    onLockedExit = {},
                    onLockedSettings = {},
                    onPurchased = {},
                    vm = vm,
                )
            }
        }

        // The free route (N-2) comes first, above the price, so it needs no scroll.
        compose.onNodeWithText("دریافت زریبار از کافه بازار").assertIsDisplayed()
        // …and the priced plans the store answered with follow it.
        compose.onNodeWithText("اشتراک سالانه", substring = true).performScrollTo().assertIsDisplayed()
    }

    /**
     * The paywall's offer must wait for the access record: before it lands, the state's
     * defaults (LOCKED / ABSENT) made `CompanionOffer.isOffered` true for every learner,
     * so a subscriber saw the free-route card flash for a frame.
     */
    @Test
    fun `the paywall's free-route offer waits for the access record`() {
        val settings = FakeSettingsRepository().apply { trialGate = CompletableDeferred() }
        val vm = PaywallViewModel(
            billing = FakeBillingGateway(),
            settingsRepository = settings,
            companionStatus = MutableStateFlow(CompanionStatus.ABSENT),
            refreshCompanion = { false },
            refreshEntitlements = {},
            accessTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                PaywallScreen(
                    onClose = {},
                    onLockedExit = {},
                    onLockedSettings = {},
                    onPurchased = {},
                    vm = vm,
                )
            }
        }

        compose.onNodeWithText("اشتراک سالانه", substring = true).assertIsDisplayed()
        compose.onNodeWithText("دریافت زریبار از کافه بازار").assertDoesNotExist()

        settings.trialGate!!.complete(Unit)
        compose.waitForIdle()
        compose.onNodeWithText("دریافت زریبار از کافه بازار").assertIsDisplayed()
    }

    /** A known subscription is never upsold the free route. */
    @Test
    fun `a subscriber sees no free-route offer on the paywall`() {
        val vm = PaywallViewModel(
            billing = FakeBillingGateway(),
            settingsRepository = FakeSettingsRepository(
                trial = TrialAndSubscription(0L, System.currentTimeMillis() + 86_400_000L, 0L, 0L, 0L),
            ),
            companionStatus = MutableStateFlow(CompanionStatus.ABSENT),
            refreshCompanion = { false },
            refreshEntitlements = {},
            accessTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                PaywallScreen(
                    onClose = {},
                    onLockedExit = {},
                    onLockedSettings = {},
                    onPurchased = {},
                    vm = vm,
                )
            }
        }

        compose.onNodeWithText("اشتراک شما فعال است", substring = true).assertIsDisplayed()
        compose.onNodeWithText("دریافت زریبار از کافه بازار").assertDoesNotExist()
    }

    /**
     * After the companion is installed the learner returns from the store already unlocked:
     * the paywall closes itself instead of waiting for ✕.
     */
    @Test
    fun `the paywall closes itself when the companion install unlocks the app`() {
        val companion = MutableStateFlow(CompanionStatus.ABSENT)
        val vm = PaywallViewModel(
            billing = FakeBillingGateway(),
            settingsRepository = FakeSettingsRepository(),
            companionStatus = companion,
            refreshCompanion = { companion.value == CompanionStatus.TRUSTED },
            refreshEntitlements = {},
            accessTickMillis = 0,
        )
        var closed = 0

        compose.setContent {
            AppTheme {
                PaywallScreen(
                    onClose = { closed++ },
                    onLockedExit = {},
                    onLockedSettings = {},
                    onPurchased = {},
                    vm = vm,
                )
            }
        }

        compose.onNodeWithText("دریافت زریبار از کافه بازار").assertIsDisplayed()
        assertEquals("the locked paywall is open", 0, closed)

        companion.value = CompanionStatus.TRUSTED
        compose.waitForIdle()
        assertEquals("the grant closes the paywall itself", 1, closed)
    }

    /** A known subscriber gets no free-route card on Home either. */
    @Test
    fun `a subscriber gets no free-route card on Home`() {
        val lessons = FakeLessonRepository()
        val progress = FakeProgressRepository()
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val companion = MutableStateFlow(CompanionStatus.ABSENT)
        val planner = DefaultLearningPlanner()
        val vm = HomeViewModel(
            settingsRepository = FakeSettingsRepository(
                trial = TrialAndSubscription(0L, System.currentTimeMillis() + 86_400_000L, 0L, 0L, 0L),
            ),
            lessonRepository = lessons,
            conversationRepository = FakeConversationRepository(),
            progressRepository = progress,
            reviewRepository = reviews,
            studyStats = progress.statsFlow,
            planner = planner,
            getTodayPlan = GetTodayPlanUseCase(
                lessons, reviews, progress, FakeSettingsRepository(), planner, knowledge,
                GetMissProfileUseCase(lessons, reviews),
            ),
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessons),
            getSkillProfiles = GetSkillProfilesUseCase(knowledge, progress, reviews),
            companionStatus = companion,
            refreshCompanion = { false },
            contentStatus = MutableStateFlow(ContentStatus.READY),
            contentFailure = MutableStateFlow(null),
            seedContent = {},
            rebuildDatabase = { true },
            restartApp = { true },
            accessTickMillis = 0,
            dueTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                HomeScreen(
                    vm = vm,
                    onOpenLesson = {},
                    onOpenSettings = {},
                    onOpenReview = {},
                    onOpenPaywall = {},
                    onOpenConversation = { _ -> },
                    onOpenFocus = { _, _ -> },
                )
            }
        }

        compose.onNodeWithText("آماده یادگیری امروز؟", substring = true).assertIsDisplayed()
        compose.onNodeWithText("دریافت از کافه بازار").assertDoesNotExist()
    }

    /**
     * Settings before its record arrives (settings-loading pass): the page must not be drawn from
     * defaults. The state was pinned in `SettingsViewModelTest`; this is the screen half — the part
     * that test could not reach, because `SettingsScreen` had no `vm` seam and the real factory
     * answers before the first frame.
     */
    @Test
    fun `settings draws no switch until its record lands`() {
        val settings = FakeSettingsRepository()
        val gate = CompletableDeferred<Unit>()
        settings.settingsGate = gate
        val vm = SettingsViewModel(
            settingsRepository = settings,
            progressRepository = FakeProgressRepository(),
            knowledgeRepository = FakeKnowledgeRepository(),
            conversationRepository = FakeConversationRepository(),
            voiceNote = FakeVoiceNote(),
            companionStatus = MutableStateFlow(CompanionStatus.ABSENT),
            refreshCompanion = { false },
            accessTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                SettingsScreen(
                    onBack = {},
                    onReTakePlacement = {},
                    onOpenPaywall = {},
                    vm = vm,
                )
            }
        }

        compose.onNodeWithText("در حال خواندن تنظیمات…").assertIsDisplayed()
        compose.onNodeWithText("سطح یادگیری")
            .assertDoesNotExist() // the invented A1 page is not drawn before the read

        gate.complete(Unit)
        compose.waitForIdle()

        compose.onNodeWithText("سطح یادگیری")
            .performScrollTo()
            .assertExists()
        compose.onNodeWithText("در حال خواندن تنظیمات…").assertDoesNotExist()
        // Design audit, item 7: Settings links to the sound page instead of holding the engine list.
        compose.onNodeWithText("صدا و گفتار").assertExists()
        compose.onNodeWithText("موتور صدا").assertDoesNotExist()
    }

    @Test
    fun `the sound page holds the engine list on its own`() {
        val vm = SettingsViewModel(
            settingsRepository = FakeSettingsRepository(),
            progressRepository = FakeProgressRepository(),
            knowledgeRepository = FakeKnowledgeRepository(),
            conversationRepository = FakeConversationRepository(),
            voiceNote = FakeVoiceNote(),
            companionStatus = MutableStateFlow(CompanionStatus.ABSENT),
            refreshCompanion = { false },
            accessTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                SoundScreen(onBack = {}, vm = vm)
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("صدا و گفتار").assertExists()
        compose.onNodeWithText("موتور صدا").assertExists()
        compose.onNodeWithText("سرعت صدا").assertExists()
    }

    @Test
    fun `home hides its secondary cards behind more until asked`() {
        val lessons = FakeLessonRepository()
        val progress = FakeProgressRepository()
        val reviews = FakeReviewRepository()
        val knowledge = FakeKnowledgeRepository()
        val companion = MutableStateFlow(CompanionStatus.ABSENT)
        val planner = DefaultLearningPlanner()
        val vm = HomeViewModel(
            settingsRepository = FakeSettingsRepository(trial = liveTrial()),
            lessonRepository = lessons,
            conversationRepository = FakeConversationRepository(),
            progressRepository = progress,
            reviewRepository = reviews,
            studyStats = progress.statsFlow,
            planner = planner,
            getTodayPlan = GetTodayPlanUseCase(
                lessons, reviews, progress, FakeSettingsRepository(), planner, knowledge,
                GetMissProfileUseCase(lessons, reviews),
            ),
            getFocusPlan = GetFocusPlanUseCase(knowledge, lessons),
            getSkillProfiles = GetSkillProfilesUseCase(knowledge, progress, reviews),
            companionStatus = companion,
            refreshCompanion = { false },
            contentStatus = MutableStateFlow(ContentStatus.READY),
            contentFailure = MutableStateFlow(null),
            seedContent = {},
            rebuildDatabase = { true },
            restartApp = { true },
            accessTickMillis = 0,
            dueTickMillis = 0,
        )

        compose.setContent {
            AppTheme {
                HomeScreen(
                    vm = vm,
                    onOpenLesson = {},
                    onOpenSettings = {},
                    onOpenReview = {},
                    onOpenPaywall = {},
                    onOpenConversation = { _ -> },
                    onOpenFocus = { _, _ -> },
                )
            }
        }

        compose.onNodeWithText("آماده یادگیری امروز؟", substring = true).assertIsDisplayed()
        // Design audit, item 5: the secondary cards start folded away, so the day's
        // own action is the only prominent call to action on Home.
        compose.onNodeWithText("شروع گفتگو").assertDoesNotExist()
        compose.onNodeWithText("بیشتر: مکالمه، مهارت‌ها و نظر شما")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("شروع گفتگو").performScrollTo().assertIsDisplayed()
    }
}
