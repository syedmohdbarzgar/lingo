package org.token.english.feature.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.token.english.core.audio.SpeechBus
import org.token.english.core.audio.SpeechError
import org.token.english.core.audio.SpeechState
import org.token.english.core.audio.VoiceNote
import org.token.english.core.common.ContentStatus
import org.token.english.core.common.persianCountPair
import org.token.english.core.common.runCatchingCancellable
import org.token.english.core.audio.Speaker
import org.token.english.domain.engine.ConversationScorer
import org.token.english.domain.engine.ConversationStage
import org.token.english.domain.engine.ConversationStages
import org.token.english.domain.engine.FreeSentenceCheck
import org.token.english.domain.engine.SpeakingVerdict
import org.token.english.domain.engine.SpokenWordFeedback
import org.token.english.domain.engine.owedConversation
import org.token.english.domain.model.AnswerChecker
import org.token.english.domain.model.Exercise
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.Lesson
import org.token.english.domain.repository.ConversationRepository
import org.token.english.domain.repository.LessonRepository
import org.token.english.domain.usecase.RecordConversationTurnUseCase

/**
 * One exchange of the practice conversation: the partner (the device) says
 * [partnerLine], the learner replies with [answer].
 *
 * Both lines come from the lesson's own `speaking` item — the partner's line is
 * authored next to the answer in the bundle, so a conversation always practises
 * the structure its lesson taught (book a table, ask directions, hedge a promise).
 */
data class DialogueTurn(
    val exerciseId: String,
    val lessonId: String,
    /** Persian lesson title: a turn is never a loose sentence, it belongs to a lesson. */
    val lessonTitleFa: String,
    /** The lesson's CEFR level — an A1 turn gets longer to answer (checklist 1.5). */
    val level: LearningLevel,
    /**
     * The partner's English line, spoken by the device. Null on a plain
     * repeat-the-model item, where the thing to say *is* the model.
     */
    val partnerLine: String?,
    /** Persian gloss of [partnerLine], so the learner never has to guess what was asked. */
    val partnerLineFa: String?,
    /** Persian description of what the learner should reply. */
    val taskFa: String,
    /**
     * Every English reply this turn accepts, the model one first. The bundle
     * authors equivalents ("yes please" / "a table for two, please") and the take
     * is graded against all of them — grading only the first failed a learner who
     * said a sentence the content itself lists.
     */
    val answers: List<String>,
    /** Persian note on the structure (the exercise's own explanation), shown after a miss. */
    val tipFa: String?,
    /**
     * Four options for the choice rung: the authored reply plus three wrong replies.
     * Empty until the turn list has been assembled (the distractor pool is the
     * lesson's other turns), so a single turn still keeps this field optional.
     */
    val choiceOptions: List<String> = emptyList(),
    /**
     * One or two content words of [answer] the free sentence must use. Derived from
     * the turn's own reply, so no extra content field is needed.
     */
    val requiredWords: List<String> = ConversationStages.requiredWords(answers.firstOrNull().orEmpty()),
) {
    /** The authored reply, shown to the learner as the sentence to say. */
    val answer: String get() = answers.first()

    /** Minimum words for the free sentence: at least three and more than its cues. */
    val freeMinWords: Int get() = ConversationStages.minWords(requiredWords)
}

/** A finished exchange, kept on screen as the conversation's transcript. */
data class AnsweredTurn(
    val turn: DialogueTurn,
    val said: String,
    val verdict: SpeakingVerdict,
)

