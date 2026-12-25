package org.token.english.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.token.english.core.billing.AccessLevel
import org.token.english.core.billing.AccessReason
import org.token.english.core.billing.CompanionStatus
import org.token.english.core.billing.EntitlementPolicy
import org.token.english.core.billing.TrialAndSubscription
import org.token.english.core.common.ContentFailure
import org.token.english.core.common.ContentStatus
import org.token.english.core.common.catchLoadFailure
import org.token.english.core.common.TimeUtil
import org.token.english.core.common.runCatchingCancellable
import org.token.english.domain.engine.LearningPlanner
import org.token.english.domain.engine.SkillProfile
import org.token.english.domain.engine.nextLessonFor
import org.token.english.domain.engine.owedConversation
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.Lesson
import org.token.english.domain.model.LessonState
import org.token.english.domain.model.LearningActionType
import org.token.english.domain.model.Skill
import org.token.english.domain.model.StudyStats
import org.token.english.domain.model.TodayPlan
import org.token.english.domain.repository.ConversationRepository
import org.token.english.domain.repository.LessonRepository
import org.token.english.domain.repository.ProgressRepository
import org.token.english.domain.repository.ReviewRepository
import org.token.english.domain.repository.SettingsRepository
import org.token.english.domain.usecase.FocusPlan
import org.token.english.domain.usecase.GetFocusPlanUseCase
import org.token.english.domain.usecase.GetSkillProfilesUseCase
import org.token.english.domain.usecase.GetTodayPlanUseCase

data class HomeUiState(
    val isLoading: Boolean = true,
    val greeting: String = "",
    val level: LearningLevel = LearningLevel.A1,
    val plan: TodayPlan? = null,
    /**
     * The remediation engine's weak-spot decision (checklist B-1): the node to
     * drill, why, and where. `null` when nothing is weak enough to be worth a
     * focused block. The screen renders it; it never picks the node.
     */
    val focus: FocusPlan? = null,
    val stats: StudyStats? = null,
    val mastery: Map<Skill, Float> = emptyMap(),
    /**
     * The three learning tracks with their evidence (P2) — the same profile the
     * Progress screen shows, so Home cannot describe a track differently.
     */
    val profiles: List<SkillProfile> = emptyList(),
    /**
     * The lesson whose conversation is still owed. While it is set, the next
     * lesson stays shut: the conversation is the last step of a lesson, not an
     * optional extra.
     */
    val dialogueDue: Lesson? = null,
    /** True once every lesson at the learner's current level is completed. */
    val levelComplete: Boolean = false,
    /** The next level above the current one that still has pending lessons. */
    val nextLevel: LearningLevel? = null,
    val access: AccessLevel = AccessLevel.LOCKED,
    /** Why access is held — a free companion grant is not a paid subscription. */
    val accessReason: AccessReason = AccessReason.NONE,
    /** What the companion lookup found — only TRUSTED earns the free grant (N-3). */
    val companionStatus: CompanionStatus = CompanionStatus.ABSENT,
    /**
     * True once the stored subscription record and the companion lookup have been folded in.
     * Before that, [access] (LOCKED) and [companionStatus] (ABSENT) are defaults, not facts —
     * the free-route card must not flash for a subscriber or a granted install.
     */
    val accessKnown: Boolean = false,
    /**
     * Where the offline bundle stands. [ContentStatus.FAILED] is shown, never
     * swallowed: the lessons are local, so an empty Home must say why it is empty.
     */
    val contentStatus: ContentStatus = ContentStatus.READY,
    /** A content read threw — the screen states it instead of spinning forever. */
    val loadFailed: Boolean = false,
    /** True once the bundle put at least one lesson in Room. */
    val hasContent: Boolean = false,
    /**
     * Room cannot open the database at all, so the retry can only fail the same way.
     * The screen offers the rebuild instead of pretending the retry is the way out.
     */
    val canRepairDatabase: Boolean = false,
    /** The rebuild is moving the damaged file; the actions are disabled while it runs. */
    val isRepairing: Boolean = false,
    /** The rebuild did not move anything — the screen says so instead of pretending. */
    val repairFailed: Boolean = false,
    /**
     * The rebuild moved the file but the app could not relaunch itself (no launcher
     * activity), so the next start is the learner's job. The screen says exactly that:
     * the database is ready, close the app and open it again. Offering the retry or the
     * rebuild here would be a dead button — the handle this process holds is closed and
     * the file is already gone.
     */
    val needsManualRestart: Boolean = false,
) {
    /** Nothing trustworthy on screen: offer the retry (never blame the network). */
    val hasLoadError: Boolean
        get() = loadFailed || (contentStatus == ContentStatus.FAILED && !hasContent)
}

