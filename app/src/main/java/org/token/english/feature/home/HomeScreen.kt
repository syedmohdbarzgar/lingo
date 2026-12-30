package org.token.english.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.token.english.core.billing.CompanionApp
import org.token.english.core.billing.StorePage
import org.token.english.core.common.ContentStatus
import org.token.english.core.common.bidiNumber
import org.token.english.core.common.persianMeasure
import org.token.english.core.common.persianPercent
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.DialogShape
import org.token.english.core.designsystem.LocalAppExtendedColors
import org.token.english.core.designsystem.component.AppCard
import org.token.english.core.designsystem.component.AppChip
import org.token.english.core.designsystem.component.AppEmptyState
import org.token.english.core.designsystem.component.CefrBadge
import org.token.english.core.designsystem.component.EnglishText
import org.token.english.core.designsystem.component.LevelHeroCard
import org.token.english.core.designsystem.component.PrimaryButton
import org.token.english.core.designsystem.component.ProgressRing
import org.token.english.core.designsystem.component.SecondaryButton
import org.token.english.core.designsystem.component.SectionHeader
import org.token.english.core.designsystem.component.StaggeredReveal
import org.token.english.core.designsystem.component.TagChip
import org.token.english.core.designsystem.component.rememberPageReveal
import org.token.english.core.designsystem.component.SkillTrackProgress
import org.token.english.di.homeViewModelFactory
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.Lesson
import org.token.english.domain.engine.SkillProfile
import org.token.english.domain.model.Skill
import org.token.english.domain.usecase.FocusPlan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    /**
     * Screen-level seam (checklist v15 B-6): the screen smoke tests inject a
     * ViewModel built from fakes; production omits this and gets the
     * container-wired one, exactly as before.
     */
    vm: HomeViewModel = viewModel(factory = homeViewModelFactory()),
    onOpenLesson: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReview: () -> Unit,
    /** Speaking practice: say the lesson's target sentences back, graded on-device. */
    /** Opens a lesson's dialogue; null asks the screen to pick the current one. */
    onOpenConversation: (String?) -> Unit,
    /** Focused practice on the engine's weak spot: (lessonId, curriculum node id). */
    onOpenFocus: (String, String) -> Unit,
    /**
     * Optional centered banner after today's plan (the app shell supplies it only
     * when ads are allowed: no Zaribar companion, real internet and a reachable
     * Iran-domestic host). Null in tests and on the ad-free tier, so no empty gap.
     */
    inlineAd: (@Composable () -> Unit)? = null,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.greeting,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "آماده یادگیری امروز؟",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "تنظیمات")
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }

        // An empty Home must say why it is empty. Both failures are local — the
        // bundle ships in the APK and the progress lives in Room — so the copy never
        // blames the connection (AGENTS §6), and the retry re-runs the same work.
        if (state.hasLoadError) {
            val contentMissing = state.contentStatus == ContentStatus.FAILED
            // The rebuild is confirmed first: it does not delete anything, but it is the
            // one action that ends this session (the app restarts), so it must never
            // fire from a single stray tap under the retry button.
            var confirmRepair by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                AppEmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = when {
                        // The rebuild worked but the app could not come back by itself.
                        state.needsManualRestart -> "یک قدم مانده"
                        contentMissing -> "محتوای درس‌ها آماده نشد"
                        else -> "اطلاعات یادگیری خوانده نشد"
                    },
                    subtitle = when {
                        // Nothing here can be retried: the handle this process holds is
                        // closed, so the honest next step is the learner's own relaunch.
                        state.needsManualRestart ->
                            "پایگاه دادهٔ تازه ساخته شد. برنامه را کامل ببند و دوباره باز کن تا " +
                                "درس‌ها از بستهٔ آفلاین خوانده شوند."
                        // The rebuild itself failed: say that, instead of showing the
                        // same explanation again as if the tap had done nothing.
                        state.repairFailed ->
                            "فایل خراب جابه‌جا نشد، برای همین هنوز چیزی خواندنی نیست. یک بار دیگر " +
                                "تلاش کن؛ اگر باز هم نشد با پشتیبانی تماس بگیر."
                        contentMissing ->
                            "درس‌ها از بستهٔ آفلاین روی همین گوشی خوانده می‌شوند و آماده‌سازی آن‌ها کامل نشد. " +
                                "این خطا به اینترنت مربوط نیست؛ یک بار دیگر تلاش کن."
                        else ->
                            "پیشرفت و برنامهٔ تو روی همین گوشی ذخیره شده است، اما خواندنشان این بار " +
                                "کامل نشد. این خطا به اینترنت مربوط نیست؛ یک بار دیگر تلاش کن."
                    },
                    actionText = if (state.needsManualRestart) null else "تلاش دوباره",
                    onAction = if (state.needsManualRestart) null else vm::retry,
                    // P1-7: a core that will not load is the critical case, so the
                    // error state also offers the publisher page — the only support
                    // channel this app has, and the one the About page names.
                    secondaryActionText = "ارتباط با پشتیبانی",
                    onSecondaryAction = { StorePage.open(context) },
                    // Only Room refusing to open the database offers the rebuild: for a
                    // bad asset the retry above is the right answer, and a rebuild there
                    // would wipe a perfectly readable progress file for nothing.
                    extraActionText = if (state.canRepairDatabase) "ساخت دوبارهٔ پایگاه داده" else null,
                    onExtraAction = if (state.canRepairDatabase) ({ confirmRepair = true }) else null,
                )
            }
            if (confirmRepair) {
                AlertDialog(
                    onDismissRequest = { confirmRepair = false },
                    shape = DialogShape,
                    title = { Text("پایگاه داده از نو ساخته شود؟") },
                    text = {
                        Text(
                            "فایل اطلاعاتی که باز نمی‌شود کنار گذاشته می‌شود و برنامه از نو باز می‌شود. " +
                                "درس‌های تمام‌شده، مرورها و آمار یادگیری روی این گوشی بازنمی‌گردند، اما " +
                                "درس‌ها و واژه‌ها دوباره از بستهٔ آفلاین ساخته می‌شوند. فایل خراب پاک نمی‌شود.",
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmRepair = false
                                vm.repairDatabase()
                            },
                        ) { Text("بساز") }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmRepair = false }) { Text("انصراف") }
                    },
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            // The page assembles itself in reading order instead of appearing all at
            // once ("every card at the same time" was the complaint): one clock, and
            // each slot reads its own window out of it. See StaggeredReveal.
            val reveal = rememberPageReveal()
            var slot = 0

            StaggeredReveal(reveal, slot++) { LevelHeroCard(state.level) }

            state.stats?.let { stats ->
                StaggeredReveal(reveal, slot++) { StreakRow(stats) }
            }

            StaggeredReveal(reveal, slot++) { DailyGoalCard(state) }

            val nextLevel = state.nextLevel
            if (state.levelComplete && nextLevel != null) {
                StaggeredReveal(reveal, slot++) {
                    LevelUpCard(
                        currentLevel = state.level,
                        nextLevel = nextLevel,
                        onAdvance = vm::advanceLevel,
                    )
                }
            }

            // Both banners take their place in the reveal order (design audit, item 5):
            // they used to appear instantly while every card around them rose in.
            if (state.accessKnown && org.token.english.core.billing.CompanionOffer.isOffered(
                    state.companionStatus,
                    state.access,
                    state.accessReason,
                    storeLinkAllowed = org.token.english.BuildConfig.EXTERNAL_COMPANION_OFFER,
                )
            ) {
                StaggeredReveal(reveal, slot++) {
                    CompanionOfferBanner(state)
                }
            }

            if (state.accessReason == org.token.english.core.billing.AccessReason.COMPANION_APP) {
                StaggeredReveal(reveal, slot++) { CompanionFreeStatus() }
            }

            state.plan?.let { plan ->
                StaggeredReveal(reveal, slot++) {
                    TodayPlanCard(
                        plan = plan,
                        onOpenReview = onOpenReview,
                        onOpenLesson = onOpenLesson,
                        onOpenFocus = onOpenFocus,
                    )
                }
                StaggeredReveal(reveal, slot++) {
                    TodayLessonCard(
                        plan = plan,
                        dialogueDue = state.dialogueDue,
                        onStart = { plan.nextLesson?.let { onOpenLesson(it.id) } },
                        onOpenReview = onOpenReview,
                        onOpenConversation = { onOpenConversation(it) },
                    )
                }
            }

            // The extra inline banner sits after the day's action cards and before
            // the weak-spot/secondary area: one more visible, non-blocking ad on the
            // busiest screen, in the same reveal order as every other card.
            if (inlineAd != null) {
                StaggeredReveal(reveal, slot++) { inlineAd() }
            }

            state.focus?.let { focus ->
                StaggeredReveal(reveal, slot++) {
                    FocusSpotCard(
                        focus = focus,
                        onStart = { onOpenFocus(focus.lessonId, focus.itemId) },
                    )
                }
            }

            // Secondary cards sit behind «بیشتر» (design audit, item 5): Home had ten
            // cards at once and the one thing to do now («شروع مرور» / «شروع درس»)
            // stopped being the obvious next tap. The three below are still one tap
            // away, and the choice survives rotation.
            var showMore by rememberSaveable { mutableStateOf(false) }
            TextButton(
                onClick = { showMore = !showMore },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(if (showMore) "کمتر" else "بیشتر: مکالمه، مهارت‌ها و نظر شما")
            }

            if (showMore) {
                StaggeredReveal(reveal, slot++) {
                    ConversationCard(
                        lessonTitleFa = state.dialogueDue?.titleFa,
                        onStart = { onOpenConversation(state.dialogueDue?.id) },
                    )
                }

                StaggeredReveal(reveal, slot++) { SkillsCard(profiles = state.profiles) }

                StaggeredReveal(reveal, slot++) {
                    FeedbackCard(onOpenStore = { StorePage.open(context) })
                }
            }

        }
    }
}

