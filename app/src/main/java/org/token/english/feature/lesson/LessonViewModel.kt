package org.token.english.feature.lesson

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.token.english.core.audio.AudioPlayer
import org.token.english.core.audio.Speaker
import org.token.english.core.audio.SpeechBus
import org.token.english.core.audio.SpeechError
import org.token.english.core.audio.SpeechState
import org.token.english.core.audio.VoiceNote
import org.token.english.core.common.ContentStatus
import org.token.english.core.common.runCatchingCancellable
import org.token.english.domain.engine.AdaptiveExerciseSelector
import org.token.english.domain.engine.ConversationScorer
import org.token.english.domain.engine.DefaultMasteryProfileEngine
import org.token.english.domain.engine.ExerciseDimension
import org.token.english.domain.engine.SpeakingVerdict
import org.token.english.domain.engine.SpokenWordFeedback
import org.token.english.domain.engine.StudyTimePolicy
import org.token.english.domain.model.Exercise
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.LearningStage
import org.token.english.domain.model.Lesson
import org.token.english.domain.model.LessonAttempt
import org.token.english.domain.model.LessonStagePlan
import org.token.english.domain.model.LessonStageProgress
import org.token.english.domain.model.LessonStageState
import org.token.english.domain.model.MasteryDimension
import org.token.english.domain.model.MasteryProfile
import org.token.english.domain.model.Skill
import org.token.english.domain.model.StageResume
import org.token.english.domain.model.VocabularyItem
import org.token.english.domain.model.shuffledForDisplay
import org.token.english.domain.repository.LessonRepository
import org.token.english.domain.repository.ProgressRepository
import org.token.english.domain.usecase.CompleteLessonUseCase
import org.token.english.domain.usecase.ExerciseOutcome
import org.token.english.domain.usecase.FocusPlan
import org.token.english.domain.usecase.GetFocusPlanUseCase
import org.token.english.domain.usecase.SubmitExerciseUseCase
import kotlin.random.Random

/**
 * One lesson session: **one active step at a time** out of the eight the plan
 * gives it (checklist Phase 2).
 *
 * The sequence, the membership of each step and the completion rules are the
 * domain model's ([LessonStagePlan], [LessonStageState]); this class only walks
 * them — it never re-derives an order or counts a visited screen as progress.
 */
data class LessonUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    /**
     * The bundle write failed, so this lesson does not exist yet — a different fact
     * from "the read threw", and the only one the retry can actually repair.
     */
    val contentFailed: Boolean = false,
    val lesson: Lesson? = null,
    val vocabulary: List<VocabularyItem> = emptyList(),
    /** Which of the eight steps this lesson actually has, in the authored order. */
    val plan: LessonStagePlan? = null,
    /** Active step plus the completed/skipped bookkeeping behind the progress bar. */
    val stageState: LessonStageState? = null,
    /** The active step's own exercises, in show order (empty for a teaching step). */
    val stageExercises: List<Exercise> = emptyList(),
    /** Cursor inside [stageExercises]. */
    val stageCursor: Int = 0,
    val selectedOption: Int? = null,
    val textAnswer: String = "",
    /**
     * The listening card's text was on screen while this question was answered: a copy, not a
     * comprehension result, so the answer is graded and advances but writes no evidence.
     */
    val transcriptShown: Boolean = false,
    val outcome: ExerciseOutcome? = null,
    val correctCount: Int = 0,
    /** Exercises missed at least once — marked in the summary (P4). */
    val weakAnswers: List<String> = emptyList(),
    /** Attempts made so far (a missed exercise may be asked again). */
    val askedCount: Int = 0,
    /**
     * Attempts and hits on the FIRST try at each exercise. A repeat the learner got
     * right after a miss is progress, not evidence the lesson landed: the summary
     * decides «تثبیت‌شده» / «نیاز به مرور» from these, not from [correctCount].
     */
    val firstAttemptAsked: Int = 0,
    val firstAttemptCorrect: Int = 0,
    /** Exercises still waiting in the current step's queue (excludes the current one). */
    val remainingCount: Int = 0,
    /** True when the just-answered exercise will be asked again later (a miss). */
    val repeatsCurrent: Boolean = false,
    val completed: Boolean = false,
    val isPlaying: Boolean = false,
    /** No English TTS voice on this device — the listening card falls back to text (B-3). */
    val audioUnavailable: Boolean = false,
    /** The last playback attempt failed (engine error) — show a retry hint (B-3). */
    val audioFailed: Boolean = false,
    /** The recogniser has the mic open right now (the `speaking` item). */
    val isListening: Boolean = false,
    /** The recogniser is still loading its model — the card shows that, not a mic. */
    val isPreparing: Boolean = false,
    /** The take's words so far, shown while the learner is still speaking. */
    val heardPartial: String = "",
    /** The last take's transcript: what the device heard, and what it graded. */
    val heardText: String = "",
    /**
     * The model sentence's own content words the take did not contain, in the order
     * they were authored. Empty when nothing was missed, and never a verdict — the
     * verdict is [ExerciseOutcome.spokenVerdict]; this only says *where* the gap was.
     */
    val missedWords: List<String> = emptyList(),
    /**
     * The take's own audio, once it was captured — the learner can hear exactly the
     * words the verdict was formed on. Null when the take captured nothing.
     */
    val takePath: String? = null,
    /** The learner's own take is playing right now. */
    val isPlayingTake: Boolean = false,
    /**
     * The last take ended without a single recognised word — a recogniser problem,
     * deliberately not a verdict. The learner is offered the mic again instead of
     * being told they said it wrong.
     */
    val unheard: Boolean = false,
    /** The take could not be produced at all (no mic, permission, model missing). */
    val recordingFailed: Boolean = false,
    /** Focused practice: the engine's decision this session obeys (B-1), else null. */
    val focus: FocusBanner? = null,
    /**
     * The kind of knowing this session's own answers showed to be weakest, or
     * `null` when nothing weak has been observed yet (B-1). The UI labels it.
     */
    val weakestDimension: MasteryDimension? = null,
) {
    val currentExercise: Exercise? get() = stageExercises.getOrNull(stageCursor)
    val answeredCorrectly: Boolean? get() = outcome?.correct
    val totalExercises: Int get() = stageExercises.size
    val activeStage: LearningStage? get() = stageState?.active

    /** The step is teaching material: no exercise to grade, Continue moves on. */
    val isTeachingStage: Boolean get() = activeStage != null && stageExercises.isEmpty()

    /** Overall lesson progress, over the completed **required** steps. */
    val lessonPercent: Int get() = stageState?.percent ?: 0

    /** Step n of the lesson's own sequence, and how many steps it has. */
    val stageNumber: Int
        get() = activeStage?.let { stage -> (stageState?.plan?.indexOf(stage) ?: -1) + 1 } ?: 0

    val stageTotal: Int get() = stageState?.plan?.stages?.size ?: 0

    /** True while the lesson still has a step after this one. */
    val hasNextStage: Boolean
        get() = activeStage?.let { stageState?.plan?.next(it) != null } ?: false

    val hasPreviousStage: Boolean
        get() = activeStage?.let { stageState?.plan?.previous(it) != null } ?: false

    /** Attempts total: done + pending + current — grows when a miss is re-queued. */
    val visibleTotal: Int get() = askedCount + remainingCount + 1

    /** Progress inside the active step's exercises. */
    val progress: Float
        get() = if (visibleTotal <= 0) 0f else askedCount.toFloat() / visibleTotal

    /** Accuracy on first tries only, 0..100. */
    val firstAttemptAccuracyPercent: Int
        get() = if (firstAttemptAsked == 0) 0 else (firstAttemptCorrect * 100) / firstAttemptAsked

    /**
     * The lesson landed on the first pass: at least [CONSOLIDATED_PERCENT] of the
     * exercises answered right the first time. Everything the learner fixed on the
     * repeat is deliberately not counted — that is what «نیاز به مرور» is for.
     */
    val isConsolidated: Boolean
        get() = firstAttemptAsked > 0 && firstAttemptAccuracyPercent >= CONSOLIDATED_PERCENT

    companion object {
        /** The mastery gate's bar for a lesson that does not need a review. */
        const val CONSOLIDATED_PERCENT = 80
    }
}

