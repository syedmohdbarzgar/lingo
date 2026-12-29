package org.token.english.feature.conversation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.token.english.core.audio.SpeechError
import org.token.english.core.common.persianMeasure
import org.token.english.core.common.persianPercent
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.LocalAppExtendedColors
import org.token.english.core.designsystem.component.AnswerField
import org.token.english.core.designsystem.component.AppCard
import org.token.english.core.designsystem.component.AppEmptyState
import org.token.english.core.designsystem.component.AppLinearProgress
import org.token.english.core.designsystem.component.CorrectBanner
import org.token.english.core.designsystem.component.EnglishText
import org.token.english.core.designsystem.component.ExerciseOption
import org.token.english.core.designsystem.component.IncorrectBanner
import org.token.english.core.designsystem.component.OptionVisual
import org.token.english.core.designsystem.component.InfoBanner
import org.token.english.core.designsystem.component.OutlinedActionButton
import org.token.english.core.designsystem.component.PrimaryButton
import org.token.english.core.designsystem.component.ProgressRing
import org.token.english.core.designsystem.component.SectionHeader
import org.token.english.core.designsystem.component.StaggeredReveal
import org.token.english.core.designsystem.component.rememberPageReveal
import org.token.english.di.conversationPracticeViewModelFactory
import org.token.english.domain.engine.ConversationStage
import org.token.english.domain.engine.SpeakingVerdict