/**
 * Home screen state. Takes exactly what it reads (checklist B-6) — the
 * repositories it observes, the shared stats stream, the planner it asks for a
 * day, and the companion-access signals it follows — never the whole container.
 */
class HomeViewModel(
    private val settingsRepository: SettingsRepository,
    private val lessonRepository: LessonRepository,
    /** Finished conversations — the gate that keeps the next lesson shut. */
    private val conversationRepository: ConversationRepository,
    private val progressRepository: ProgressRepository,
    private val reviewRepository: ReviewRepository,
    private val studyStats: StateFlow<StudyStats>,
    private val planner: LearningPlanner,
    private val getTodayPlan: GetTodayPlanUseCase,
    private val getFocusPlan: GetFocusPlanUseCase,
    private val getSkillProfiles: GetSkillProfilesUseCase,
    private val companionStatus: StateFlow<CompanionStatus>,
    private val refreshCompanion: suspend () -> Boolean,
    /** Where the offline bundle stands — a failed write is shown, not swallowed. */
    private val contentStatus: StateFlow<ContentStatus>,
    /** Why the write failed — only an unopenable database earns the rebuild. */
    private val contentFailure: StateFlow<ContentFailure?>,
    /** Re-runs the bundle → Room write from Home's retry action. */
    private val seedContent: suspend () -> Unit,
    /**
     * Moves an unreadable database aside (see `AppContainer.repairUnreadableDatabase`).
     * Returns false when there was nothing to move, so the screen can say the rebuild
     * did not happen instead of claiming it did.
     */
    private val rebuildDatabase: suspend () -> Boolean,
    /**
     * Starts the process again — the container's database handle is only reset that way.
     * Returns false when there is nothing to relaunch, so Home can ask the learner to
     * reopen the app instead of leaving a button that can only fail.
     */
    private val restartApp: () -> Boolean,
    /** Entitlement re-check tick (a subscription can lapse mid-session); tests pass 0. */
    private val accessTickMillis: Long = ACCESS_TICK_MS,
    /** Re-check of the due count; tests pass 0 to read it once. */
    private val dueTickMillis: Long = DUE_TICK_MS,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var level: LearningLevel = LearningLevel.A1
    private var goalMinutes: Int = 15
    private var lessons: List<Lesson> = emptyList()
    private var states: List<LessonState> = emptyList()
    private var conversationsDone: Set<String> = emptySet()
    private var dialogueLessonIds: Set<String> = emptySet()
    private var mastery: Map<Skill, Float> = emptyMap()
    private var profiles: List<SkillProfile> = emptyList()
    private var stats: StudyStats? = null
    private var dueCount: Int = 0
    private var access: AccessLevel = AccessLevel.LOCKED
    private var accessReason: AccessReason = AccessReason.NONE
    private var companion: CompanionStatus = CompanionStatus.ABSENT
    private var accessKnown = false
    private var trialAndSubscription: TrialAndSubscription? = null

    private var content: ContentStatus = ContentStatus.READY
    private var failure: ContentFailure? = null

    /** Declared before `init` — Kotlin initialises properties in source order. */
    private var loadJobs: List<Job> = emptyList()

    init {
        viewModelScope.launch {
            contentStatus.collect { status ->
                content = status
                rebuild()
            }
        }
        viewModelScope.launch {
            contentFailure.collect { reason ->
                failure = reason
                rebuild()
            }
        }
        viewModelScope.launch {
            settingsRepository.observeTrialAndSubscription().catchLoadFailure(::onLoadFailure).collect { ts ->
                trialAndSubscription = ts
                recomputeAccess()
            }
        }
        viewModelScope.launch {
            // Free companion grant: re-read the install state (the user may have
            // installed/removed zaribar since the process started) and follow it.
            refreshCompanion()
            companionStatus.collect { status ->
                companion = status
                recomputeAccess()
            }
        }
        if (accessTickMillis > 0) {
            viewModelScope.launch {
                // The stored flow only emits on data changes, so an expired
                // subscription would otherwise keep the app unlocked until a write.
                while (true) {
                    delay(accessTickMillis)
                    if (trialAndSubscription != null) recomputeAccess()
                }
            }
        }
        startLoading()
    }

    /**
     * Starts the content reads. [retry] re-runs exactly this, and the previous set
     * is cancelled first so a retry can never double-subscribe.
     *
     * Every collector is guarded by [catchLoadFailure]: a Room read that throws used
     * to end its collector silently and leave `isLoading` true forever, which is the
     * spinner the learner could never leave.
     */
    private fun startLoading() {
        loadJobs.forEach { it.cancel() }
        loadJobs = listOf(
            viewModelScope.launch {
                settingsRepository.settings.catchLoadFailure(::onLoadFailure).collect {
                    level = it.level
                    goalMinutes = it.dailyGoalMinutes
                    rebuild()
                }
            },
            viewModelScope.launch {
                lessonRepository.observeLessons().catchLoadFailure(::onLoadFailure).collect {
                    lessons = it
                    rebuild()
                }
            },
            viewModelScope.launch {
                lessonRepository.observeLessonStates().catchLoadFailure(::onLoadFailure).collect {
                    states = it
                    rebuild()
                }
            },
            viewModelScope.launch {
                // Which lessons ship a dialogue — a lesson without one can never hold
                // the path back, so the gate is inert until content exists for it.
                dialogueLessonIds = runCatchingCancellable {
                    lessonRepository.lessonIdsWithDialogue()
                }.getOrDefault(emptySet())
                rebuild()
            },
            viewModelScope.launch {
                conversationRepository.observeCompleted().catchLoadFailure(::onLoadFailure).collect {
                    conversationsDone = it
                    rebuild()
                }
            },
            viewModelScope.launch {
                progressRepository.observeMastery().catchLoadFailure(::onLoadFailure).collect {
                    mastery = it
                    rebuild()
                    refreshProfiles()
                }
            },
            viewModelScope.launch {
                // Shared aggregate pipeline (P7) — same stream Progress shows.
                studyStats.catchLoadFailure(::onLoadFailure).collect {
                    stats = it
                    rebuild()
                }
            },
            viewModelScope.launch {
                // Room only re-emits when review_item changes; `now` must be refreshed
                // too, otherwise newly-due cards stay invisible until the next write
                // (checklist: fixed-now → minute ticker).
                //
                // Only a DIFFERENT count is news, though. Rebuilding on every tick
                // re-emitted the whole Home once a minute — the plan card visibly
                // redrew under the learner's eyes while they were reading it.
                dueCountFlow().catchLoadFailure(::onLoadFailure).distinctUntilChanged().collect {
                    dueCount = it
                    rebuild()
                }
            },
        )
    }

    private fun onLoadFailure(error: Throwable) {
        android.util.Log.w("HomeViewModel", "content read failed", error)
        _state.update { it.copy(isLoading = false, loadFailed = true) }
    }

    /**
     * The error card's action: write the bundle again (idempotent — the seeder
     * version-checks) and re-subscribe to the reads that failed. One action for both
     * failures, because from the learner's side they are the same problem: the
     * lesson data is not on screen, and it is local data, not the network.
     */
    fun retry() {
        _state.update { it.copy(isLoading = true, loadFailed = false, repairFailed = false) }
        viewModelScope.launch {
            seedContent()
            startLoading()
        }
    }

    /**
     * The way out of a database Room cannot open — the only failure a retry cannot
     * fix. The confirmation (and the copy that names what is lost) lives on the screen;
     * this runs the move and, when it happened, restarts the process so Room builds a
     * fresh database instead of reusing the closed handle every repository still holds.
     *
     * Nothing is deleted: the damaged file is moved into `noBackupFilesDir`, which Auto
     * Backup ignores, so it neither travels to another phone nor counts against the
     * quota.
     */
    fun repairDatabase() {
        if (_state.value.isRepairing) return
        _state.update {
            it.copy(isRepairing = true, repairFailed = false, needsManualRestart = false)
        }
        viewModelScope.launch {
            if (!rebuildDatabase()) {
                _state.update { it.copy(isRepairing = false, repairFailed = true) }
                return@launch
            }
            // The restart is the repair's second half; until the process goes, every
            // read still points at the closed database, so there is no state worth
            // publishing on the success path.
            if (!restartApp()) {
                // Published directly rather than through rebuild(): the flag also has to
                // clear the rebuild action in the same emission, or the card would offer
                // a tap that can only report there is nothing left to move.
                _state.update {
                    it.copy(
                        isRepairing = false,
                        needsManualRestart = true,
                        canRepairDatabase = false,
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun dueCountFlow() = flow {
        while (true) {
            emit(System.currentTimeMillis())
            if (dueTickMillis <= 0) break
            delay(dueTickMillis)
        }
    }.flatMapLatest { now -> reviewRepository.observeDueCount(now) }

    private fun recomputeAccess() {
        val ts = trialAndSubscription ?: return
        val entitlement = EntitlementPolicy.entitlement(
            now = System.currentTimeMillis(),
            subscriptionUntil = ts.subscriptionUntil,
            companionAppInstalled = companion == CompanionStatus.TRUSTED,
        )
        access = entitlement.level
        accessReason = entitlement.reason
        accessKnown = true
        rebuild()
    }

    private fun rebuild() {
        val completedIds = states.filter { it.completed }.map { it.lessonId }.toSet()
        val nextLesson = nextLessonFor(lessons, completedIds, level)
        // The last lesson whose conversation has not been practised yet. It gates
        // the next lesson: the learner finished the exercises but never used the
        // structure in a reply.
        val dialogueDue = owedConversation(
            allLessons = lessons,
            completedIds = completedIds,
            dialogueLessonIds = dialogueLessonIds,
            conversationsDone = conversationsDone,
        )

        // Level progression: a learner who has finished every lesson at their
        // current level needs a clear way up, not just the next lesson card.
        val currentLevelPending = lessons.any { it.level == level && it.id !in completedIds }
        val nextLevel = LearningLevel.entries
            .filter { it.ordinal > level.ordinal }
            .firstOrNull { lvl -> lessons.any { it.level == lvl && it.id !in completedIds } }
        val levelComplete = lessons.isNotEmpty() && !currentLevelPending

        // Instant, from cached data — the card never waits on a query.
        val plan = planner.createPlan(
            dueReviewCount = dueCount,
            nextLesson = nextLesson,
            masteryBySkill = mastery,
            targetMinutes = goalMinutes,
            todayStudySeconds = stats?.todayStudySeconds ?: 0L,
        )
        _state.value = HomeUiState(
            isLoading = false,
            greeting = greeting(),
            level = level,
            plan = plan,
            profiles = profiles,
            // The engine-driven plan and weak spot are re-fetched below; keep the
            // previous ones visible until the new decision arrives, so a stats tick
            // does not make the cards blink out.
            focus = _state.value.focus,
            stats = stats,
            mastery = mastery,
            access = access,
            accessReason = accessReason,
            companionStatus = companion,
            accessKnown = accessKnown,
            levelComplete = levelComplete,
            nextLevel = nextLevel,
            dialogueDue = dialogueDue,
            // Carried, not recomputed: a rebuild must not clear an error the reads
            // reported, nor forget where the bundle stands.
            contentStatus = content,
            loadFailed = _state.value.loadFailed,
            hasContent = lessons.isNotEmpty(),
            // A rebuild is only offered for the failure it can fix, and the two
            // flags below are owned by the repair itself so a rebuild of the state
            // never resets the button mid-move.
            canRepairDatabase = content == ContentStatus.FAILED &&
                failure == ContentFailure.DATABASE_UNREADABLE &&
                lessons.isEmpty() &&
                // The file is already gone once the relaunch was queued: a second
                // "rebuild" would only report that there was nothing to move.
                !_state.value.needsManualRestart,
            isRepairing = _state.value.isRepairing,
            repairFailed = _state.value.repairFailed,
            needsManualRestart = _state.value.needsManualRestart,
        )
        // …then enrich it with the adaptive planner's ordered, justified actions
        // (checklist B-1), which need a suspend read of the knowledge graph.
        refreshAdaptivePlan()
    }

    private var planJob: Job? = null

    /**
     * Asks `GetTodayPlanUseCase` for the full plan. The engine owns the ordering
     * and the reasons; this ViewModel only stores what it returns.
     */
    private fun refreshAdaptivePlan() {
        planJob?.cancel()
        planJob = viewModelScope.launch {
            // runCatchingCancellable, not runCatching (checklist B-9): the plain
            // version also catches CancellationException, so a cancelled screen
            // would keep querying and write state after its scope died.
            // An enrichment failure is not an error screen (plan-failure audit, 2026-12-09): the base
            // plan is built from reads Home already guards and already reports, and the ordering and
            // its reasons are the part that is lost — the same stance `GetTodayPlanUseCase` takes for
            // the miss mix («a hint must not turn Home into an error screen»). Routing this into
            // `onLoadFailure` was tried and reverted: Home always has a plan by then, so the condition
            // was dead code.
            val full = runCatchingCancellable { getTodayPlan(System.currentTimeMillis()) }.getOrNull()
                ?: return@launch
            // The engine is deterministic for the same inputs, so an equal plan must
            // not replace the one already on screen: every replacement is a state
            // emission, and an emission is a redraw the learner did not ask for.
            if (_state.value.plan != full) {
                _state.update { current -> current.copy(plan = full) }
            }
            // …and ask the remediation engine whether there is a specific node
            // worth drilling (checklist B-1). The daily plan's own remediation
            // action names the node; with none the engine picks the weakest one that
            // has evidence (error isolation — not "the whole subject").
            val weakSpot = full.actions
                .firstOrNull { it.type == LearningActionType.REMEDIATE }
                ?.itemId
            val focus = runCatchingCancellable {
                getFocusPlan(weakSpot, System.currentTimeMillis())
            }.getOrNull()
            if (_state.value.focus != focus) {
                _state.update { current -> current.copy(focus = focus) }
            }
        }
    }

    private var profilesJob: Job? = null

    /**
     * Rebuilds the three skill tracks with their evidence (P2). The previous lookup
     * is cancelled first, so a burst of mastery writes cannot stack queries.
     */
    private fun refreshProfiles() {
        profilesJob?.cancel()
        profilesJob = viewModelScope.launch {
            // Guarded like the collectors: this query reads the same tables, and an
            // unguarded throw here would take the mastery collector down with it.
            val loaded = runCatchingCancellable { getSkillProfiles() }
                .getOrElse { error ->
                    onLoadFailure(error)
                    return@launch
                }
            profiles = loaded
            rebuild()
        }
    }

    /** Moves the learner up to the next level that still has lessons to do. */
    fun advanceLevel() {
        val target = _state.value.nextLevel ?: return
        viewModelScope.launch { settingsRepository.setLevel(target) }
    }

    /** The top bar's greeting; the boundaries live in [TimeUtil.greetingFa] so the night past
     *  midnight is the night (it used to be «صبح بخیر» at 00:30). */
    private fun greeting(): String = TimeUtil.greetingFa(
        java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
    )

    private companion object {
        const val DUE_TICK_MS = 60_000L
        const val ACCESS_TICK_MS = 60_000L
    }
}