/**
 * The engine's decision for a focused session (checklist B-1): what is being
 * drilled, why now, and what has to be reached for it to count as fixed. The
 * screen renders this; it never decides any of it (technical spec §19).
 */
data class FocusBanner(
    val titleFa: String,
    val reasonFa: String,
    val masteryPercent: Int,
    val targetPercent: Int,
)

sealed interface LessonEvent {
    data class SelectOption(val index: Int) : LessonEvent
    data class TextAnswerChanged(val value: String) : LessonEvent

    /** The listening card's transcript appeared or was hidden (its copy is not evidence). */
    data class TranscriptShown(val shown: Boolean) : LessonEvent
    data object Submit : LessonEvent

    /**
     * Continue. [from] is the step the button was rendered for: a tap that lands
     * after the step has already moved on is ignored, instead of walking a second
     * step the learner never saw (a queued double-tap).
     */
    data class Next(val from: LearningStage? = null) : LessonEvent

    /** One step back inside the guided lesson; a completed step can be revisited. */
    data object Previous : LessonEvent

    /** Deliberately leaves an **optional** step. Never marks it completed. */
    data object SkipStage : LessonEvent

    data object ReplayAudio : LessonEvent

    /** Enters the practice step directly (a focused drill skips the teaching ones). */
    data object StartExercises : LessonEvent
    data class SpeakText(val text: String) : LessonEvent

    /**
     * Speaking practice (the `speaking` item): hear the model, then say the sentence.
     * The offline recogniser hears the take and [ConversationScorer] grades it — the
     * same seam, and the same bar, the lesson's own dialogue already uses.
     */
    data object StartTake : LessonEvent

    /** Closes the take; the verdict lands when the recogniser says the take is over. */
    data object StopTake : LessonEvent

    /**
     * Says the same sentence again after a take the scorer could not match. The
     * attempt already happened, so this is a repeat: one more try, counted once.
     */
    data object RetryTake : LessonEvent

    /**
     * Moves on without a verdict, for the install that cannot hear a take at all
     * (no mic, no permission, no model). Nothing is credited — this is the
     * record-and-compare path an install without the recogniser still gets.
     */
    data object ContinueUnassessed : LessonEvent

    /** Plays the take's own audio back: the "hear yourself" half of the practice. */
    data object PlayTake : LessonEvent
    data object StopTakePlayback : LessonEvent
}

/**
 * Lesson session state (checklist B-6): the repositories, use cases, audio seam
 * and foreground signal it actually uses, instead of the whole container.
 */