/**
 * Conversation practice: an actual two-party exchange, not a repetition drill.
 *
 * The device (the partner) asks its question aloud; the learner answers into the
 * microphone; the reply is graded and the partner moves on. The transcript above
 * the live turn is what makes it read as a conversation rather than a form.
 *
 * Layout rules kept from the rest of the app: every English line goes through
 * [EnglishText] (forced LTR inside the RTL root), and every verdict is icon
 * **and** text — never colour alone (design.md §27).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationPracticeScreen(
    /**
     * The lesson whose dialogue this screen runs. Null means "the one the lesson
     * path is currently on": the practice is always one lesson's conversation.
     */
    lessonId: String? = null,
    vm: ConversationPracticeViewModel = viewModel(
        factory = conversationPracticeViewModelFactory(lessonId),
    ),
    onBack: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var permissionRefused by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    // The mic prompt lives on this screen: nothing else here touches the mic, so
    // there is no global prompt and a refusal can be explained in place.
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionRefused = !granted
        if (granted) vm.onEvent(ConversationEvent.StartTake)
    }

    // A conversation scrolls: the newest turn must be the one in view, or the
    // learner answers a question they can no longer see.
    LaunchedEffect(state.index, state.verdict, state.unheard, state.isListening) {
        scroll.animateScrollTo(scroll.maxValue)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("تمرین مکالمه") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            // Auto-mirrored: inside the forced RTL layout the plain
                            // icon points left, i.e. forward in reading order. This
                            // one mirrors to point right, the way back.
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "بازگشت",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            when {
                state.isLoading -> Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                // The bundle write failed, so no dialogue was ever written: the
                // read below never ran. It used to be impossible to tell apart
                // from "this bundle has no dialogues", and the state it fell into
                // had no action at all.
                state.contentFailed -> AppEmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = "محتوای گفتگوها آماده نشد",
                    subtitle = "گفتگوها از بستهٔ آفلاین روی همین گوشی خوانده می‌شوند و " +
                        "آماده‌سازی آن‌ها کامل نشد. این خطا به اینترنت مربوط نیست؛ «تلاش دوباره» " +
                        "همان آماده‌سازی را از نو اجرا می‌کند.",
                    actionText = "تلاش دوباره",
                    onAction = vm::retry,
                    // The way out stays: this step gates the next lesson, and a
                    // bundle that cannot be written must not trap the learner.
                    secondaryActionText = "بازگشت",
                    onSecondaryAction = onBack,
                )

                // The read threw (a database that cannot be opened). Same retry,
                // no blame on the network.
                state.loadFailed -> AppEmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = "گفتگو خوانده نشد",
                    subtitle = "گفتگوها روی همین گوشی ذخیره شده‌اند، اما خواندنشان این بار " +
                        "کامل نشد. این خطا به اینترنت مربوط نیست.",
                    actionText = "تلاش دوباره",
                    onAction = vm::retry,
                    secondaryActionText = "بازگشت",
                    onSecondaryAction = onBack,
                )

                state.isEmpty -> AppEmptyState(
                    icon = Icons.Outlined.MicNone,
                    title = "هنوز گفتگویی برای تمرین نداریم",
                    subtitle = "این تمرین از گفتگوهای درس‌ها ساخته می‌شود؛ وقتی درس‌های گفتاری اضافه شوند، اینجا پر می‌شود.",
                )

                state.isFinished -> SessionSummary(
                    state = state,
                    onRestart = { vm.onEvent(ConversationEvent.Restart) },
                    onBack = onBack,
                )

                else -> {
                    val turn = state.current
                    if (turn != null) {
                        TurnHeader(
                            turn = turn,
                            sceneFa = state.sceneFa,
                            partnerFa = state.partnerFa,
                            progressLabel = state.progressLabel,
                            progress = state.progress,
                            stageLabel = state.stageLabel,
                        )

                        if (state.history.isNotEmpty()) {
                            TranscriptCard(history = state.history)
                        }

                        // A new exchange or rung fades in instead of replacing the
                        // previous one in the same frame: the change is the one moment
                        // this screen moves, and it should be readable as a change.
                        key(state.index, state.stage) {
                            StaggeredReveal(reveal = rememberPageReveal(), index = 0) {
                                when (state.stage) {
                                    ConversationStage.REPEAT -> PartnerTurn(
                                        turn = turn,
                                        replayEnabled = !state.isListening && !state.isPartnerSpeaking,
                                        onReplay = { vm.onEvent(ConversationEvent.SpeakPartner) },
                                    )
                                    ConversationStage.CHOOSE -> ChoiceStage(
                                        state = state,
                                        turn = turn,
                                        onChoose = { vm.onEvent(ConversationEvent.ChooseOption(it)) },
                                        onNext = { vm.onEvent(ConversationEvent.Next) },
                                    )
                                    ConversationStage.PRODUCE -> FreeSentenceStage(
                                        state = state,
                                        turn = turn,
                                        onTextChanged = { vm.onEvent(ConversationEvent.FreeTextChanged(it)) },
                                        onSubmit = { vm.onEvent(ConversationEvent.SubmitFreeSentence(it)) },
                                        onNext = { vm.onEvent(ConversationEvent.Next) },
                                    )
                                }
                            }
                        }

                        if (state.stage == ConversationStage.REPEAT) {
                            if (state.hasTake || state.isListening) {
                                LearnerTake(
                                    state = state,
                                    onPlayTake = { vm.onEvent(ConversationEvent.PlayTake) },
                                    onStopTakePlayback = { vm.onEvent(ConversationEvent.StopTakePlayback) },
                                )
                            }

                            Outcome(state = state, turn = turn, permissionRefused = permissionRefused)

                            AnswerControls(
                                state = state,
                                permissionRefused = permissionRefused,
                                onStart = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        permissionRefused = false
                                        vm.onEvent(ConversationEvent.StartTake)
                                    } else {
                                        micPermission.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onEvent = vm::onEvent,
                            )

                            TypedAnswer(
                                turnKey = state.index,
                                onSend = { vm.onEvent(ConversationEvent.SubmitTyped(it)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Where the learner is in the conversation: the lesson it belongs to, the
 * exchange number **as a bar** (not only as "۳ / ۱۲" — the number alone says how
 * much is left only after the learner does the arithmetic), and the count.
 */
@Composable
private fun TurnHeader(
    turn: DialogueTurn,
    sceneFa: String?,
    partnerFa: String?,
    progressLabel: String,
    progress: Float,
    stageLabel: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = turn.lessonTitleFa,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = progressLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stageLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        // Who is speaking and where: the same set of English sentences is a
        // different exercise at an airport counter than in a classroom, and the
        // learner should never have to infer the situation.
        sceneFa?.let { scene ->
            Text(
                text = partnerFa?.let { "$scene · با $it" } ?: scene,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AppLinearProgress(progress = progress, contentDescription = "پیشرفت گفتگو")
    }
}

/** What has already been said — read top to bottom, it is the conversation. */
@Composable
private fun TranscriptCard(history: List<AnsweredTurn>) {
    AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SectionHeader("گفتگو تا اینجا")
        history.forEachIndexed { i, answered ->
            if (i > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = AppSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                answered.turn.partnerLine?.let { line ->
                    Row(verticalAlignment = Alignment.Top) {
                        VerdictMark(verdict = answered.verdict)
                        EnglishText(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = AppSpacing.sm),
                        )
                    }
                }
                EnglishText(
                    text = answered.said.ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = AppSpacing.lg),
                )
            }
        }
    }
}

/** The partner's current turn: English line, its Persian gloss, and a replay. */
@Composable
private fun PartnerTurn(
    turn: DialogueTurn,
    replayEnabled: Boolean,
    onReplay: () -> Unit,
) {
    // Neutral surface, not a tint: the learner's own take below is the accent
    // card, and two peach cards stacked read as one block — you could not tell
    // who said what. The partner is the page, the learner is the highlight.
    AppCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (turn.partnerLine != null) "پارتنر می‌پرسد" else "این جمله را بگو",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onReplay, enabled = replayEnabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = "شنیدن دوباره",
                )
            }
        }
        EnglishText(
            text = turn.partnerLine ?: turn.answer,
            style = MaterialTheme.typography.titleLarge,
        )
        turn.partnerLineFa?.let { gloss ->
            Text(
                text = gloss,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
        }
        Text(
            text = turn.taskFa,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = AppSpacing.sm),
        )
        // A dialogue turn is graded against one authored sentence, so the learner
        // must see that sentence *before* speaking. Hiding it and calling the take
        // wrong punished a correct answer in the learner's own words — the content
        // has one target, and this is it.
        if (turn.partnerLine != null) {
            Text(
                text = "پاسخ این نوبت:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = AppSpacing.sm),
            )
            EnglishText(
                text = turn.answer,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
        }
    }
}

/** Rung 2: pick the reply that answers the partner, from four options. */
@Composable
private fun ChoiceStage(
    state: ConversationUiState,
    turn: DialogueTurn,
    onChoose: (Int) -> Unit,
    onNext: () -> Unit,
) {
    AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Text(
            text = if (turn.partnerLine != null) "پارتنر می‌پرسد" else "پاسخ این نوبت را انتخاب کن",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnglishText(
            text = turn.partnerLine ?: turn.answer,
            style = MaterialTheme.typography.titleLarge,
        )
        turn.partnerLineFa?.let { gloss ->
            Text(
                text = gloss,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
        }
        Text(
            text = turn.taskFa,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = AppSpacing.sm),
        )
    }

    SectionHeader("کدام پاسخ درست است؟")
    val locked = state.choiceCorrect == true
    turn.choiceOptions.forEachIndexed { index, option ->
        val visual = when {
            state.selectedOption == index && state.choiceCorrect == true -> OptionVisual.CORRECT
            state.selectedOption == index && state.choiceCorrect == false -> OptionVisual.INCORRECT
            else -> OptionVisual.DEFAULT
        }
        ExerciseOption(
            text = option,
            visual = visual,
            enabled = !locked,
            onClick = { onChoose(index) },
        )
    }

    when (state.choiceCorrect) {
        true -> {
            CorrectBanner(message = "پاسخ درست را پیدا کردی! حالا جملهٔ خودت را می‌نویسی.")
            PrimaryButton(
                text = "ادامه",
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        false -> IncorrectBanner(
            message = "این پاسخ به این پرسش نمی‌خورد. یکی از گزینه‌های دیگر را انتخاب کن.",
        )
        null -> Unit
    }
}

/**
 * Rung 3: the learner writes their own sentence using the turn's required words.
 *
 * Typed on purpose: it runs on every phone with no speech model or microphone, and
 * the rule is visible before the learner types (required words + word floor) and
 * named after a miss (which required words are missing).
 */
@Composable
private fun FreeSentenceStage(
    state: ConversationUiState,
    turn: DialogueTurn,
    onTextChanged: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onNext: () -> Unit,
) {
    val check = state.freeCheck
    val submittedOk = state.verdict == SpeakingVerdict.CORRECT

    AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Text(
            text = "پارتنر می‌پرسد",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnglishText(
            text = turn.partnerLine ?: turn.answer,
            style = MaterialTheme.typography.titleLarge,
        )
        turn.partnerLineFa?.let { gloss ->
            Text(
                text = gloss,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
        }
        Text(
            text = turn.taskFa,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = AppSpacing.sm),
        )
    }

    AppCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(
            text = "کلمه‌های الزامی جمله‌ات:",
            style = MaterialTheme.typography.labelMedium,
        )
        EnglishText(
            text = turn.requiredWords.joinToString(" · ")
                .ifBlank { turn.answer },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = AppSpacing.xs),
        )
        Text(
            text = "جمله باید حداقل ${persianMeasure(turn.freeMinWords, "کلمه")} داشته باشد.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = AppSpacing.xs),
        )
    }

    AnswerField(
        value = state.freeText,
        onValueChange = onTextChanged,
        enabled = !submittedOk,
        label = "جملهٔ خودت را بنویس",
        singleLine = false,
        minLines = 2,
    )

    if (!state.freeText.isBlank() && check != null) {
        if (check.missingWords.isNotEmpty()) {
            Text(
                text = "این کلمه‌ها هنوز در جمله نیستند:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EnglishText(
                text = check.missingWords.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!check.wordsMet) {
            Text(
                text = "جمله هنوز به حداقل ${persianMeasure(check.minWords, "کلمه")} نرسیده " +
                    "(الان ${persianMeasure(check.wordCount, "کلمه")}).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (submittedOk) {
        CorrectBanner(message = "آفرین! جملهٔ تو همهٔ کلمه‌های الزامی را دارد.")
        PrimaryButton(
            text = if (state.isLastTurn) "پایان گفتگو" else "ادامهٔ گفتگو",
            onClick = onNext,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        if (state.verdict == SpeakingVerdict.RETRY) {
            IncorrectBanner(
                message = "جمله هنوز کامل نیست. کلمه‌های جاافتاده را اضافه کن و دوباره بررسی کن.",
            )
            AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text(
                    text = "جملهٔ نمونه:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EnglishText(
                    text = turn.answer,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = AppSpacing.xs),
                )
                turn.tipFa?.let { tip ->
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = AppSpacing.sm),
                    )
                }
            }
        }
        PrimaryButton(
            text = "بررسی جمله",
            onClick = { onSubmit(state.freeText) },
            modifier = Modifier.fillMaxWidth(),
            enabled = state.freeText.isNotBlank(),
        )
    }
}

/**
 * The learner's own words: live while speaking, and the whole take afterwards.
 *
 * Read-only on purpose. The transcript is evidence of what the recogniser heard,
 * not an input field — editing it here only scored a text the learner typed, and
 * the two extra buttons competed with the one action that matters (answer again).
 */
@Composable
private fun LearnerTake(
    state: ConversationUiState,
    onPlayTake: () -> Unit,
    onStopTakePlayback: () -> Unit,
) {
    AppCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The icon and the label follow how the answer arrived: a typed reply
            // under a microphone icon and "شما گفتید" claims something that did not
            // happen.
            Icon(
                imageVector = if (state.answeredByTyping) Icons.Outlined.Keyboard else Icons.Outlined.MicNone,
                contentDescription = null,
                Modifier.size(20.dp),
            )
            Text(
                text = when {
                    state.answeredByTyping -> "شما نوشتید"
                    state.isListening -> "شما (در حال صحبت…)"
                    else -> "شما گفتید"
                },
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = AppSpacing.xs),
            )
        }

        // The whole take, not the last fragment: a pause mid-sentence continues
        // the same transcript instead of restarting it.
        EnglishText(
            text = state.liveTranscript.ifBlank { "…" },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = AppSpacing.xs),
        )

        if (state.isListening) {
            Text(
                text = "می‌توانی وسط جمله مکث کنی؛ تا اینجا حفظ می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
        }

        // The turn's own reply, word by word: «نزدیک» on a five-word answer still
        // leaves the learner hunting for the gap, and one missing word is a
        // different instruction from a sentence that did not land at all. Shown
        // only when something is actually missing — a hit has no gap.
        if (state.missedWords.isNotEmpty() && !state.isListening) {
            Text(
                text = if (state.missedWords.size == 1) {
                    "این کلمه را نشنیدم:"
                } else {
                    "این کلمه‌ها را نشنیدم:"
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
            EnglishText(
                text = state.missedWords.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
        }

        // The verdict was formed on these words, and this is the voice that said
        // them — one take, heard and judged. Offered only once the take is over and
        // only when it actually captured audio: a typed answer is not your voice,
        // and an empty take has nothing to play.
        if (state.takePath != null && !state.isListening) {
            TextButton(onClick = if (state.isPlayingTake) onStopTakePlayback else onPlayTake) {
                Text(if (state.isPlayingTake) "توقف پخش" else "پخش صدای خودت")
            }
        }
    }
}

/** The graded outcome: a banner, then the model answer and the lesson's note. */
@Composable
private fun Outcome(
    state: ConversationUiState,
    turn: DialogueTurn,
    permissionRefused: Boolean,
) {
    val verdict = state.verdict

    when {
        state.error != SpeechError.NONE -> ErrorCard(state.error)

        // No words at all: the app heard nothing. Never dressed up as a wrong answer.
        state.unheard -> InfoBanner(
            message = "چیزی نشنیدم. کمی نزدیک‌تر به میکروفون و کمی بلندتر بگو — این تلاش حساب نمی‌شود.",
        )

        verdict == SpeakingVerdict.CORRECT -> CorrectBanner(
            message = "درست جواب دادی! گفتگو ادامه دارد.",
        )

        verdict == SpeakingVerdict.NEAR -> InfoBanner(
            message = if (state.answeredByTyping) {
                "نزدیک بود! بیشترِ کلمه‌های کلیدی را نوشتی."
            } else {
                "نزدیک بود! بیشترِ کلمه‌های کلیدی را گفتی."
            },
        )

        // Neutral on purpose. The app cannot tell a wrong answer from a recogniser
        // error, and accusing a learner who said the sentence correctly is the
        // single most damaging thing this screen can do. What was heard stays in
        // the take card above, and moving on is always one tap away.
        verdict == SpeakingVerdict.RETRY -> InfoBanner(
            message = if (state.answeredByTyping) {
                "آنچه نوشتی با پاسخ این نوبت هم‌خوان نبود. اگر مطمئنی درست است، ادامه بده؛ وگرنه یک بار دیگر بنویس."
            } else {
                "آنچه شنیدم با پاسخ این نوبت هم‌خوان نبود. اگر مطمئنی درست گفتی، ادامه بده؛ وگرنه یک بار دیگر بگو."
            },
        )
    }

    // A typed answer needs no microphone, so a missing permission is not a problem
    // to report while the learner is using the keyboard.
    if (permissionRefused && !state.answeredByTyping && state.error == SpeechError.NONE) {
        IncorrectBanner(
            message = "برای پاسخ دادن به میکروفون نیاز داریم. دسترسی را از تنظیمات برنامه بدهید.",
        )
    }

    // Non-perfect takes show both sides plus the lesson's own note: the learner
    // needs the gap and the next thing to change, not just a verdict.
    if (verdict != null && verdict != SpeakingVerdict.CORRECT) {
        AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            Text(
                text = "جواب درست این نوبت:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EnglishText(
                text = turn.answer,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
            turn.tipFa?.let { tip ->
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = AppSpacing.sm),
                )
            }
        }
    }
}