data class ConversationUiState(
    val isLoading: Boolean = true,
    /**
     * The bundle write failed, so no dialogue reached Room. A different fact from
     * "this bundle has no dialogues" — and the only one the retry can repair.
     */
    val contentFailed: Boolean = false,
    /** The dialogue read itself threw (a database that cannot be opened). Retryable. */
    val loadFailed: Boolean = false,
    val turns: List<DialogueTurn> = emptyList(),
    /** The lesson whose dialogue this is — the whole practice belongs to it. */
    val lessonId: String? = null,
    val lessonTitleFa: String = "",
    /** Where the exchange happens ("در فرودگاه — باجهٔ تحویل بار"). */
    val sceneFa: String? = null,
    /** Who the learner is talking to ("مأمور فرودگاه"). */
    val partnerFa: String? = null,
    val index: Int = 0,
    /** The rung of the current turn: repeat → choose → free sentence (v119). */
    val stage: ConversationStage = ConversationStage.REPEAT,
    /** The option tapped on the choice rung, by index into [DialogueTurn.choiceOptions]. */
    val selectedOption: Int? = null,
    /** True when [selectedOption] is the turn's authored reply; null before a choice. */
    val choiceCorrect: Boolean? = null,
    /** The free sentence typed on the last rung. */
    val freeText: String = "",
    /** Live check of [freeText] against the turn's required words and word floor. */
    val freeCheck: FreeSentenceCheck? = null,
    /** Exchanges already answered, oldest first — the conversation so far. */
    val history: List<AnsweredTurn> = emptyList(),
    val isListening: Boolean = false,
    /** Model being copied/loaded on the first take. */
    val isPreparing: Boolean = false,
    /**
     * The partner's line is being spoken. The mic is unavailable while this is
     * true: a recogniser that hears the device's own voice transcribes the
     * partner's question as the learner's answer.
     */
    val isPartnerSpeaking: Boolean = false,
    /** Live text while the learner speaks. */
    val partial: String = "",
    /**
     * Everything the recogniser has settled in this take, across pauses. The first
     * version replaced this at every utterance boundary, which wiped the sentence
     * whenever the learner breathed — see SpeechRecognitionService.
     */
    val finalText: String = "",
    /**
     * This turn's take as audio, so the learner can hear the words the verdict was
     * formed on. Null when the take captured nothing, or when the answer was typed.
     */
    val takePath: String? = null,
    /** This turn's take is playing right now. */
    val isPlayingTake: Boolean = false,
    /**
     * The reply's own content words the take did not contain — the words behind a
     * «نزدیک» verdict, so the learner knows which one to fix. Empty when nothing was
     * missed, and never a verdict of its own.
     */
    val missedWords: List<String> = emptyList(),
    /** Set once the take is graded; cleared when a new take starts. */
    val verdict: SpeakingVerdict? = null,
    /**
     * The take ended without a single recognised word. A recogniser/volume
     * problem, deliberately not a [SpeakingVerdict]: a learner must never be shown
     * "wrong answer" for a take the app never heard.
     */
    val unheard: Boolean = false,
    val error: SpeechError = SpeechError.NONE,
    /** This turn's answer came from the keyboard, so the transcript is not "what you said". */
    val answeredByTyping: Boolean = false,
) {
    val current: DialogueTurn? get() = turns.getOrNull(index)

    /** True on the last turn, so the final button can say «پایان گفتگو». */
    val isLastTurn: Boolean get() = turns.isNotEmpty() && index == turns.lastIndex

    /** Persian label of the current rung, shown above the turn. */
    val stageLabel: String
        get() = when (stage) {
            ConversationStage.REPEAT -> "مرحلهٔ ۱ از ۳ · تکرار"
            ConversationStage.CHOOSE -> "مرحلهٔ ۲ از ۳ · انتخاب پاسخ"
            ConversationStage.PRODUCE -> "مرحلهٔ ۳ از ۳ · جملهٔ آزاد"
        }

    /** No speaking item exists in the bundle — an empty state, not an error. */
    val isEmpty: Boolean get() = !isLoading && !contentFailed && !loadFailed && turns.isEmpty()

    val isFinished: Boolean get() = !isLoading && turns.isNotEmpty() && index >= turns.size

    val progressLabel: String get() =
        if (turns.isEmpty()) "" else persianCountPair((index + 1).coerceAtMost(turns.size), turns.size)

    /** Fraction of the conversation already answered — drives the header bar. */
    val progress: Float
        get() = if (turns.isEmpty()) 0f else (index.toFloat() / turns.size).coerceIn(0f, 1f)

    /** Exchanges answered so far, whatever the verdict. */
    val answeredCount: Int get() = history.size

    val correctCount: Int get() = history.count { it.verdict == SpeakingVerdict.CORRECT }

    val nearCount: Int get() = history.count { it.verdict == SpeakingVerdict.NEAR }

    val retryCount: Int get() = history.count { it.verdict == SpeakingVerdict.RETRY }

    /**
     * Share of the finished conversation that was answered correctly, 0..100.
     * Only completed exchanges count: a turn the learner moved past without
     * speaking (or a take the app never heard) is not a miss and not a hit.
     */
    val accuracyPercent: Int
        get() = if (answeredCount == 0) 0 else (correctCount * 100) / answeredCount

    /**
     * The learner's words right now: settled words plus the phrase still in flight,
     * so a pause shows the sentence continuing instead of starting over.
     */
    val liveTranscript: String
        get() = listOf(finalText, partial)
            .filter { it.isNotBlank() }
            .joinToString(" ")

    /** A take has produced something worth showing. */
    val hasTake: Boolean get() = finalText.isNotBlank() || (isListening && liveTranscript.isNotBlank())
}