/**
 * The streak row sits above the daily goal: a streak is built by today's practice,
 * so when less than a minute is done today the line says what keeps it alive.
 */
@Composable
private fun StreakRow(stats: org.token.english.domain.model.StudyStats) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        Icon(
            Icons.Default.LocalFireDepartment,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        val base = if (stats.streakDays > 0) {
            "${persianMeasure(stats.streakDays, "روز")} پیاپی یادگیری"
        } else {
            "زنجیرهٔ یادگیری"
        }
        val text = if (stats.todayStudySeconds < org.token.english.reminder.DailyReminder.STUDIED_TODAY_SECONDS) {
            "$base — تمرین امروز زنجیره را نگه می‌دارد"
        } else {
            base
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Shown once the learner has finished every lesson at their current level, so the
 * path upward is explicit instead of implied by the next-lesson card.
 */
@Composable
private fun LevelUpCard(
    currentLevel: LearningLevel,
    nextLevel: LearningLevel,
    onAdvance: () -> Unit,
) {        AppCard {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                SectionHeader("سطح بعدی")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    CefrBadge(currentLevel)
                    Text(
                        text = "این سطح را کامل کردید.",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    CefrBadge(nextLevel)
                    Text(
                        text = "برای ادامه مسیر، به این سطح بروید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            PrimaryButton(
                text = "ادامه در سطح ${nextLevel.name}",
                onClick = onAdvance,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Free-access companion (org.token.zaribar): while it is installed the subscription
 * costs nothing. This is a status, not a task and not an announcement — it used to be
 * a full-width brand-blue card above «برنامهٔ امروز», louder than the day's own action
 * (design audit, item 1; docs/design-direction.md: the accent is never a whole
 * background). Now it is one quiet neutral line with a check mark, at the bottom of
 * Home, and it carries no store link: the companion is already on the device.
 */
@Composable
private fun CompanionFreeStatus() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "تبلیغات خاموش است — «زریبار» روی این دستگاه نصب است.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The ad-free route, on Home: the companion app turns ads off, so it is the only
 * "free" route Home talks about. It renders only while the offer can be taken
 * ([CompanionOffer.isOffered]): a device that already holds the grant gets no
 * download prompt back.
 */
@Composable
private fun CompanionOfferBanner(state: HomeUiState) {
    // Not before the stored record lands: the defaults (LOCKED / ABSENT) would show the
    // offer to a subscriber or a granted install for a frame.
    if (!state.accessKnown) return
    val offered = org.token.english.core.billing.CompanionOffer.isOffered(
        companionStatus = state.companionStatus,
        access = state.access,
        reason = state.accessReason,
        storeLinkAllowed = org.token.english.BuildConfig.EXTERNAL_COMPANION_OFFER,
    )
    if (!offered) return
    // Installed but untrusted (N-3): the build on the device is not one we can
    // grant for — say "update", never "install it again".
    val untrusted = state.companionStatus == org.token.english.core.billing.CompanionStatus.UNTRUSTED
    val context = LocalContext.current

    // The card's own action is the route it describes: one tap opens the companion's
    // store page, and installing it turns the ads off.
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Text(
                text = if (untrusted) "نسخهٔ «زریبار» تأییدنشده است" else "راه رایگان: «زریبار»",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = if (untrusted) {
                    "«زریبار» روی این دستگاه هست اما نسخه‌اش تأیید نمی‌شود؛ آن را از کافه " +
                        "بازار به‌روزرسانی کنید تا تبلیغات خاموش شود."
                } else {
                    "با نصب «زریبار» از کافه بازار، تبلیغات این برنامه خاموش می‌شود."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryButton(
                text = if (untrusted) "به‌روزرسانی از کافه بازار" else "دریافت از کافه بازار",
                onClick = { CompanionApp.openDownloadPage(context) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Conversation practice, introduced instead of merely named (v28).
 *
 * It used to be a bare «تمرین مکالمه» button at the bottom of Home — a label that
 * told the learner nothing about what would happen inside, so the feature only
 * existed for people who already knew it. The card says who speaks first, that
 * the answer is spoken aloud, that the feedback is immediate, and that none of it
 * touches the network; the button is the last thing in the card, not the card.
 */
@Composable
private fun ConversationCard(lessonTitleFa: String?, onStart: () -> Unit) {
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.MicNone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Text(
                    text = "تمرین مکالمه",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "پارتنر می‌پرسد، تو بلند جواب می‌دهی.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
                    text = lessonTitleFa?.let { "گفتگوی درس «$it» مانده است." }
                        ?: "برای هر درس یک گفتگو ساخته شده؛ سؤال را می‌شنوی، با میکروفون پاسخ می‌دهی و " +
                        "همان لحظه می‌فهمی جمله‌ات درست بود یا نه — بعد گفتگو ادامه پیدا می‌کند.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = AppSpacing.sm),
                )

        Row(
            modifier = Modifier.padding(top = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            AppChip(label = "بدون اینترنت")
            AppChip(label = "بازخورد فوری")
            AppChip(label = "گفتگوی دوبخشی")
        }

        PrimaryButton(
            text = "شروع گفتگو",
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpacing.sm),
        )
    }
}

@Composable
private fun DailyGoalCard(state: HomeUiState) {
    val plan = state.plan
    val goal = plan?.targetMinutes ?: 15
    val doneSeconds = plan?.todayStudySeconds ?: 0L
    val doneMinutes = doneSeconds / 60
    val progress = if (goal <= 0) 0f else doneSeconds.toFloat() / (goal * 60)

    AppCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            // One indicator, not two (design audit, item 5): the ring and the bar under
            // it showed the same 0..1 value side by side. The ring stays — it is the
            // card's mark — and the body states the same fact in words.
            ProgressRing(
                progress = progress,
                modifier = Modifier.size(84.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = bidiNumber(doneMinutes.toInt()),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = dailyGoalRingLabel(goal),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "هدف امروز",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (doneSeconds >= goal * 60) {
                        "هدف امروز انجام شد. آفرین!"
                    } else {
                        dailyGoalProgressLabel(doneMinutes.toInt(), goal)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The remediation engine's weak spot (checklist B-1): one specific node, why it is
 * worth drilling now, and what it blocks. The card carries the engine's own words;
 * the screen only renders them (technical spec §19).
 */
@Composable
private fun FocusSpotCard(focus: FocusPlan, onStart: () -> Unit) {
    // Default surface, like every other card on the page. The tinted families this
    // card used to wear (amber / violet / green) turned the home screen into three
    // competing colours for the same three actions; the sections are already told
    // apart by their title, so the colour was decoration, not information.
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            SectionHeader("نقطهٔ ضعف")
            Text(
                text = focus.titleFa,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = focus.reasonFa,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = buildString {
                    append("تسلط فعلی ${persianPercent((focus.mastery * 100).toInt())}")
                    if (focus.blockedCount > 0) {
                        append(" — ${persianMeasure(focus.blockedCount, "مفهوم بعدی")} به آن گره خورده است")
                    }
                },
                style = MaterialTheme.typography.labelMedium,
            )
            PrimaryButton(
                text = "تمرین هدفمند",
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** One plan action's tag: its label, the theme pair behind it, and its icon. */
private data class ActionTag(
    val label: String,
    val container: Color,
    val content: Color,
    val icon: ImageVector,
)

/**
 * "Today's plan" (checklist B-1): the adaptive planner's ordered actions, each
 * with the reason the engine chose it. The screen renders the decision — it never
 * decides the order or the justification (technical spec §19).
 */
@Composable
private fun TodayPlanCard(
    plan: org.token.english.domain.model.TodayPlan,
    onOpenReview: () -> Unit,
    onOpenLesson: (String) -> Unit,
    /** Focused session on one node: (lessonId, node id) — what a retest opens. */
    onOpenFocus: (String, String) -> Unit,
) {
    if (plan.actions.isEmpty()) return
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            SectionHeader("برنامهٔ امروز")
            plan.actions.forEach { action ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = action.titleFa,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = action.reasonFa,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    // A TagChip, not a pale AppChip: the kind of each action must read
                    // before the label does, and «غیرفعال» was the wrong impression
                    // (design audit, item 9). Colour + icon, both from the theme.
                    val type = action.type
                    val ext = LocalAppExtendedColors.current
                    val (label, container, content, icon) = when (type) {
                        org.token.english.domain.model.LearningActionType.REVIEW ->
                            ActionTag("مرور", ext.infoContainer, ext.onInfo, Icons.Outlined.Replay)
                        org.token.english.domain.model.LearningActionType.REMEDIATE ->
                            ActionTag("پیش‌نیاز", ext.warningContainer, ext.onWarning, Icons.Outlined.WarningAmber)
                        org.token.english.domain.model.LearningActionType.RETEST ->
                            ActionTag("بازآزمایی", ext.violetContainer, ext.onViolet, Icons.Outlined.Refresh)
                        org.token.english.domain.model.LearningActionType.LEARN ->
                            ActionTag("درس جدید", ext.successContainer, ext.onSuccess, Icons.AutoMirrored.Outlined.MenuBook)
                        org.token.english.domain.model.LearningActionType.PRACTISE ->
                            ActionTag("تمرین", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Icons.Outlined.Edit)
                    }
                    TagChip(label = label, containerColor = container, contentColor = content, icon = icon)
                }
            }
            val lead = plan.actions.first()
            when {
                lead.type == org.token.english.domain.model.LearningActionType.REVIEW -> PrimaryButton(
                    text = "شروع مرور ${persianMeasure(plan.dueReviewCount, "کارت")}",
                    onClick = onOpenReview,
                    modifier = Modifier.fillMaxWidth(),
                )
                // A retest is a focused block on the node it names, not the lesson
                // the day happens to point at (chapter 1).
                lead.type == org.token.english.domain.model.LearningActionType.RETEST &&
                    lead.lessonId != null && lead.itemId != null -> {
                    // Bound here, not inside the lambda: a `!!` in a tap handler is a crash the
                    // compiler stops protecting the moment the guard and the use drift apart.
                    val lessonId = lead.lessonId
                    val itemId = lead.itemId
                    PrimaryButton(
                        text = "بازآزمایی ${lead.titleFa}",
                        onClick = { onOpenFocus(lessonId, itemId) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> plan.nextLesson?.let { lesson ->
                    PrimaryButton(
                        text = "شروع درس: ${lesson.titleFa}",
                        onClick = { onOpenLesson(lesson.id) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayLessonCard(
    plan: org.token.english.domain.model.TodayPlan,
    dialogueDue: Lesson?,
    onStart: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            SectionHeader("مسیر امروز")

            // The engine-driven card above already offers the review CTA; only
            // fall back to this row when the plan has no actions yet (graph not
            // seeded, or a focus-less day).
            if (plan.dueReviewCount > 0 && plan.actions.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "مرور امروز",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "${persianMeasure(plan.dueReviewCount, "مورد")} آماده مرور است",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    PrimaryButton(
                        text = "شروع مرور",
                        onClick = onOpenReview,
                    )
                }
            }

            val lesson = plan.nextLesson
            if (lesson != null) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Text(
                        text = "درس بعدی",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    EnglishText(
                        text = lesson.title,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = lesson.titleFa,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CefrBadge(lesson.level)
                        AppChip(label = persianMeasure(lesson.estimatedMinutes, "دقیقه"))
                        AppChip(label = lesson.topic)
                    }
                    // The gate: a lesson is finished when its dialogue has been
                    // spoken too, so while one is owed the card offers the
                    // conversation instead of the next lesson.
                    if (dialogueDue != null) {
                        PrimaryButton(
                            text = "تمرین مکالمهٔ درسی که مانده",
                            onClick = { onOpenConversation(dialogueDue.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "برای شروع این درس، اول مکالمهٔ «${dialogueDue.titleFa}» را " +
                                    "تا آخر انجام بده.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        PrimaryButton(
                            text = "شروع درس",
                            onClick = onStart,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Text(
                    text = "همه درس‌های این سطح را تمام کردید. برای ادامه مسیر، در مرور واژه‌ها تمرین کنید.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun FeedbackCard(onOpenStore: () -> Unit) {
    // A plain invitation to the store page this build ships to: progress happens in
    // the app, but a review is written in the marketplace, so the card opens the same
    // store page StorePage already owns (flavor deep link, then web fallback).
    AppCard(onClick = onOpenStore) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            SectionHeader("نظر شما")
            Text(
                text = "تجربه، پیشنهاد یا انتقاد خود را دربارهٔ این برنامه در بخش نظرات فروشگاه بنویسید. " +
                    "همین نظرها راه بهتر شدن درس‌ها و تمرین‌ها را نشان می‌دهد.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "با یک ضربه به بخش نظرات فروشگاه می‌روید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SkillsCard(profiles: List<SkillProfile>) {
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
            SectionHeader("مهارت‌ها")
            // The same three tracks Progress shows (P2). This card used to list
            // Vocabulary / Grammar / Listening, which was neither the profile's axes
            // nor the same set the Progress screen presented.
            val hasData = profiles.any { it.evidence > 0 }
            if (!hasData) {
                Text(
                    text = "با اولین تمرین، سطح مهارت‌هایت اینجا نمایش داده می‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                profiles.forEach { profile ->
                    SkillTrackProgress(profile = profile, compact = true)
                }
            }
        }
    }
}