/**
 * The keyboard path to the same answer, always under the microphone.
 *
 * Speaking stays the point of the exercise, but the recogniser needs a downloaded
 * model and a working microphone; without either the learner used to be locked out
 * of the conversation — and the conversation is what opens the next lesson. The
 * field is LTR (the RTL root would otherwise type the sentence backwards) and the
 * send action is a labelled button, not an unmarked icon. The text resets with the
 * turn, so an old sentence can never be sent as the next answer.
 */
@Composable
private fun TypedAnswer(
    turnKey: Int,
    onSend: (String) -> Unit,
) {
    var text by remember(turnKey) { mutableStateOf("") }

    fun send() {
        if (text.isBlank()) return
        onSend(text)
        text = ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = "یا پاسخ را تایپ کن",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = text,
                // A dialogue reply is one sentence: a paste cannot become a
                // paragraph, and the cap is applied here so the field never greys
                // out mid-sentence.
                onValueChange = { typed -> if (typed.length <= TYPED_ANSWER_MAX) text = typed },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Type your answer in English") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    imeAction = ImeAction.Done,
                    keyboardType = KeyboardType.Text,
                ),
                keyboardActions = KeyboardActions(onDone = { send() }),
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                ),
            )
        }
        OutlinedActionButton(
            text = "فرستادن پاسخ",
            onClick = { send() },
            modifier = Modifier.fillMaxWidth(),
            enabled = text.isNotBlank(),
        )
    }
}