/**
 * Conversation practice as a two-party exchange: the device asks, the learner
 * answers, and the next turn follows.
 *
 * The screen owns the microphone *permission* (a Compose launcher is the only
 * sane place to ask); this class owns everything after that. The recogniser runs
 * in [SpeechRecognitionService], so its state arrives through [SpeechBus] — the
 * ViewModel never touches Vosk, AudioRecord or a Context, and a unit test can
 * drive a whole conversation with a fake flow and a recording [Speaker].
 *
 * Grading is a single gate: the take has to be **over**. Grading on every
 * recogniser update would show "تلاش دوباره" for the first half of a sentence the
 * learner is still saying.
 */
class ConversationPracticeViewModel(
    private val lessonRepository: LessonRepository,
    /**
     * Which lesson's dialogue to run. Null means "the one the learner owes right
     * now": the practice is always a lesson's conversation, never a loose drill
     * drawn from the whole bundle.
     */
    private val lessonId: String? = null,
    /** Records the finished dialogue, which is what opens the next lesson. */
    private val conversationRepository: ConversationRepository,
    /**
     * Writes each graded turn to a skill track ([RecordConversationTurnUseCase]):
     * SPEAKING for a spoken take, WRITING for a typed answer. The screen itself never
     * decides what mastery means — this seam does.
     */
    private val recordTurn: RecordConversationTurnUseCase,
    private val speaker: Speaker,
    /**
     * Plays this turn's captured take. The dialogue never records on its own — the
     * recogniser captures, and this seam only plays the file back, exactly as the
     * lesson's `speaking` item does.
     */
    private val voiceNote: VoiceNote,
    /** Where the offline bundle stands — not a bare "ready or not" (see [startLoading]). */
    private val contentStatus: StateFlow<ContentStatus>,
    /** Re-runs the bundle write; the error's retry needs it when the write failed. */
    private val seedContent: suspend () -> Boolean,
    speechState: StateFlow<SpeechState>,
    private val startRecognition: () -> Unit,
    private val stopRecognition: () -> Unit,
) : ViewModel() {

    private val _state = MutableStateFlow(ConversationUiState())
    val state: StateFlow<ConversationUiState> = _state.asStateFlow()

    /** Last value of the recogniser's listening flag, to detect the end of a take. */
    private var wasListening = false

    /** The repeat rung's outcome per turn index, kept across the later rungs. */
    private val repeatOutcomes = mutableMapOf<Int, Pair<String, SpeakingVerdict>>()

    /** Whether the choice rung was answered correctly, per turn index. */
    private val choiceResults = mutableMapOf<Int, Boolean>()

    /**
     * True while this turn's answer came from the keyboard. The mic is stopped when
     * that happens, but a late emission from the service must neither overwrite the
     * typed transcript nor grade itself over it.
     */
    private var typedThisTurn = false

    /** The load job, so a retry replaces it instead of racing it. */
    private var loadJob: Job? = null

    /**
     * A load that threw becomes a state the screen can show and retry.
     *
     * This read used to sit bare in `init`'s launch and wait on a boolean
     * (`contentSeeded`): a write that failed left that boolean false forever, so the
     * screen never left its spinner — and a throw ended the coroutine the same way,
     * with nothing left to press. A handler keeps the failure on the state instead;
     * cancellation still bypasses it, because a cancelled screen is not an error (B-9).
     */
    private val loadFailure = CoroutineExceptionHandler { _, error ->
        android.util.Log.w("ConversationPracticeViewModel", "dialogue not read", error)
        _state.update { it.copy(isLoading = false, loadFailed = true) }
    }

    init {
        loadTurns()
        viewModelScope.launch {
            speechState.collect { onSpeech(it) }
        }
        viewModelScope.launch {
            // The button says "playing" because the player says so, not because a
            // tap happened — same contract as the lesson's speaking card.
            voiceNote.isPlaying.collect { playing ->
                _state.update { it.copy(isPlayingTake = playing) }
            }
        }
    }

    /**
     * The error state's action: the write when it failed, then the same local read.
     *
     * Nothing was written before a read failure, so that case is the identical work
     * again; a failed *seed* is the only failure this can actually repair.
     */
    fun retry() {
        if (_state.value.isLoading) return
        val reseed = _state.value.contentFailed
        _state.update { it.copy(isLoading = true, contentFailed = false, loadFailed = false) }
        loadTurns(reseed)
    }

    /**
     * Mirrors the recogniser into the screen state, and grades exactly once per
     * take — when it ends.
     */
    private fun onSpeech(s: SpeechState) {
        // A typed answer owns this turn: the recogniser's bookkeeping is stale from
        // the moment the learner chose the keyboard, so it may not touch the state.
        if (typedThisTurn) {
            wasListening = false
            return
        }

        val takeEnded = wasListening && !s.isListening
        wasListening = s.isListening

        _state.update {
            it.copy(
                isListening = s.isListening,
                isPreparing = s.isPreparing,
                partial = s.partial,
                finalText = s.finalText,
                // The service closes the file before it publishes the emission that
                // ends the take, so this path is only ever a finished WAV.
                takePath = s.takePath,
                error = s.error,
            )
        }
        if (takeEnded) finishTake(s)
    }

    /** Grades the take that just ended. Never grades a failed or empty one. */
    private fun finishTake(s: SpeechState) {
        val st = _state.value
        if (st.stage != ConversationStage.REPEAT) return
        val turn = st.current ?: return
        // A take that broke off (recorder died, permission revoked, model missing)
        // is an app failure: it must not be scored as a language mistake.
        if (s.error != SpeechError.NONE) return

        val said = s.finalText.trim()
        if (said.isEmpty()) {
            _state.update { it.copy(unheard = true, verdict = null) }
            return
        }
        val verdict = ConversationScorer.assessBest(said, turn.answers, turn.partnerLine)
        // The words behind that verdict, marked against the reply the take came
        // closest to. A hit shows nothing: every content word was heard.
        val target = ConversationScorer.bestTarget(said, turn.answers)
            ?: turn.answers.firstOrNull().orEmpty()
        val missed = if (verdict == SpeakingVerdict.CORRECT) {
            emptyList()
        } else {
            SpokenWordFeedback.of(said, target).missed
        }
        repeatOutcomes[st.index] = said to verdict
        _state.update { it.copy(verdict = verdict, unheard = false, missedWords = missed) }
        recordEvidence(turn.exerciseId, verdict, spoken = true)
    }

    /**
     * Writes a graded turn as evidence, without letting a failed write reach the
     * learner: the dialogue is not the transcript of a database, and a turn that was
     * graded on screen stays graded. The failure is logged, not swallowed silently.
     */
    private fun recordEvidence(exerciseId: String, verdict: SpeakingVerdict, spoken: Boolean) {
        // The last graded turn is what finishes the dialogue, so the "finished" mark
        // is written by that turn's own transaction rather than by a second write
        // after the screen moved on (where a crash could reopen a dialogue every one
        // of whose turns had already been credited). A skipped turn is not the last
        // one: the transcript keeps it, and the mark waits for the real end.
        val st = _state.value
        viewModelScope.launch {
            runCatchingCancellable {
                recordTurn(
                    lessonId = st.lessonId,
                    exerciseId = exerciseId,
                    verdict = verdict,
                    spoken = spoken,
                    now = System.currentTimeMillis(),
                    completesDialogue = false,
                )
            }.onFailure { error ->
                android.util.Log.w("ConversationPracticeViewModel", "turn evidence not recorded", error)
            }
        }
    }

    /**
     * Loads ONE lesson's dialogue — the turn list of the lesson the learner is on,
     * never a pool of turns from every lesson in the bundle. A conversation is the
     * last step of a lesson, so it has that lesson's topic, scene and roles.
     */
    private fun loadTurns(reseed: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch(loadFailure) {
            // A retry after a failed write runs the write itself: waiting again on
            // the same status could only ever wait for a seed nobody starts.
            if (reseed) seedContent()
            // The seeder runs in the background at app start. Reading the table
            // before it lands returns an empty lesson list, which would show the
            // empty state for a bundle that has turns — and nothing re-emits,
            // because the read below takes a single snapshot.
            //
            // The wait is on the STATUS, not on "seeded": a failed write also ends
            // it, so the old boolean handed this screen an empty table and the only
            // thing it could say was «هنوز گفتگویی برای تمرین نداریم» — true of the
            // table, wrong about why, and impossible to retry into success because
            // nothing re-ran the write.
            val status = contentStatus.first { it != ContentStatus.LOADING }
            if (status == ContentStatus.FAILED) {
                _state.update { it.copy(isLoading = false, contentFailed = true) }
                return@launch
            }
            // `first()` takes one emission and closes the flow — a bare `collect`
            // would keep the lesson observation alive for the screen's lifetime.
            val lessons = lessonRepository.observeLessons().first().sortedBy { it.order }
            val completed = lessonRepository.observeLessonStates().first()
                .filter { it.completed }
                .map { it.lessonId }
                .toSet()
            val conversationsDone = conversationRepository.observeCompleted().first()

            // Titled lessons with a dialogue: the ones a conversation can belong to.
            val withDialogue = lessons.filter { lesson ->
                lessonRepository.getExercises(lesson.id).any {
                    it is Exercise.Speaking && it.referenceAnswers.isNotEmpty()
                }
            }
            val dialogueIds = withDialogue.map { it.id }.toSet()
            val target = resolveTarget(
                lessons = withDialogue,
                completedIds = completed,
                dialogueLessonIds = dialogueIds,
                conversationsDone = conversationsDone,
            )

            val speaking = target?.let { lesson ->
                lessonRepository.getExercises(lesson.id)
                    .filterIsInstance<Exercise.Speaking>()
                    .sortedBy { it.id }
            }.orEmpty()

            val rawTurns = target?.let { lesson ->
                speaking.mapNotNull { ex ->
                        val answers = ex.referenceAnswers
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        if (answers.isEmpty()) return@mapNotNull null
                        DialogueTurn(
                            exerciseId = ex.id,
                            lessonId = lesson.id,
                            lessonTitleFa = lesson.titleFa,
                            level = lesson.level,
                            partnerLine = ex.question?.takeIf { it.isNotBlank() },
                            partnerLineFa = ex.questionFa?.takeIf { it.isNotBlank() },
                            taskFa = ex.prompt,
                            answers = answers,
                            tipFa = ex.explanation?.takeIf { it.isNotBlank() },
                        )
                    }
            }.orEmpty()
            // The choice rung's distractors come from the lesson's own other turns,
            // with a small fallback pool when the lesson has only one turn.
            val answerPool = rawTurns.flatMap { it.answers }
            val turns = rawTurns.map { turn ->
                turn.copy(
                    choiceOptions = ConversationStages.choiceOptions(
                        correct = turn.answer,
                        accepted = turn.answers,
                        pool = answerPool,
                        seed = turn.exerciseId,
                    ),
                    requiredWords = ConversationStages.requiredWords(turn.answer),
                )
            }

            // The scene and the partner's role are authored on the turns; showing
            // them once above the exchange is what makes it a situation rather
            // than a list of prompts.
            val firstSpeaking = speaking.firstOrNull()

            repeatOutcomes.clear()
            choiceResults.clear()
            _state.update {
                it.copy(
                    isLoading = false,
                    turns = turns,
                    lessonId = target?.id,
                    lessonTitleFa = target?.titleFa.orEmpty(),
                    sceneFa = firstSpeaking?.sceneFa,
                    partnerFa = firstSpeaking?.partnerFa,
                    stage = ConversationStage.REPEAT,
                    index = 0,
                    history = emptyList(),
                    selectedOption = null,
                    choiceCorrect = null,
                    freeText = "",
                    freeCheck = null,
                )
            }
            // The partner opens the conversation: a dialogue that starts silent
            // gives the learner nothing to answer.
            speakPartner()
        }
    }

    /**
     * The lesson whose dialogue to practise: the requested one, else the one the
     * path is currently blocked on, else the first lesson that still has an
     * unfinished dialogue.
     */
    private fun resolveTarget(
        lessons: List<Lesson>,
        completedIds: Set<String>,
        dialogueLessonIds: Set<String>,
        conversationsDone: Set<String>,
    ): Lesson? {
        lessonId?.let { wanted ->
            lessons.firstOrNull { it.id == wanted }?.let { return it }
        }
        owedConversation(lessons, completedIds, dialogueLessonIds, conversationsDone)
            ?.let { return it }
        return lessons.firstOrNull { it.id !in conversationsDone }
    }

    /**
     * Speaks the current partner line (or the model, on a repeat-only turn) and
     * keeps the mic shut until the line has finished.
     *
     * This is the fix for "I have to say it several times": the answer button used
     * to be live while the device was still speaking, so the recogniser picked up
     * the partner's own question through the speaker and graded *that* against the
     * expected reply. A correct answer then came back as a miss, and repeating it
     * only made the two voices overlap again.
     */
    private fun speakPartner() {
        val turn = _state.value.current ?: return
        val line = turn.partnerLine ?: turn.answer
        _state.update { it.copy(isPartnerSpeaking = true) }
        speaker.speak(
            line,
            onDone = { _state.update { it.copy(isPartnerSpeaking = false) } },
        )
    }

    /**
     * Grades an answer the learner **typed** instead of spoke.
     *
     * The keyboard is always there, not a rescue mode: the recogniser needs a
     * downloaded model and a working microphone, and a learner without either was
     * locked out of the lesson's conversation — which is what opens the next
     * lesson. The text goes through the same [ConversationScorer.assessBest] gate as
     * a take, so «درست / نزدیک / تلاش دوباره» means the same thing whichever way the
     * sentence arrived, and [advance] records it exactly like a spoken turn.
     */
    private fun submitTyped(text: String) {
        val st = _state.value
        if (st.stage != ConversationStage.REPEAT) return
        val turn = st.current ?: return
        val said = text.trim()
        if (said.isEmpty()) return

        // An open take would end later and grade itself over this answer.
        stopRecognition()
        // A typed answer has no audio: the previous take's file is not this answer.
        voiceNote.stopPlayback()
        wasListening = false
        typedThisTurn = true

        val verdict = ConversationScorer.assessBest(said, turn.answers, turn.partnerLine)
        _state.update {
            it.copy(
                finalText = said,
                partial = "",
                takePath = null,
                isPlayingTake = false,
                answeredByTyping = true,
                // A typed answer has no words the device misheard — its gaps are
                // spelling, and its own verdict already says so.
                missedWords = emptyList(),
                verdict = verdict,
                unheard = false,
                error = SpeechError.NONE,
                isListening = false,
                isPreparing = false,
            )
        }
        repeatOutcomes[st.index] = said to verdict
        // A typed turn is writing evidence, not speaking: the same sentence, produced
        // a different way, must not be able to raise a speaking bar.
        recordEvidence(turn.exerciseId, verdict, spoken = false)
    }

    /** Rung 2: the learner picked one of the four replies. */
    private fun chooseOption(index: Int) {
        val st = _state.value
        if (st.stage != ConversationStage.CHOOSE) return
        val turn = st.current ?: return
        val option = turn.choiceOptions.getOrNull(index) ?: return
        val correct = AnswerChecker.matchesAny(listOf(turn.answer), option)
        choiceResults[st.index] = correct
        _state.update { it.copy(selectedOption = index, choiceCorrect = correct) }
    }

    /** Rung 3: live update of the typed free sentence. */
    private fun updateFreeText(text: String) {
        val st = _state.value
        if (st.stage != ConversationStage.PRODUCE) return
        val turn = st.current ?: return
        val check = ConversationStages.checkFreeSentence(text, turn.requiredWords, turn.freeMinWords)
        _state.update {
            it.copy(
                freeText = text,
                freeCheck = check,
                verdict = null,
                missedWords = if (text.isBlank()) emptyList() else check.missingWords,
            )
        }
    }

    /** Rung 3: grade the typed free sentence against the required words and floor. */
    private fun submitFreeSentence(text: String) {
        val st = _state.value
        if (st.stage != ConversationStage.PRODUCE) return
        val turn = st.current ?: return
        val said = text.trim()
        if (said.isEmpty()) return
        val check = ConversationStages.checkFreeSentence(said, turn.requiredWords, turn.freeMinWords)
        val verdict = if (check.met) SpeakingVerdict.CORRECT else SpeakingVerdict.RETRY
        _state.update {
            it.copy(
                freeText = said,
                freeCheck = check,
                finalText = said,
                missedWords = check.missingWords,
                answeredByTyping = true,
                verdict = verdict,
            )
        }
        // Only a sentence that meets the rule is evidence; a miss is a spelling or
        // wording gap, not a claim about mastery.
        if (check.met) recordEvidence(turn.exerciseId, SpeakingVerdict.CORRECT, spoken = false)
    }

    fun onEvent(event: ConversationEvent) {
        when (event) {
            is ConversationEvent.SubmitTyped -> submitTyped(event.text)
            is ConversationEvent.ChooseOption -> chooseOption(event.index)
            is ConversationEvent.FreeTextChanged -> updateFreeText(event.text)
            is ConversationEvent.SubmitFreeSentence -> submitFreeSentence(event.text)
            ConversationEvent.StartTake -> startTake()
            ConversationEvent.StopTake -> stopRecognition()
            // Retry is a NEW take, not a stop followed by a start: the stop/start
            // race tears the foreground service down before startForeground(),
            // which is what left the second take unable to stop.
            ConversationEvent.Retry -> startTake()
            ConversationEvent.Next -> advance()
            ConversationEvent.SpeakPartner -> speakPartner()
            ConversationEvent.PlayTake -> playTake()
            ConversationEvent.StopTakePlayback -> voiceNote.stopPlayback()
            ConversationEvent.Restart -> restart()
        }
    }

    /**
     * Starts the same conversation again from the first exchange, keeping the
     * turns themselves (they come from content and never change mid-session) and
     * clearing the transcript and the score. This is the summary screen's action:
     * finishing is not the end of the practice, it is one pass of it.
     */
    private fun restart() {
        clearTake()
        repeatOutcomes.clear()
        choiceResults.clear()
        _state.update {
            it.copy(
                index = 0,
                stage = ConversationStage.REPEAT,
                history = emptyList(),
                selectedOption = null,
                choiceCorrect = null,
                freeText = "",
                freeCheck = null,
            )
        }
        speakPartner()
    }

    private fun startTake() {
        if (_state.value.current == null) return
        if (_state.value.stage != ConversationStage.REPEAT) return
        // Recording over the partner's own line would capture the device, not the
        // learner — the take would be graded against the question it just heard.
        if (_state.value.isPartnerSpeaking) return
        // A tap on «پاسخ دادن» that lands while the take is already live must not queue a
        // second START — the service's `start()` has no guard of its own, so two would open
        // two capture loops on one microphone. A retry comes after the take ended, so this
        // cannot block it.
        if (_state.value.isListening || _state.value.isPreparing) return
        // One voice at a time: the previous take's playback stops before the mic opens.
        voiceNote.stopPlayback()
        // Constrain the recogniser to this turn's own sentences before the service
        // opens the microphone; an open vocabulary is what misheard accented
        // English and made a correct answer look like a miss. The same answers also
        // let the service end the take as soon as the sentence is complete.
        _state.value.current?.let {
            SpeechBus.grammar = ConversationScorer.speechGrammar(it.answers)
            SpeechBus.acceptedAnswers = it.answers
            // A1 gets the long pause (checklist 1.5): the learner is assembling the
            // sentence, not finished with it.
            SpeechBus.hesitant = it.level == LearningLevel.A1
        }
        // Deliberately NOT `clearTake()`: that stops the recogniser, and a stop
        // racing the start is what tore the foreground service down before it
        // could call startForeground() (process crash, Android 12). A new take
        // only needs the UI state reset; the previous take is already over.
        resetTake()
        startRecognition()
        // The take is on its way before the service has said so: `isPreparing` used to arrive only
        // with the service's first emission, and two taps inside that window both passed the guard
        // above — two STARTs on one microphone. Marked here, cleared by the service's own state (or
        // by a failure it publishes), so a start that never happens cannot leave the screen stuck.
        _state.update { it.copy(isPreparing = true) }
    }

    /**
     * Moves one rung up: repeat → choose → free sentence → next turn. A skipped rung
     * stays skipped; a turn with no answered rung is not added to the transcript, so
     * walking past it leaves the dialogue unfinished exactly as before.
     */
    private fun advance() {
        val st = _state.value
        val turn = st.current ?: return
        when (st.stage) {
            ConversationStage.REPEAT -> {
                clearTake()
                _state.update {
                    it.copy(
                        stage = ConversationStage.CHOOSE,
                        selectedOption = null,
                        choiceCorrect = null,
                        freeText = "",
                        freeCheck = null,
                    )
                }
            }

            ConversationStage.CHOOSE -> {
                _state.update {
                    it.copy(
                        stage = ConversationStage.PRODUCE,
                        selectedOption = null,
                        choiceCorrect = null,
                        freeText = "",
                        freeCheck = null,
                        verdict = null,
                        missedWords = emptyList(),
                        answeredByTyping = false,
                    )
                }
            }

            ConversationStage.PRODUCE -> {
                val repeat = repeatOutcomes[st.index]
                val freeOk = st.freeText.trim().takeIf { st.freeCheck?.met == true }
                val answered = when {
                    repeat != null -> AnsweredTurn(turn, repeat.first, repeat.second)
                    freeOk != null -> AnsweredTurn(turn, freeOk, SpeakingVerdict.CORRECT)
                    choiceResults[st.index] == true -> AnsweredTurn(turn, turn.answer, SpeakingVerdict.CORRECT)
                    else -> null
                }
                val history = if (answered == null) st.history else st.history + answered
                val nextIndex = st.index + 1
                clearTake()
                _state.update {
                    it.copy(
                        index = nextIndex,
                        stage = ConversationStage.REPEAT,
                        history = history,
                        selectedOption = null,
                        choiceCorrect = null,
                        freeText = "",
                        freeCheck = null,
                    )
                }
                if (nextIndex >= st.turns.size) {
                    // The dialogue closes only when every turn was answered somewhere:
                    // a walked-past conversation still does not open the next lesson.
                    if (history.size == st.turns.size) completeDialogue(turn.exerciseId)
                } else {
                    speakPartner()
                }
            }
        }
    }

    /** Marks the lesson's dialogue done in the same transaction shape as a turn. */
    private fun completeDialogue(exerciseId: String) {
        val st = _state.value
        viewModelScope.launch {
            runCatchingCancellable {
                recordTurn(
                    lessonId = st.lessonId,
                    exerciseId = exerciseId,
                    verdict = SpeakingVerdict.CORRECT,
                    spoken = false,
                    now = System.currentTimeMillis(),
                    completesDialogue = true,
                )
            }.onFailure { error ->
                android.util.Log.w("ConversationPracticeViewModel", "dialogue completion not recorded", error)
            }
        }
    }

    /**
     * Plays this turn's own words back.
     *
     * Silence is the point: the partner's line and the learner's take are never
     * heard at once, because two English voices talking over each other is not a
     * comparison. Nothing to play (a typed answer, a take that captured no audio)
     * means no call at all — the button is only offered when there is a file.
     */
    private fun playTake() {
        val path = _state.value.takePath ?: return
        if (_state.value.isListening || _state.value.isPartnerSpeaking) return
        voiceNote.playFile(path)
    }

    /** A take that is not on screen must not stay on screen as if it happened. */
    private fun clearTake() {
        voiceNote.stopPlayback()
        stopRecognition()
        SpeechBus.reset()
        // SpeechBus.reset() emits a blank state; wasListening must follow it so the
        // blank emission is not mistaken for the end of a take.
        wasListening = false
        resetTake()
    }

    private fun resetTake() {
        typedThisTurn = false
        _state.update {
            it.copy(
                partial = "",
                finalText = "",
                takePath = null,
                isPlayingTake = false,
                missedWords = emptyList(),
                answeredByTyping = false,
                verdict = null,
                unheard = false,
                error = SpeechError.NONE,
            )
        }
    }

    override fun onCleared() {
        // Leaving the feature ends the practice: never keep a mic service alive
        // behind a screen the learner already left, and never leave the device
        // talking to an empty room.
        speaker.stop()
        // Leaving deletes the take (SpeechBus.reset below), so nothing may still be
        // holding the file open for playback.
        voiceNote.stopPlayback()
        stopRecognition()
        SpeechBus.reset()
    }
}

/** What the screen can ask for. Mirrors the Event convention of the other features. */
sealed interface ConversationEvent {
    data object StartTake : ConversationEvent
    data object StopTake : ConversationEvent
    data object Retry : ConversationEvent

    /** Close this exchange and move to the next one. */
    data object Next : ConversationEvent

    /** Replay the partner's line. */
    data object SpeakPartner : ConversationEvent

    /** Hear this turn's own take back — the words the verdict was formed on. */
    data object PlayTake : ConversationEvent

    /** Stop the take's playback. */
    data object StopTakePlayback : ConversationEvent

    /** Run the conversation again from the first exchange (the summary's action). */
    data object Restart : ConversationEvent

    /** The keyboard path: an answer typed instead of spoken. */
    data class SubmitTyped(val text: String) : ConversationEvent

    /** Rung 2: pick an option of the choice stage. */
    data class ChooseOption(val index: Int) : ConversationEvent

    /** Rung 3: the free sentence is being typed. */
    data class FreeTextChanged(val text: String) : ConversationEvent

    /** Rung 3: grade the typed free sentence. */
    data class SubmitFreeSentence(val text: String) : ConversationEvent
}