class LessonViewModel(
    private val lessonId: String,
    /** Where the offline bundle stands — not a bare "ready or not" (see [loadSession]). */
    private val contentStatus: StateFlow<ContentStatus>,
    /** Re-runs the bundle write; the error's retry needs it when the write failed. */
    private val seedContent: suspend () -> Boolean,
    private val lessonRepository: LessonRepository,
    private val progressRepository: ProgressRepository,
    private val submitExercise: SubmitExerciseUseCase,
    private val completeLesson: CompleteLessonUseCase,
    private val audioPlayer: AudioPlayer,
    private val speaker: Speaker,
    /**
     * Plays the take's audio back. The lesson does not use it to **record** any more
     * — one take through the recogniser is both heard and judged (TakeRecorder) —
     * so this is playback only.
     */
    private val voiceNote: VoiceNote,
    /**
     * The offline recogniser, taken the way the dialogue takes it: live state plus
     * start/stop. The lesson speaks through this platform seam and never touches
     * Vosk, AudioRecord or a Context (B-6) — a unit test drives a whole take.
     */
    private val speechState: StateFlow<SpeechState>,
    private val startRecognition: () -> Unit,
    private val stopRecognition: () -> Unit,
    private val isAppInForeground: () -> Boolean,
    /** Focused practice: the node whose block this session should run (B-1). */
    private val getFocusPlan: GetFocusPlanUseCase,
    /** Per-dimension mastery of this session's answers (audit §2/§6) — injected, not built here (B-6). */
    private val profileEngine: DefaultMasteryProfileEngine,
    /** Front-loads the dimension this session showed to be weakest (B-1). */
    private val selector: AdaptiveExerciseSelector,
    private val focusItemId: String? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    private var finished: Boolean = false

    /** Blocks a second submit() while the first grade is still in flight (double-tap). */
    private var submitting: Boolean = false

    /** Indices of the active step's exercises still to show; the head is removed. */
    private val pending = ArrayDeque<Int>()

    /** Exercises already re-asked once — a miss is repeated at most one time. */
    private val requeued = mutableSetOf<String>()

    /** Exercises already answered once: a second appearance is a repeat, not a first try. */
    private val firstTries = mutableSetOf<String>()

    /** Last value of the recogniser's listening flag, to detect the end of a take. */
    private var wasListening = false

    /**
     * The item the current (or last) take belongs to. A transcript that lands after the
     * session moved on belongs to the sentence it was recorded against, never to
     * whatever is on screen now.
     */
    private var takeExerciseId: String? = null

    /** Per-dimension mastery of this session's own answers (audit §2/§6). */
    private var profile: MasteryProfile = MasteryProfile()

    /**
     * The screen is foreground again. The engine is re-checked because the learner may have just
     * installed an English voice in the device's settings — that is where the transcript fallback's
     * own «نصب داده‌های صدا» sends them, and the old answer was terminal for the whole process.
     */
    fun onAudioResumed() = audioPlayer.refreshAvailability()

    /** Last time the learner acted here — study time stops crediting when this goes stale (P7). */
    private var lastInteractionAtMs: Long = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            // B-3: watch the TTS engine — when no English voice is available the
            // listening card switches to its text fallback instead of hanging.
            audioPlayer.isEnglishAvailable.collect { available ->
                _state.update { s ->
                    when (available) {
                        false -> s.copy(audioUnavailable = true, isPlaying = false)
                        true -> if (s.audioUnavailable) s.copy(audioUnavailable = false) else s
                        null -> s
                    }
                }
            }
        }
        viewModelScope.launch {
            // The take's own state, mirrored instead of guessed: mic open, model
            // loading, the words so far, and a failure that is never a verdict.
            speechState.collect { onSpeech(it) }
        }
        viewModelScope.launch {
            // The take's playback is the recorder seam's own state: the button says
            // "playing" because the player says so, not because a tap happened.
            voiceNote.isPlaying.collect { playing ->
                _state.update { it.copy(isPlayingTake = playing) }
            }
        }
        startLoading()
    }

    /** The load job, so a retry replaces it instead of racing it. */
    private var loadJob: Job? = null

    /**
     * Starts (or restarts) the load of this session.
     *
     * These reads used to sit directly in `init`'s `launch` with no guard at all:
     * a throw from any of them (a corrupt database file, a migration the installed
     * build cannot walk) ended the coroutine and left [LessonUiState.isLoading]
     * true forever — a spinner with no button, on the screen the learner cannot
     * study without (checklist P1-7). Every other screen had that guard through
     * `catchLoadFailure`; the lesson, the one screen that matters most, did not.
     */
    private fun startLoading(reseed: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                // A retry after a failed write runs the write itself: waiting again on
                // the same flag could only ever wait for a seed nobody starts.
                if (reseed) seedContent()
                loadSession()
            } catch (cancelled: CancellationException) {
                // A cancelled screen is not an error (B-9).
                throw cancelled
            } catch (t: Throwable) {
                onLoadFailure(t)
            }
        }
    }

    /**
     * The error state's action: run the same local load again.
     *
     * Nothing was written before the failure, so this is the identical work rather
     * than a repair — a second attempt is exactly what a transient read wants, and
     * a failing one ends in the same honest state instead of a spinner.
     */
    fun retry() {
        if (_state.value.isLoading) return
        val reseed = _state.value.contentFailed
        _state.update { it.copy(isLoading = true, error = null, contentFailed = false) }
        startLoading(reseed)
    }

    private fun onLoadFailure(error: Throwable) {
        // Never silent: the learner gets the state, the log gets the cause.
        android.util.Log.w("LessonViewModel", "lesson read failed", error)
        _state.update {
            it.copy(
                isLoading = false,
                error = "این درس خوانده نشد. درس‌ها و پیشرفت روی همین گوشی ذخیره شده‌اند؛ " +
                    "این خطا به اینترنت مربوط نیست. یک بار دیگر تلاش کن.",
            )
        }
    }

    /** The load itself — one suspend chain, so a failure has exactly one place to land. */
    private suspend fun loadSession() {
        // Hold the screen while the curriculum bundle is being written into Room — a
        // fresh install seeds in the background and must not show "lesson missing".
        //
        // Wait on the STATUS, not on "seeded": a failed write also ends the wait, so
        // the old boolean handed a seeded==false screen a lesson that was never
        // written, and the only thing it could say was «درس در دسترس نیست» — true,
        // unhelpful, and impossible to retry into success because nothing re-ran the
        // write. FAILED now stops here, names itself, and its retry reseeds.
        val status = contentStatus.first { it != ContentStatus.LOADING }
        if (status == ContentStatus.FAILED) {
            _state.update { it.copy(isLoading = false, contentFailed = true) }
            return
        }
        // Cross-session mastery (checklist B-1, Room v6): a returning learner's
        // session starts from the persisted per-dimension fold, so the selector
        // and the weakest-dimension read work from the FIRST exercise instead
        // of only after an in-session answer. An empty table (fresh install or
        // reset) leaves the profile exactly as before: no evidence, no steering.
        val persistedDimensions = progressRepository.getDimensionMastery()
        if (persistedDimensions.isNotEmpty()) {
            profile = MasteryProfile(byDimension = persistedDimensions)
        }
        val lesson = lessonRepository.getLesson(lessonId)
        // Display-time shuffles: option order and word-bank order derive from
        // the exercise id — stable per question, never gameable (P1/P4).
        val exercises = lessonRepository.getExercises(lessonId)
            // A dialogue turn is not a lesson exercise: it belongs to the
            // lesson's conversation, which asks, listens and grades the reply.
            // Inline it would only be a card the learner reads out loud once.
            .filterNot { it is Exercise.Speaking && it.question != null }
            .map { exercise ->
            when {
                exercise is Exercise.MultipleChoice -> exercise.shuffledForDisplay()
                exercise is Exercise.Translation && exercise.bank.isNotEmpty() ->
                    exercise.copy(bank = exercise.bank.shuffled(Random(exercise.id.hashCode())))

                else -> exercise
            }
        }
        // Focused practice (checklist B-1): when the learner arrived from the
        // engine's weak-spot card, the remediation engine decides which of the
        // lesson's exercises are evidence about that node and the session shows
        // only those, in the authored order. A subset, not a reshuffle.
        // runCatchingCancellable, not runCatching (checklist B-9): a cancelled
        // session must stop, not carry on and write state.
        val focus = focusItemId?.let { item ->
            runCatchingCancellable { getFocusPlan(item, System.currentTimeMillis()) }.getOrNull()
        }
        val focusedIds = focus?.exerciseIds.orEmpty()
        val sessionExercises = exercises.filter { it.id in focusedIds }.ifEmpty { exercises }
        if (lesson == null || sessionExercises.isEmpty()) {
            _state.update {
                it.copy(isLoading = false, error = "درس در دسترس نیست. محتوای ذخیره‌شده را بررسی کنید.")
            }
            return
        }
        val vocabulary = lessonRepository.getVocabulary(lessonId)
        val hasDialogue = runCatchingCancellable {
            lessonRepository.lessonIdsWithDialogue()
        }.getOrDefault(emptySet()).contains(lessonId)
        val plan = LessonStagePlan.of(
            lesson = lesson,
            vocabulary = vocabulary,
            exercises = sessionExercises,
            hasDialogue = hasDialogue,
        )
        val saved = lessonRepository.getLessonState(lessonId)
        // The recorded answers (Phase 2), read once: they decide where a reopened
        // step continues, and they hold the learner's own answers across a process
        // death — the cursor alone only knew *how far*, not *what was answered*.
        val history = runCatchingCancellable { lessonRepository.attempts(lessonId) }
            .getOrDefault(emptyList())
        val restored = buildList {
            saved?.completedStages.orEmpty()
                .mapNotNull(LearningStage::fromId)
                .forEach { add(LessonStageProgress(it, completed = true, completedAt = saved?.stageCompletedAt?.get(it.id))) }
            saved?.skippedStages.orEmpty()
                .mapNotNull(LearningStage::fromId)
                .forEach { add(LessonStageProgress(it, skipped = true)) }
        }
        // A focused block is a drill, not a first teach: it opens on the
        // exercises the engine picked. Otherwise the saved step wins, but only
        // when that step still exists in this plan and is not already done.
        val startStage = when {
            focus != null -> sessionExercises.firstOrNull()?.let(LearningStage::of)
                ?: LearningStage.PRACTICE
            saved?.completed == true -> plan.firstStage
            else -> saved?.stage
                ?.takeIf { plan.indexOf(it) >= 0 && saved.completedStages.contains(it.id).not() }
                ?: plan.firstStage
        }
        val base = LessonStageState(plan = plan, progress = restored, active = startStage)
        // Where a reopened step continues (Phase 2): the recorded answers decide,
        // not the saved cursor. A learner who answered the last question and was
        // killed before «ادامه», or a content update that reordered a step, both
        // left a cursor that points at the wrong question — the answers did not.
        // A lesson with no recorded answers (an install from before the log) keeps
        // its saved cursor rather than pretending it starts from scratch.
        val answeredHere = history
            .filter { it.stageId == startStage.id }
            .mapTo(mutableSetOf()) { it.exerciseId }
        val cursor = when {
            focus != null -> 0
            saved?.completed == true -> 0
            saved?.stage != startStage -> 0
            answeredHere.isEmpty() -> saved.currentIndex
            else -> StageResume.cursorFor(
                exerciseIds = plan.unitOf(startStage)?.exercises.orEmpty().map { it.id },
                answered = answeredHere,
            )
        }
        _state.update {
            it.copy(
                isLoading = false,
                lesson = lesson,
                vocabulary = vocabulary,
                plan = plan,
                focus = focus?.let { plan2 ->
                    FocusBanner(
                        titleFa = plan2.titleFa,
                        reasonFa = plan2.reasonFa,
                        masteryPercent = (plan2.mastery * 100).toInt(),
                        targetPercent = (plan2.reassessThreshold * 100).toInt(),
                    )
                },
            )
        }
        enterStage(base, startStage, cursor)
    }

    fun onEvent(event: LessonEvent) {
        lastInteractionAtMs = System.currentTimeMillis()
        when (event) {
            is LessonEvent.SelectOption -> _state.update {
                if (it.outcome != null) it else it.copy(selectedOption = event.index)
            }

            is LessonEvent.TextAnswerChanged -> _state.update {
                if (it.outcome != null) it else it.copy(textAnswer = event.value)
            }

            LessonEvent.Submit -> submit()

            is LessonEvent.TranscriptShown ->
                _state.update { it.copy(transcriptShown = event.shown) }
            is LessonEvent.Next -> next(event.from)
            LessonEvent.Previous -> previous()
            LessonEvent.SkipStage -> skipStage()
            LessonEvent.ReplayAudio -> playAudio()
            // «شروع تمرین‌ها» jumps past the teaching steps to the first step that
            // actually asks something — practice in almost every lesson, but the
            // speaking step when the session is a dialogue drill.
            LessonEvent.StartExercises -> _state.value.stageState?.let { set ->
                val first = set.plan.stages.firstOrNull { it.exercises.isNotEmpty() }?.stage
                if (first != null) enterStage(set, first)
            }

            LessonEvent.StartTake -> startTake()
            LessonEvent.StopTake -> stopRecognition()
            LessonEvent.RetryTake -> retryTake()
            LessonEvent.ContinueUnassessed -> continueUnassessed()
            LessonEvent.PlayTake -> playTake()
            LessonEvent.StopTakePlayback -> voiceNote.stopPlayback()
            // One voice at a time: the model never plays into an open mic.
            is LessonEvent.SpeakText -> {
                if (_state.value.isListening) return
                if (audioPlayer.isEnglishAvailable.value == false) {
                    // No English voice on this device — say so instead of hanging
                    // on "در حال پخش…" (the sentence is already on screen).
                    _state.update { it.copy(isPlaying = false, audioFailed = true) }
                } else {
                    _state.update { it.copy(isPlaying = true, audioFailed = false) }
                    speaker.speak(
                        text = event.text,
                        onDone = { _state.update { it.copy(isPlaying = false) } },
                        onError = {
                            _state.update { it.copy(isPlaying = false, audioFailed = true) }
                        },
                    )
                }
            }
        }
    }

    /**
     * Opens [stage] of [base]: its own exercises become the session list, its
     * cursor is honoured on a resume, and the step is recorded as visited. Room
     * is written here, not on screen composition, so merely rendering a step
     * never moves progress.
     */
    private fun enterStage(base: LessonStageState, stage: LearningStage, cursor: Int = 0) {
        // The step this session is leaving may have had the mic open: a take belongs
        // to the sentence it was recorded against, never to the next step.
        abandonTake()
        val unit = base.plan.unitOf(stage)
        val list = unit?.exercises.orEmpty()
        val index = cursor.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        pending.clear()
        pending.addAll((index + 1) until list.size)
        // The review step IS the lesson's summary: opening it is completing it,
        // so the bar reads 100% while the learner reads the result instead of
        // stalling one step short.
        val stageState = if (stage == LearningStage.REVIEW) {
            base.withCompleted(stage, at = System.currentTimeMillis()).withActive(stage)
        } else {
            base.withActive(stage)
        }
        _state.update {
            it.copy(
                stageState = stageState,
                stageExercises = list,
                stageCursor = index,
                selectedOption = null,
                textAnswer = "",
                outcome = null,
                repeatsCurrent = false,
                remainingCount = pending.size,
                audioFailed = false,
                heardText = "",
                heardPartial = "",
                missedWords = emptyList(),
                unheard = false,
                recordingFailed = false,
                // A new question starts with no transcript on screen: a flag left over from the
                // previous step would describe a card the learner is no longer looking at.
                transcriptShown = false,
                completed = stage == LearningStage.REVIEW,
            )
        }
        persistStage()
        if (list.getOrNull(index) is Exercise.Listening) playAudio()
        // The review step IS the summary: completing it completes the lesson.
        if (stage == LearningStage.REVIEW) finishLesson()
    }

    /** Writes the active step and its bookkeeping, so a restart resumes here. */
    private fun persistStage() {
        val s = _state.value
        val stageState = s.stageState ?: return
        val completed = stageState.progress.filter { it.completed }.map { it.stage.id }.toSet()
        val skipped = stageState.progress.filter { it.skipped }.map { it.stage.id }.toSet()
        // When each finished step was finished (Phase 2) — a recorded fact, not an
        // inference from the order the steps happen to be in.
        val completedAt = stageState.progress
            .mapNotNull { entry -> entry.completedAt?.let { entry.stage.id to it } }
            .toMap()
        viewModelScope.launch {
            lessonRepository.saveLessonStage(
                lessonId = lessonId,
                stageId = stageState.active.id,
                completedStages = completed,
                skippedStages = skipped,
                completedAt = completedAt,
            )
            lessonRepository.saveLessonIndex(lessonId, s.stageCursor)
        }
    }

    /**
     * Opens the mic for this item's own sentence.
     *
     * The recogniser is constrained to the answers the content authored **before** the
     * service opens the mic, exactly as the dialogue does: an open vocabulary mishears
     * accented English often enough that a correct take reads as a miss, and the same
     * list lets the service close the take as soon as the sentence is complete.
     */
    private fun startTake() {
        val s = _state.value
        val exercise = s.currentExercise as? Exercise.Speaking ?: return
        if (s.outcome != null) return
        // A second tap while this take is already live must not queue a second START: the
        // service's `start()` has no such guard (it announces `isPreparing` and queues the
        // intent), so two taps would put two capture loops on one microphone. `isPreparing`
        // counts as live because the tap that lands during the model load is the same bug
        // with worse timing — the mic opens later, from a request the learner forgot.
        if (s.isListening || s.isPreparing) return
        // One voice at a time: the take's playback stops before the mic opens.
        voiceNote.stopPlayback()
        SpeechBus.grammar = ConversationScorer.speechGrammar(exercise.referenceAnswers)
        SpeechBus.acceptedAnswers = exercise.referenceAnswers
        // A beginner pausing to find the next word is not finished (checklist 1.5).
        SpeechBus.hesitant = s.lesson?.level == LearningLevel.A1
        silenceModel()
        takeExerciseId = exercise.id
        _state.update {
            it.copy(
                unheard = false,
                recordingFailed = false,
                heardText = "",
                heardPartial = "",
                missedWords = emptyList(),
            )
        }
        startRecognition()
        // The take is on its way before the service has said so: `isPreparing` used to arrive only
        // with the service's first emission, so two taps inside that window both passed the guard
        // above. Marked here; the service's own state (or a failure it publishes) clears it.
        _state.update { it.copy(isPreparing = true) }
    }

    /**
     * The recogniser's state, mirrored into the screen — and the single place a take
     * is graded, when it ends.
     *
     * Grading on every update would show «تلاش دوباره» for the first half of a
     * sentence the learner is still saying, so the take has to be **over**. A take
     * that broke off (recorder died, permission revoked, model missing) is an app
     * failure and never a language mistake.
     */
    private fun onSpeech(s: SpeechState) {
        val takeEnded = wasListening && !s.isListening
        wasListening = s.isListening
        // A take belongs to the item it was said for: once this screen abandoned it
        // (`takeExerciseId == null`), a late emission is about a sentence nobody is
        // answering now. Its words and its WAV must not be adopted — otherwise the
        // next item offers «پخش صدای خودت» for another exercise's take.
        val ownsTake = takeExerciseId != null
        _state.update {
            it.copy(
                isListening = s.isListening,
                isPreparing = s.isPreparing,
                heardPartial = s.partial,
                heardText = if (ownsTake) s.finalText.ifBlank { it.heardText } else it.heardText,
                // The take's audio arrives with the emission that ends the take; a
                // later one without a path must not erase a take that has one.
                takePath = if (ownsTake) s.takePath ?: it.takePath else it.takePath,
                recordingFailed = s.error != SpeechError.NONE,
            )
        }
        if (!ownsTake) return
        if (s.error != SpeechError.NONE) return
        if (takeEnded) gradeTake(s.finalText.trim())
    }

    /**
     * Grades the take that just ended.
     *
     * A take with no words is not an answer — it is the recogniser failing to hear —
     * so the learner gets the mic again instead of a verdict. A [SpeakingVerdict.RETRY]
     * transcript writes **nothing** to the graph, exactly as a dialogue turn does not:
     * the app cannot tell a wrong sentence from a misheard one, and a mastery penalty
     * would be that same accusation, only harder to see. It still counts as a miss on
     * the lesson's own bar, because an attempt was made and the sentence did not land.
     */
    private fun gradeTake(spoken: String) {
        val s = _state.value
        val exercise = s.currentExercise as? Exercise.Speaking ?: return
        // The take belonged to an item this session has already left: its words are
        // not an answer to whatever is on screen now.
        if (exercise.id != takeExerciseId) return
        takeExerciseId = null
        if (s.outcome != null) return
        if (spoken.isBlank()) {
            _state.update { it.copy(unheard = true) }
            return
        }
        val verdict = ConversationScorer.assessBest(spoken, exercise.referenceAnswers)
        // The words behind that verdict: the sentence the take came closest to, so
        // «نزدیک بود» can say which word it did not hear instead of leaving the
        // learner to guess from a five-word mystery.
        val target = ConversationScorer.bestTarget(spoken, exercise.referenceAnswers)
            ?: exercise.referenceAnswers.firstOrNull().orEmpty()
        val missed = SpokenWordFeedback.of(spoken, target).missed
        val outcome = ExerciseOutcome(
            correct = verdict != SpeakingVerdict.RETRY,
            correctAnswer = exercise.referenceAnswers.firstOrNull().orEmpty(),
            skill = exercise.skill ?: Skill.SPEAKING,
            almostCorrect = verdict == SpeakingVerdict.NEAR,
            spokenVerdict = verdict,
        )
        if (verdict == SpeakingVerdict.RETRY) {
            // Nothing the app can attribute to the learner: no claim, no node, no meter.
            showOutcome(exercise, outcome, firstTry = firstTries.add(exercise.id), missed = missed)
            return
        }
        submitTake(exercise, spoken, outcome, missed)
    }

    /**
     * A spoken take as evidence: the same rows a typed answer writes — the day's claim,
     * the curriculum nodes, the skill meter and its own history row, in one transaction.
     * A spoken answer is not a lesser kind of answer (checklist 0.1).
     *
     * A failed write keeps the verdict on screen: the scorer really did hear that
     * sentence, and an answer nobody managed to save is not a wrong answer.
     */
    private fun submitTake(
        exercise: Exercise,
        spoken: String,
        outcome: ExerciseOutcome,
        missed: List<String> = emptyList(),
    ) {
        if (submitting) return
        submitting = true
        val firstTry = firstTries.add(exercise.id)
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val stageId = _state.value.stageState?.active?.id ?: LearningStage.SPEAKING.id
                runCatchingCancellable {
                    progressRepository.inTransaction {
                        submitExercise(exercise, outcome, now).also { graded ->
                            lessonRepository.recordAttempt(
                                LessonAttempt(
                                    lessonId = lessonId,
                                    stageId = stageId,
                                    exerciseId = exercise.id,
                                    answer = spoken,
                                    correct = graded.correct,
                                    at = now,
                                ),
                            )
                        }
                    }
                }.onFailure { error ->
                    android.util.Log.w("LessonViewModel", "speech evidence not recorded", error)
                }
                foldDimension(exercise, outcome.correct)
                showOutcome(exercise, outcome, firstTry, missed)
            } finally {
                submitting = false
            }
        }
    }

    /**
     * Says the sentence again after a [SpeakingVerdict.RETRY].
     *
     * The attempt already happened and was already counted as a miss on the lesson's
     * bar, so this only clears the verdict and reopens the mic: the retry is a repeat,
     * and `firstTries` keeps the second answer from being counted as the first one.
     */
    private fun retryTake() {
        val s = _state.value
        if (s.outcome?.spokenVerdict != SpeakingVerdict.RETRY) return
        _state.update { it.copy(outcome = null, repeatsCurrent = false) }
        startTake()
    }

    /**
     * Accepts the item without a verdict, for an install that cannot hear a take at
     * all. The outcome exists only to unlock «ادامه»: nothing is written to a skill
     * track or a node, and the counts below are deliberately untouched, because an
     * unassessed take is not a hit the summary should quote.
     */
    private fun continueUnassessed() {
        val s = _state.value
        if (s.outcome != null) return
        val speaking = s.currentExercise as? Exercise.Speaking ?: return
        abandonTake()
        _state.update {
            it.copy(
                outcome = ExerciseOutcome(
                    correct = true,
                    correctAnswer = speaking.referenceAnswers.firstOrNull().orEmpty(),
                    skill = speaking.skill ?: Skill.SPEAKING,
                ),
                askedCount = it.askedCount + 1,
                repeatsCurrent = false,
            )
        }
    }

    /**
     * Stops the mic without grading what it heard: the item the take belonged to is
     * gone (another exercise, another step, a closed screen).
     */
    private fun abandonTake() {
        voiceNote.stopPlayback()
        // Unconditional, and cheap: the service itself refuses a stop when no take is
        // live (`SpeechBus.isLive`), which is what keeps a step change from starting a
        // foreground service just to tear it down. Guarding here instead left a window —
        // a take requested a moment ago is not yet visible in this state — in which the
        // microphone was already asked for and then never cancelled.
        stopRecognition()
        // reset() emits a blank state; wasListening must follow it so that blank
        // emission is not mistaken for the end of a take.
        SpeechBus.reset()
        wasListening = false
        takeExerciseId = null
        _state.update {
            it.copy(isListening = false, isPreparing = false, takePath = null, isPlayingTake = false)
        }
    }

    /**
     * Plays the take's own audio — the words the verdict was formed on.
     *
     * Silence is the point here too: the model and the take never overlap, so the
     * learner is not asked to tell two English voices apart.
     */
    private fun playTake() {
        val path = _state.value.takePath ?: return
        silenceModel()
        voiceNote.playFile(path)
    }

    private fun submit() {
        val s = _state.value
        if (s.outcome != null || submitting) return
        val exercise = s.currentExercise ?: return
        val answer = when (exercise) {
            is Exercise.MultipleChoice -> exercise.options.getOrNull(s.selectedOption ?: return) ?: return
            else -> s.textAnswer
        }
        if (answer.isBlank()) return
        // Consumed here, not per step: the flag describes the answer being submitted, and a
        // later step must not inherit it.
        val transcriptShown = s.transcriptShown
        if (transcriptShown) _state.update { it.copy(transcriptShown = false) }
        submitting = true
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val stageId = s.stageState?.active?.id ?: LearningStage.PRACTICE.id
                // ONE answer is several rows: the day's claim, the skill meter, the
                // curriculum nodes and the answer's own history. They are written as one
                // transaction (checklist 0.1), so a crash between them rolls the whole
                // answer back and the question counts as unanswered — never as half a
                // fact (evidence with no answer to resume from, or the reverse).
                //
                // The history row is written even when the day's claim refused the answer:
                // a retry is history, and this row is what a reopened step resumes from.
                val outcome = runCatchingCancellable {
                    progressRepository.inTransaction {
                        submitExercise(exercise, answer, now, transcriptShown).also { graded ->
                            lessonRepository.recordAttempt(
                                LessonAttempt(
                                    lessonId = lessonId,
                                    stageId = stageId,
                                    exerciseId = exercise.id,
                                    answer = answer,
                                    correct = graded.correct,
                                    at = now,
                                ),
                            )
                        }
                    }
                }.getOrElse {
                    // Nothing reached the disk (the transaction rolled back as a whole),
                    // but the tap must still get a verdict: grade it with no evidence
                    // instead of leaving the learner staring at their own answer. The
                    // answer is not pretended to be saved — the step asks it again, which
                    // is the honest state after a failed write.
                    submitExercise.grade(exercise, answer, transcriptShown)
                }
                // First try or repeat: the summary's «تثبیت‌شده» verdict is about
                // the first pass only, so a fix on the repeat cannot hide a gap.
                val firstTry = firstTries.add(exercise.id)
                foldDimension(exercise, outcome.correct)
                showOutcome(exercise, outcome, firstTry)
            } finally {
                submitting = false
            }
        }
    }

    /**
     * The answer is evidence about a *kind of knowing* too (audit §2): folding it keeps
     * the session's own weakness visible and lets the selector steer the rest of the
     * session with it (B-1).
     *
     * Cross-session (B-1, Room v6): the dimension this answer moved is persisted so the
     * NEXT session seeds from it instead of starting blind. Guarded on purpose — the
     * fold is session *input*, not evidence about what was learned (docs/debt.md), so
     * losing it costs one stale seed, while an unguarded throw here killed the coroutine
     * before the verdict was rendered, leaving the learner staring at their own answer
     * with a button that did nothing (checklist P1-7).
     */
    private suspend fun foldDimension(exercise: Exercise, correct: Boolean) {
        val moved = ExerciseDimension.dimensionOf(exercise)
        val updatedProfile = profileEngine.apply(profile, moved, correct)
        profile = updatedProfile
        updatedProfile.byDimension[moved]?.let { mastery ->
            runCatchingCancellable { progressRepository.setDimensionMastery(moved, mastery) }
        }
    }

    /**
     * Puts one graded answer on screen: the counts, the summary's own bookkeeping and
     * the banner's inputs. Shared by a typed answer and a spoken take, so the two can
     * never disagree about what one attempt is worth.
     */
    private fun showOutcome(
        exercise: Exercise,
        outcome: ExerciseOutcome,
        firstTry: Boolean,
        missed: List<String> = emptyList(),
    ) {
        _state.update {
            it.copy(
                outcome = outcome,
                // Only a take that fell short has a gap worth naming: a CORRECT
                // verdict already heard every content word, so the list would be
                // empty anyway and an unrelated path leaves it cleared.
                missedWords = if (outcome.spokenVerdict == SpeakingVerdict.NEAR ||
                    outcome.spokenVerdict == SpeakingVerdict.RETRY
                ) {
                    missed
                } else {
                    it.missedWords
                },
                weakestDimension = weakestDimensionOf(profile, it.stageExercises),
                correctCount = if (outcome.correct) it.correctCount + 1 else it.correctCount,
                // Misses are marked so the summary can point them out (P4).
                weakAnswers = if (outcome.correct) {
                    it.weakAnswers
                } else {
                    (it.weakAnswers + outcome.correctAnswer).distinct()
                },
                askedCount = it.askedCount + 1,
                firstAttemptAsked = if (firstTry) it.firstAttemptAsked + 1 else it.firstAttemptAsked,
                firstAttemptCorrect = if (firstTry && outcome.correct) {
                    it.firstAttemptCorrect + 1
                } else {
                    it.firstAttemptCorrect
                },
                // Not yet re-queued (that happens in next()) — used for the
                // final-button label so «پایان درس» never lies.
                repeatsCurrent = !outcome.correct && exercise.id !in requeued,
            )
        }
    }

    private fun next(from: LearningStage? = null) {
        val s = _state.value
        val stageState = s.stageState ?: return
        val stage = stageState.active
        // The tap belonged to a step this session has already left: a teaching step
        // has nothing to gate it, so honouring it would skip the card that replaced
        // the button. Only the screen supplies [from]; the events in tests may not.
        if (from != null && from != stage) return
        // A teaching step has nothing to grade: Continue is the completion.
        if (s.isTeachingStage) {
            completeStage(stageState)
            return
        }
        if (s.outcome == null) return
        // Wrong answer → ask the SAME exercise again later in this session (P4),
        // but only once so the session is guaranteed to end.
        val current = s.currentExercise
        if (s.answeredCorrectly == false && current != null && requeued.add(current.id)) {
            pending.addLast(s.stageCursor)
        }
        val nextIndex = pickNextIndex(s)
        if (nextIndex == null) {
            completeStage(stageState)
            return
        }
        // A take belongs to the sentence it was recorded against, so the next
        // item starts with the mic closed and nothing heard.
        abandonTake()
        // A repeat shows the same question in a NEW order (P4 follow-through): the
        // learner who just missed it could otherwise answer from the position they
        // remembered instead of from the answer.
        val exercises = s.stageExercises.toMutableList()
        val next = exercises.getOrNull(nextIndex)
        if (next != null && next.id in firstTries) exercises[nextIndex] = respaced(next)
        _state.update {
            it.copy(
                stageExercises = exercises,
                stageCursor = nextIndex,
                selectedOption = null,
                textAnswer = "",
                outcome = null,
                remainingCount = pending.size,
                repeatsCurrent = false,
                audioFailed = false,
                heardText = "",
                heardPartial = "",
                missedWords = emptyList(),
                unheard = false,
                recordingFailed = false,
            )
        }
        viewModelScope.launch {
            lessonRepository.saveLessonIndex(lessonId, nextIndex)
        }
        // Check the NEW exercise (the update above already advanced the cursor).
        if (s.stageExercises.getOrNull(nextIndex) is Exercise.Listening) playAudio()
    }

    /** Marks the active step done and opens the next one; the last one finishes. */
    private fun completeStage(stageState: LessonStageState) {
        val stage = stageState.active
        val done = stageState.withCompleted(stage, at = System.currentTimeMillis())
        val nextStage = done.plan.next(stage)
        if (nextStage == null) {
            _state.update { it.copy(stageState = done) }
            persistStage()
            finishLesson()
            return
        }
        enterStage(done, nextStage)
    }

    private fun previous() {
        val s = _state.value
        val stageState = s.stageState ?: return
        val previous = stageState.plan.previous(stageState.active) ?: return
        enterStage(stageState, previous)
    }

    /**
     * Leaves an **optional** step (listening, speaking) without completing it: the
     * skip is recorded as a skip, never as mastery (checklist Phase 1/4).
     */
    private fun skipStage() {
        val s = _state.value
        val stageState = s.stageState ?: return
        val stage = stageState.active
        if (stage.required) return
        val skipped = stageState.withSkipped(stage)
        val nextStage = skipped.plan.next(stage)
        if (nextStage == null) {
            _state.update { it.copy(stageState = skipped) }
            persistStage()
            finishLesson()
            return
        }
        enterStage(skipped, nextStage)
    }

    /**
     * Picks which queued exercise comes next (checklist B-1). The authored order
     * stands until the learner's own answers justify a change: the
     * [AdaptiveExerciseSelector] front-loads the dimension this session has shown
     * to be weakest. With no evidence yet the sort is stable, so a fresh step runs
     * exactly as authored — and a miss still comes back later in the step.
     */
    private fun pickNextIndex(s: LessonUiState): Int? {
        val candidates = pending.toList()
        if (candidates.size <= 1) return pending.removeFirstOrNull()
        val chosen = selector.order(candidates.map { s.stageExercises[it] }, profile).firstOrNull()
            ?: return pending.removeFirstOrNull()
        val index = candidates.first { s.stageExercises[it].id == chosen.id }
        pending.remove(index)
        return index
    }

    /**
     * The same exercise with its answer positions moved: options re-shuffled with a
     * different variant, word bank re-ordered. Nothing else about it changes.
     */
    private fun respaced(exercise: Exercise): Exercise = when (exercise) {
        is Exercise.MultipleChoice -> exercise.shuffledForDisplay(variant = 1)
        is Exercise.Translation -> if (exercise.bank.isEmpty()) {
            exercise
        } else {
            exercise.copy(bank = exercise.bank.shuffled(Random(exercise.id.hashCode() + 1)))
        }

        else -> exercise
    }

    /**
     * The kind of knowing the session has shown to be weakest, or `null`. An
     * untouched dimension is unseen rather than weak, and a consolidated one is no
     * weakness at all (checklist B-1) — only an observed gap is named.
     */
    private fun weakestDimensionOf(profile: MasteryProfile, exercises: List<Exercise>): MasteryDimension? {
        if (profile.byDimension.isEmpty()) return null
        val weakest = profile.weakestOf(exercises.map { ExerciseDimension.dimensionOf(it) }.distinct())
            ?: return null
        val observed = profile.isEstablished(weakest) &&
            profile.masteryOf(weakest) < AdaptiveExerciseSelector.STRONG_THRESHOLD
        return if (observed) weakest else null
    }

    private fun finishLesson() {
        if (finished) return
        finished = true
        viewModelScope.launch {
            completeLesson(lessonId, System.currentTimeMillis())
            _state.update { it.copy(completed = true) }
        }
    }

    private fun playAudio() {
        val exercise = _state.value.currentExercise as? Exercise.Listening ?: return
        // No English voice → the card already shows the text fallback; do not
        // pretend to play (isPlaying would hang on "در حال پخش…").
        if (audioPlayer.isEnglishAvailable.value == false) return
        _state.update { it.copy(isPlaying = true, audioFailed = false) }
        speaker.speak(
            text = exercise.audioText,
            onDone = { _state.update { it.copy(isPlaying = false) } },
            onError = { _state.update { it.copy(isPlaying = false, audioFailed = true) } },
        )
    }

    /**
     * One study-time sample from the screen's lifecycle ticker (P7): a tick is
     * credited only while the app is in the foreground AND the learner has acted
     * within [StudyTimePolicy.IDLE_CAP_MILLIS]. Merely sitting on an open lesson
     * stops filling the daily goal; the screen drives the ticking, so a lesson
     * on the back stack ticks at all only while it is the resumed screen.
     */
    fun onStudyTick(nowMs: Long = System.currentTimeMillis()) {
        if (!isAppInForeground()) return
        if (!StudyTimePolicy.credits(lastInteractionAtMs, nowMs)) return
        viewModelScope.launch {
            progressRepository.addStudySeconds(StudyTimePolicy.TICK_SECONDS)
        }
    }

    /**
     * The model must not talk over the learner's own take (or the other way
     * round): every start silences whatever was playing.
     */
    private fun silenceModel() {
        audioPlayer.stop()
        _state.update { it.copy(isPlaying = false) }
    }

    /**
     * The microphone and the speakers are hardware someone else may be using:
     * when the app goes to the background or the lesson screen closes, both stop
     * (no recording left running behind a home screen).
     */
    fun onAudioInterrupted() {
        abandonTake()
        audioPlayer.stop()
        _state.update { it.copy(isPlaying = false) }
    }

    override fun onCleared() {
        onAudioInterrupted()
    }
}