/** A dialogue reply is one sentence, not an essay. */
private const val TYPED_ANSWER_MAX = 200

@Composable
private fun AnswerControls(
    state: ConversationUiState,
    permissionRefused: Boolean,
    onStart: () -> Unit,
    onEvent: (ConversationEvent) -> Unit,
) {
    val verdict = state.verdict

    when {
        // The device is still speaking. Keeping the button disabled (rather than
        // hiding it) tells the learner *why* nothing happens; the VM refuses a
        // take in this state either way, so a tap can never record the partner.
        state.isPartnerSpeaking -> {
            PrimaryButton(
                text = "پاسخ دادن",
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                enabled = false,
            )
            Text(
                text = "صبر کن تا سؤال کامل پخش شود، بعد جواب بده.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.isListening -> OutlinedActionButton(
            text = "پایان پاسخ",
            onClick = { onEvent(ConversationEvent.StopTake) },
            modifier = Modifier.fillMaxWidth(),
        )

        state.isPreparing -> OutlinedActionButton(
            text = "در حال آماده‌سازی…",
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            enabled = false,
        )

        verdict == SpeakingVerdict.CORRECT -> PrimaryButton(
            text = "ادامهٔ گفتگو",
            onClick = { onEvent(ConversationEvent.Next) },
            modifier = Modifier.fillMaxWidth(),
        )

        // "Near" is the target said with a slip: moving on is the default, and a
        // retry stays one tap away. Retry used to be the primary action here, which
        // is what sent learners back to repeat a sentence they had mostly said.
        verdict == SpeakingVerdict.NEAR -> {
            PrimaryButton(
                text = "ادامهٔ گفتگو",
                onClick = { onEvent(ConversationEvent.Next) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedActionButton(
                text = "تلاش دوباره",
                onClick = { onEvent(ConversationEvent.Retry) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // A miss (or a take the app never heard): retry is the point, but never a
        // dead end — a learner stuck on one long sentence still has to move on.
        verdict != null || state.unheard -> {
            PrimaryButton(
                text = "تلاش دوباره",
                onClick = { onEvent(ConversationEvent.Retry) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (verdict != null) {
                OutlinedActionButton(
                    text = "ادامهٔ گفتگو",
                    onClick = { onEvent(ConversationEvent.Next) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        else -> {
            PrimaryButton(
                text = "پاسخ دادن",
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (permissionRefused) {
                    "دسترسی میکروفون داده نشده است."
                } else {
                    "میکروفون را روشن کن و انگلیسی جواب بده."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Icon + text per verdict — never colour alone. */
@Composable
private fun VerdictMark(verdict: SpeakingVerdict) {
    val extended = LocalAppExtendedColors.current
    val (icon, tint) = when (verdict) {
        SpeakingVerdict.CORRECT -> Icons.Outlined.CheckCircle to extended.success
        SpeakingVerdict.NEAR -> Icons.Outlined.Info to extended.info
        SpeakingVerdict.RETRY -> Icons.Outlined.Refresh to MaterialTheme.colorScheme.error
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = when (verdict) {
                SpeakingVerdict.CORRECT -> "درست"
                SpeakingVerdict.NEAR -> "نزدیک"
                SpeakingVerdict.RETRY -> "دوباره"
            },
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(start = AppSpacing.xs),
        )
    }
}

@Composable
private fun ErrorCard(error: SpeechError) {
    val (title, subtitle) = when (error) {
        SpeechError.NO_MICROPHONE -> "میکروفون در دسترس نیست" to
            "این دستگاه میکروفون ندارد یا میکروفون را برنامهٔ دیگری گرفته است. این تمرین بدون میکروفون ممکن نیست."
        SpeechError.PERMISSION_DENIED -> "دسترسی به میکروفون داده نشد" to
            "برای پاسخ دادن به میکروفون نیاز داریم. از تنظیمات برنامه، مجوز میکروفون را فعال کنید."

        SpeechError.MODEL_MISSING -> "مدل گفتار پیدا نشد" to
            "مدل آفلاین تشخیص گفتار در برنامه نیست. نصب را با `scripts/fetch_vosk_model.sh` آماده و دوباره بسازید."

        SpeechError.ASSET_COPY_FAILED -> "آماده‌سازی مدل ناموفق بود" to
            "فضای کافی برای کپی مدل وجود ندارد یا کپی ناتمام مانده است. فضای دستگاه را آزاد کنید و دوباره تلاش کنید."

        SpeechError.INTERRUPTED -> "ضبط قطع شد" to
            "ضبط صدا وسط کار از کار افتاد. این تلاش حساب نشد؛ دوباره شروع کنید."

        SpeechError.NONE -> "" to ""
    }
    AppCard(
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.MicNone, contentDescription = null, Modifier.size(20.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = AppSpacing.xs),
                )
            }
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * The end of a pass: what the learner actually achieved, not just "finished".
 *
 * A conversation that ends on a blank "همهٔ گفتگوها را جواب دادی" throws away the
 * only feedback the session produced. The summary keeps the score (a ring, so the
 * share is read before the numbers), the breakdown (correct / near / retry) and
 * the whole transcript, then offers both ways out: run the same conversation
 * again, or go home.
 */
@Composable
private fun SessionSummary(
    state: ConversationUiState,
    onRestart: () -> Unit,
    onBack: () -> Unit,
) {
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            ProgressRing(
                progress = state.accuracyPercent / 100f,
                modifier = Modifier.size(88.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = persianPercent(state.accuracyPercent),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "درست",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Text(
                    text = "گفتگو تمام شد",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${persianMeasure(state.answeredCount, "نوبت")} جواب دادی: " +
                        "${persianMeasure(state.correctCount, "درست")}، " +
                        "${persianMeasure(state.nearCount, "نزدیک")} و " +
                        "${persianMeasure(state.retryCount, "نیازمند تکرار")}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.history.isNotEmpty()) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.compact),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                state.history.forEach { answered ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        VerdictMark(verdict = answered.verdict)
                        Column(Modifier.weight(1f)) {
                            EnglishText(
                                text = answered.turn.partnerLine ?: answered.turn.answer,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            EnglishText(
                                text = answered.said.ifBlank { "—" },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }

        PrimaryButton(
            text = "گفتگو از اول",
            onClick = onRestart,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpacing.md),
        )
        OutlinedActionButton(
            text = "بازگشت به خانه",
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpacing.sm),
        )
    }
}
