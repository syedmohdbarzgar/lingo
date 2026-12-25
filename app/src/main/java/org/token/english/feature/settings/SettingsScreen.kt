package org.token.english.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewmodel.compose.viewModel
import org.token.english.BuildConfig
import org.token.english.R
import org.token.english.core.common.bidiNumber
import org.token.english.core.common.persianMeasure
import org.token.english.core.billing.CompanionApp
import org.token.english.core.billing.CompanionOffer
import org.token.english.core.billing.CompanionStatus
import org.token.english.core.billing.StorePage
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.DialogShape
import org.token.english.core.designsystem.LocalAppExtendedColors
import org.token.english.core.designsystem.SheetShape
import org.token.english.core.designsystem.TouchTargetMin
import org.token.english.core.designsystem.component.AppCard
import org.token.english.core.designsystem.component.AppChip
import org.token.english.core.designsystem.component.AppEmptyState
import org.token.english.core.designsystem.component.AppSwitch
import org.token.english.core.designsystem.component.EnglishText
import org.token.english.core.designsystem.component.InfoBanner
import org.token.english.core.designsystem.component.levelTint
import org.token.english.core.designsystem.component.OutlinedActionButton
import org.token.english.core.designsystem.component.PrimaryButton
import org.token.english.core.audio.DeviceCapabilities
import org.token.english.core.audio.TtsBlocker
import org.token.english.core.audio.TtsEngineKind
import org.token.english.core.audio.TtsEnginePlan
import org.token.english.core.audio.TtsEngines
import org.token.english.core.audio.kitten.KittenCatalog
import org.token.english.core.designsystem.component.SecondaryButton
import org.token.english.core.designsystem.component.SectionHeader
import org.token.english.di.settingsViewModelFactory
import org.token.english.domain.model.AppSettings
import org.token.english.domain.model.LearningLevel
import org.token.english.domain.model.SpeechPace
import org.token.english.domain.model.ThemeMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onReTakePlacement: () -> Unit,
    onOpenPaywall: () -> Unit,
    /** Opens the Kitten voice's download screen (the model is served by the datacenter). */
    onOpenKittenVoice: () -> Unit = {},
    /**
     * Whether a verified Kitten model is on disk and readable.
     *
     * A function rather than a value: Settings is re-entered after a download, and a value captured
     * when the graph was first built would still say "not installed" after the learner fetched 15 MB.
     */
    kittenInstalled: () -> Boolean = { false },
    /** The words the downloaded voice could not pronounce in the last sentence (see `AppContainer`). */
    kittenUnsaid: StateFlow<List<String>>? = null,
    /** True once the downloaded voice was chosen and produced no sound (see `AppContainer`). */
    kittenFault: StateFlow<Boolean>? = null,
    /** Choosing the voice again is a reason to try it once more. */
    onClearKittenFault: () -> Unit = {},
    /**
     * The screen's state holder, as a parameter for the same reason Home, Lesson and Review take
     * one: `ScreenSmokeTest` builds it from fakes, and the loading state cannot be reached any other
     * way — the real factory answers before the first frame.
     */
    vm: SettingsViewModel = viewModel(factory = settingsViewModelFactory()),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showResetDialog by remember { mutableStateOf(false) }
    var showReminderTimeDialog by remember { mutableStateOf(false) }
    var infoPage by remember { mutableStateOf<InfoPage?>(null) }
    val context = LocalContext.current
    // API 33+: notifications need an explicit grant, requested the first time
    // the learner switches the reminder on. Denied → the toggle simply stays off.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.setDailyReminderEnabled(true)
        } else {
            Toast.makeText(
                context,
                "برای دریافت یادآوری، اجازه اعلان‌ها لازم است.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("تنظیمات", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                },
            )
        },
    ) { padding ->
        // Default switches are not "the stored settings": if the read failed, say so
        // rather than presenting invented values as facts.
        if (state.loadFailed) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                AppEmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = "تنظیمات خوانده نشد",
                    subtitle = "تنظیمات تو روی همین گوشی ذخیره شده‌اند، اما خواندنشان این بار " +
                        "کامل نشد. این خطا به اینترنت مربوط نیست؛ یک بار دیگر تلاش کن.",
                    actionText = "تلاش دوباره",
                    onAction = vm::retry,
                )
            }
            return@Scaffold
        }

        // Same rule, one step earlier: a switch drawn before the record lands is a default being
        // passed off as the learner's choice. Wait for the read instead of flashing level A1 and
        // 19:00 over it (`SettingsUiState.isReady`).
        if (!state.isReady) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "در حال خواندن تنظیمات…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Scaffold
        }

        val settings = state.settings
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            SubscriptionCard(
                state = state,
                onOpenPaywall = onOpenPaywall,
                onDownloadCompanion = { CompanionApp.openDownloadPage(context) },
            )

            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader("ظاهر")
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        ThemeMode.entries.forEach { mode ->
                            AppChip(
                                label = when (mode) {
                                    ThemeMode.SYSTEM -> "سیستم"
                                    ThemeMode.LIGHT -> "روشن"
                                    ThemeMode.DARK -> "تاریک"
                                },
                                selected = settings?.themeMode == mode,
                                onClick = { vm.setThemeMode(mode) },
                            )
                        }
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader("هدف روزانه")
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        listOf(10, 15, 20, 30).forEach { minutes ->
                            AppChip(
                                label = persianMeasure(minutes, "دقیقه"),
                                selected = settings?.dailyGoalMinutes == minutes,
                                onClick = { vm.setDailyGoal(minutes) },
                            )
                        }
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        Text("صدای تلفظ", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "پخش صدا با موتور گفتار دستگاه — بدون اینترنت.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings?.soundEnabled ?: true,
                        onCheckedChange = vm::setSoundEnabled,
                    )
                }
            }

            // The pace the app speaks at. It used to be one engine-wide constant
            // (0.75), which a learner whose listening improved could not move — and a
            // faster phone voice was just as fixed. Three steps, all applied to every
            // English utterance, because they are all learning material.
            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader("سرعت صدا")
                    Text(
                        text = "همهٔ جمله‌های انگلیسی — تمرین شنیداری، تلفظ واژه و گفت‌وگو — با همین سرعت " +
                            "پخش می‌شوند. «معمولی» همان سرعتی است که اپ از ابتدا با آن حرف می‌زند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val pace = settings?.speechPace ?: SpeechPace.DEFAULT
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        SpeechPace.entries.forEach { option ->
                            AppChip(
                                label = when (option) {
                                    SpeechPace.SLOW -> "آهسته"
                                    SpeechPace.STANDARD -> "معمولی"
                                    SpeechPace.NATURAL -> "طبیعی"
                                },
                                selected = pace == option,
                                onClick = { vm.setSpeechPace(option) },
                            )
                        }
                    }
                }
            }

            // Which engine speaks. Android's TTS is a service, not a library: a phone can carry the
            // vendor's engine, Google's and one installed for another language, and the learner is
            // the only one who knows which sounds right to them. "System default" stays the first
            // choice and the fallback, because that is the choice they already made in Android's own
            // settings — the app overrides it only when asked to.
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                SectionHeader("موتور صدا")
                // Read once per visit; leaving and coming back re-reads it, which is enough for an
                // engine installed from the store while the app was open.
                val facts = remember { DeviceCapabilities.facts(context) }
                // Re-read on every visit: a download that finished while this screen was behind
                // the voice screen is exactly the moment the row has to become a voice.
                var kittenReady by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { kittenReady = kittenInstalled() }
                val plan = remember(facts, kittenReady) { TtsEnginePlan.of(facts, kittenReady) }
                // The device's own default is a choice the learner made outside the app: with
                // nothing stored it is what speaks, so it is what the chips must show as selected.
                val defaultEngine = remember { DeviceCapabilities.defaultEnginePackage(context) }
                val effectiveEngine = TtsEngines.effective(settings?.ttsEngine, defaultEngine)
                val extended = LocalAppExtendedColors.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(extended.infoContainer)
                        .padding(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = extended.onInfo,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "اندروید ${bidiNumber(facts.sdkInt)} · " +
                            "${facts.abis.firstOrNull() ?: "—"} · " +
                            persianMeasure(facts.ramMb / 1024, "گیگابایت رم") +
                            if (facts.armV82) " · ARMv8.2" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onInfo,
                    )
                }
                Text(
                    text = "پیش از پیشنهاد هر موتور، برنامه سخت‌افزار این گوشی را می‌سنجد؛ موتوری " +
                        "که دستگاه نمی‌تواند اجرا کند با دلیل نشان داده می‌شود و دانلودش پیشنهاد نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // One sentence for the phone that has nothing: a Huawei with no Google engine is
                // refused by every row below, each for its own reason, and a learner reading three
                // reasons has to work out that the answer is «صدایی نیست». Both cases name the way
                // out — download the small model, or keep the lesson silent on a phone that cannot
                // run one — instead of leaving the rows to imply it.
                when {
                    plan.speaksToday -> Unit
                    plan.speaksAfterDownload -> InfoBanner(
                        message = "این گوشی الان صدایی ندارد. با دانلود مدل Kitten (۱۵ یا ۳۰ " +
                            "مگابایت) درس‌ها خوانده می‌شوند؛ تا آن زمان جمله‌ها نوشته می‌شوند.",
                    )
                    else -> InfoBanner(
                        message = "این گوشی هیچ موتور صدایی ندارد: موتور Google نصب نیست و مدل " +
                            "Kitten به اندروید ۱۲ یا بالاتر نیاز دارد. درس‌ها بی‌صدا کار می‌کنند و " +
                            "جمله‌ها نوشته می‌شوند.",
                    )
                }

                // Google: the engine the phone already has. Android 8.0+, 64-bit, installed and
                // enabled — otherwise the learner is sent to why, not to a download.
                val google = plan.option(TtsEngineKind.GOOGLE)
                val googleChosen = effectiveEngine == DeviceCapabilities.GOOGLE_TTS_PACKAGE
                EngineCard(
                    name = "Google TTS",
                    status = if (google.playable) "آماده · قابل انتخاب" else "غیرفعال روی این دستگاه",
                    tone = if (google.playable) EngineTone.READY else EngineTone.INACTIVE,
                    detail = if (google.selectable) {
                        "موتور گفتار خود اندروید؛ بدون نیاز به اینترنت و بدون حجم اضافه در برنامه."
                    } else {
                        google.blockers.joinToString("؛ ") { blockerText(it) }
                    },
                    selected = google.playable && googleChosen,
                ) {
                    when {
                        !google.selectable -> OutlinedActionButton(
                            text = "غیرقابل انتخاب",
                            onClick = {},
                            enabled = false,
                        )
                        googleChosen -> SelectedEngineButton()
                        else -> OutlinedActionButton(
                            text = "انتخاب",
                            onClick = {
                                // Choosing the engine the phone already uses stores nothing, so the
                                // record keeps meaning "the device's default" instead of gaining a
                                // second spelling of the same choice.
                                vm.setTtsEngine(
                                    TtsEngines.storedChoice(
                                        DeviceCapabilities.GOOGLE_TTS_PACKAGE,
                                        defaultEngine,
                                    ),
                                )
                            },
                        )
                    }
                }

                // Phonon: the better downloaded voice, offered only where the CPU and the RAM
                // can carry it. No inference engine ships for it yet, and the row says so.
                val phonon = plan.option(TtsEngineKind.PHONON)
                EngineCard(
                    name = "Phonon TTS",
                    status = if (phonon.downloadable) "فقط دانلود · هنوز پخش نمی‌کند" else "ناسازگار با این دستگاه",
                    tone = if (phonon.downloadable) EngineTone.WARNING else EngineTone.INACTIVE,
                    detail = if (phonon.downloadable) {
                        "حدود ۵۰ مگابایت، پخش جریانی و صدای بهتر. موتور استنتاج آن هنوز در " +
                            "برنامه نیست، پس فعلاً فقط دانلود مدل ممکن است."
                    } else {
                        phonon.blockers.joinToString("؛ ") { blockerText(it) }
                    },
                    selected = false,
                ) {
                    if (phonon.downloadable) {
                        OutlinedActionButton(
                            text = "غیرقابل انتخاب",
                            onClick = {},
                            enabled = false,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = extended.onWarning,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "لینک دانلود مدل هنوز تنظیم نشده است.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.onWarning,
                            )
                        }
                    }
                }

                // Kitten: Pico/Nano on the CPU for the phones the first two left behind.
                //
                // Shown in a **release** build only once a downloaded model can speak. The download
                // itself works, and that is exactly the trap: «دانلود شد» read as «آماده است», the
                // learner looked for a Kitten row among the engines, found none, and there was no
                // honest answer on screen. A debug build keeps the row to test the pipeline, with a
                // label that cannot be mistaken for a working voice.
                val kitten = plan.option(TtsEngineKind.KITTEN)
                // Three states, three sentences, and the button is never one of them: a voice that
                // is on disk can be chosen; a voice that is compatible but absent is a download;
                // a phone that cannot run it is a reason. The confusion this replaces was the
                // model saying "installed" while no engine existed to pick.
                val kittenChosen = settings?.ttsEngine == TtsEnginePlan.KITTEN_PACKAGE
                // A skipped name is inaudible as a mistake: the sentence just sounds a word short.
                // It is shown where the voice is chosen, and only while this voice is the one
                // speaking — another engine never reports what it cannot say.
                val unsaid by (kittenUnsaid ?: remember { MutableStateFlow(emptyList<String>()) })
                    .collectAsStateWithLifecycle()
                val kittenBroken by (kittenFault ?: remember { MutableStateFlow(false) })
                    .collectAsStateWithLifecycle()
                EngineCard(
                    name = "Kitten TTS",
                    status = when {
                        kitten.playable -> "آماده · قابل انتخاب"
                        kitten.downloadable -> "دانلود نشده · هنوز صدایی ندارد"
                        else -> "ناسازگار با این دستگاه"
                    },
                    tone = when {
                        kitten.playable -> EngineTone.READY
                        kitten.downloadable -> EngineTone.WARNING
                        else -> EngineTone.INACTIVE
                    },
                    detail = when {
                        kitten.playable ->
                            "مدل روی گوشی است و صدای درس‌ها را همین موتور (روی CPU، بدون " +
                                "اینترنت) می‌سازد."
                        kitten.downloadable ->
                            "مدل‌های ۱۵ تا ۳۰ مگابایتی روی CPU. تا وقتی مدل دانلود نشود، " +
                                "صدای درس‌ها از موتور دستگاه می‌آید."
                        else -> kitten.blockers.joinToString("؛ ") { blockerText(it) }
                    },
                    selected = kitten.playable && kittenChosen,
                ) {
                    when {
                        kitten.playable -> Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            if (kittenChosen) {
                                SelectedEngineButton(
                                    onClick = {
                                        onClearKittenFault()
                                        vm.setTtsEngine(TtsEnginePlan.KITTEN_PACKAGE)
                                    },
                                )
                            } else {
                                OutlinedActionButton(
                                    text = "انتخاب",
                                    onClick = {
                                        onClearKittenFault()
                                        vm.setTtsEngine(TtsEnginePlan.KITTEN_PACKAGE)
                                    },
                                )
                            }
                            if (kittenChosen && kittenBroken) {
                                // The model is on disk but answered silence: saying so is the
                                // difference between «خراب است» and «باید دوباره دانلود کنم».
                                Text(
                                    text = "این صدا نتوانست یک جمله را بسازد و از کار افتاد؛ " +
                                        "تا دانلود دوباره، متن جایگزین صدا می‌شود.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            if (kittenChosen && unsaid.isNotEmpty()) {
                                Text(
                                    text = "در آخرین جمله " + bidiNumber(unsaid.size) +
                                        " کلمه خوانده نشد: " + unsaid.joinToString("، "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        kitten.downloadable && KittenCatalog.isConfigured -> SecondaryButton(
                            text = "دانلود مدل",
                            onClick = onOpenKittenVoice,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        kitten.downloadable -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = extended.onWarning,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "لینک دانلود مدل هنوز تنظیم نشده است.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.onWarning,
                            )
                        }
                        else -> OutlinedActionButton(
                            text = "غیرقابل انتخاب",
                            onClick = {},
                            enabled = false,
                        )
                    }
                }

                SectionHeader("سایر موتورهای نصب‌شده")
                Text(
                    text = "اگر موتور دیگری روی گوشی نصب است، از همین‌جا صدا را به آن برگردان؛ " +
                        "«پیش‌فرض سیستم» همانی است که اندروید خودش استفاده می‌کند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val installedEngines = remember { TtsEngines.installed(context) }
                // Google already has its own row above, so it is not repeated as a chip: one
                // engine, one control. "System default" is a chip only when the device's default
                // is not in this list — otherwise it *is* one of these engines.
                val otherEngines = installedEngines.filter {
                    it.packageName != DeviceCapabilities.GOOGLE_TTS_PACKAGE
                }
                val defaultListed = defaultEngine == DeviceCapabilities.GOOGLE_TTS_PACKAGE ||
                    otherEngines.any { it.packageName == defaultEngine }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    if (!defaultListed) {
                        AppChip(
                            label = "پیش‌فرض سیستم",
                            selected = settings?.ttsEngine == null,
                            onClick = { vm.setTtsEngine(null) },
                        )
                    }
                    otherEngines.forEach { engine ->
                        AppChip(
                            label = engine.label,
                            selected = effectiveEngine == engine.packageName,
                            onClick = {
                                vm.setTtsEngine(TtsEngines.storedChoice(engine.packageName, defaultEngine))
                            },
                        )
                    }
                }
                if (TtsEngines.isMissing(settings?.ttsEngine, installedEngines)) {
                    // Says what happened instead of silently showing another engine as chosen.
                    Text(
                        text = "موتوری که انتخاب کرده بودی دیگر روی این گوشی نیست؛ صدا با موتور " +
                            "پیش‌فرض پخش می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (otherEngines.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = extended.onWarning,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "موتور دیگری روی این گوشی پیدا نشد.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Text(
                        text = "برای نصب موتورهای بیشتر، به بخش تنظیمات دستگاه بروید:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "تنظیمات اندروید ← زبان و ورودی ← خروجی تبدیل متن به گفتار",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(AppSpacing.sm),
                    )
                    OutlinedActionButton(
                        text = "باز کردن تنظیمات سیستم",
                        onClick = { openSystemTtsSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            val reminderHour = settings?.dailyReminderHour ?: AppSettings.DEFAULT_REMINDER_HOUR
            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            Text("یادآوری روزانه مرور", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "هر روز ساعت ${bidiNumber(reminderHour)} یک یادآوری محلی " +
                                    "نشان می‌دهد — بدون اینترنت و سرویس ابری.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AppSwitch(
                            checked = settings?.dailyReminderEnabled ?: false,
                            onCheckedChange = { enable ->
                                when {
                                    !enable -> vm.setDailyReminderEnabled(false)
                                    Build.VERSION.SDK_INT >= 33 &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) != PackageManager.PERMISSION_GRANTED -> {
                                        notificationPermissionLauncher.launch(
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        )
                                    }
                                    else -> vm.setDailyReminderEnabled(true)
                                }
                            },
                        )
                    }
                    // The hour is a setting, not a constant (checklist B-4): a
                    // reminder that arrives when the learner is asleep is a reason
                    // to switch reminders off, which is the one thing it must not do.
                    // Whole rows are the touch target, and the row stays available
                    // with the reminder off, so a time can be picked before enabling.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTargetMin)
                            .clickable { showReminderTimeDialog = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ساعت یادآوری",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${bidiNumber(reminderHour)}:۰۰",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.width(AppSpacing.sm))
                        Text(
                            text = "تغییر",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader("سطح یادگیری")
                    Text(
                        text = "سطح فعلی: ${settings?.level?.name ?: "—"}؛ با تمام‌کردن درس‌های یک سطح، سطح بعدی را انتخاب کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        LearningLevel.entries.forEach { lvl ->
                            // One color per level (design.md §30): the label is
                            // always in the level's own hue; the selected chip
                            // fills with it instead of the generic primary blue.
                            val tint = levelTint(lvl)
                            AppChip(
                                label = lvl.name,
                                selected = settings?.level == lvl,
                                onClick = { vm.setLevel(lvl) },
                                containerColor = tint.container,
                                contentColor = tint.content,
                            )
                        }
                    }
                    SecondaryButton(
                        text = "تعیین مجدد سطح (آزمون)",
                        onClick = onReTakePlacement,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader("داده‌ها")
                    Text(
                        text = "همه داده‌ها فقط روی همین دستگاه ذخیره می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedActionButton(
                        text = "پاک‌سازی پیشرفت و شروع دوباره",
                        onClick = { showResetDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    SectionHeader("درباره و قوانین")
                    InfoRow("درباره برنامه") { infoPage = InfoPage.ABOUT }
                    InfoRow("حریم خصوصی") { infoPage = InfoPage.PRIVACY }
                    InfoRow("شرایط استفاده") { infoPage = InfoPage.TERMS }
                    InfoRow("ارتباط با ناشر") { infoPage = InfoPage.CONTACT }
                }
            }
        }
    }

    val page = infoPage
    if (page != null) {
        // About / privacy / terms are reference pages, not decisions: they belong in
        // a sheet that can be dragged away, where the page underneath is still
        // visible. A dialog pretended the learner had to answer something.
        ModalBottomSheet(
            onDismissRequest = { infoPage = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            // Explicit shape: the Material3 default resolves from the theme's
            // extraLarge, which is a pill here, so the sheet came up a capsule.
            shape = SheetShape,
        ) {
            Text(
                text = page.title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = AppSpacing.lg),
            )
            Box(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            ) {
                InfoPageBody(page, onOpenStorePage = { StorePage.open(context) })
            }
            OutlinedActionButton(
                text = "بستن",
                onClick = { infoPage = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            )
        }
    }

    if (showReminderTimeDialog) {
        val initialHour = state.settings?.dailyReminderHour ?: AppSettings.DEFAULT_REMINDER_HOUR
        // Re-read on every open: the dialog is created fresh, so it always starts
        // from the stored hour rather than a stale remembered one.
        val picker = rememberTimePickerState(initialHour = initialHour, initialMinute = 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showReminderTimeDialog = false },
            shape = DialogShape,
            title = { Text("ساعت یادآوری") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        text = "یادآوری هر روز در این ساعت می‌رسد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TimePicker(state = picker)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReminderTimeDialog = false
                        vm.setDailyReminderHour(picker.hour)
                    },
                ) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderTimeDialog = false }) { Text("انصراف") }
            },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            // Same reason as the sheet above: without this the dialog inherits the
            // pill token and its corners read as a lozenge.
            shape = DialogShape,
            title = { Text("پیشرفت پاک شود؟") },
            text = {
                // The list is what the wipe actually removes: the dialogues became
                // part of it when `ConversationRepository.reset()` landed, and a
                // dialog that names three of the four things deleted is the kind of
                // half-truth a reset cannot afford.
                Text("درس‌ها، گفتگوهای تمرین‌شده، واژه‌های در حال مرور و آمار یادگیری از دستگاه حذف می‌شوند. این عمل قابل بازگشت نیست.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        vm.resetProgress {}
                    },
                ) { Text("پاک کن") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("انصراف") }
            },
        )
    }
}

/** The static information pages reachable from settings (offline, no server). */
private enum class InfoPage(val title: String) {
    ABOUT("درباره برنامه"),
    PRIVACY("حریم خصوصی"),
    TERMS("شرایط استفاده"),
    CONTACT("ارتباط با ناشر"),
}

/**
 * States the learner's access in plain words (active subscription / companion
 * grant / locked) and is always a doorway to the paywall — a locked
 * learner lands here from the paywall, so it must offer the buy path back.
 */
@Composable
private fun SubscriptionCard(
    state: SettingsUiState,
    onOpenPaywall: () -> Unit,
    onDownloadCompanion: () -> Unit,
) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            SectionHeader("اشتراک")
            val subDays =
                (state.subscriptionUntil - System.currentTimeMillis()) / (24 * 60 * 60 * 1000)
            Text(
                text = when {
                    // Free grant from the companion app — never announced as a
                    // purchase, and it lasts only while zaribar stays installed.
                    state.accessReason == org.token.english.core.billing.AccessReason.COMPANION_APP ->
                        "اشتراک رایگان — برنامهٔ «زریبار» روی این دستگاه نصب است؛ تا وقتی نصب بماند نیازی به خرید نیست."

                    else -> when (state.access) {
                        org.token.english.core.billing.AccessLevel.PREMIUM ->
                            if (subDays >= 1) "اشتراک فعال — ${persianMeasure(subDays.toInt(), "روز")} دیگر تمدید می‌شود."
                            else "اشتراک شما فعال است."

                        org.token.english.core.billing.AccessLevel.LOCKED ->
                            "اشتراکی فعال نیست. برای ادامه یادگیری، اشتراک بخرید یا خرید قبلی را بازیابی کنید."
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // A free companion grant needs no action: nothing to buy and nothing to
            // download — the companion is already on the device, so the store link
            // stays hidden.
            when {
                state.accessReason == org.token.english.core.billing.AccessReason.COMPANION_APP -> Unit

                state.access == org.token.english.core.billing.AccessLevel.PREMIUM -> SecondaryButton(
                    text = "مدیریت اشتراک",
                    onClick = onOpenPaywall,
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> PrimaryButton(
                    text = "خرید اشتراک",
                    onClick = onOpenPaywall,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // The screen a learner opens to check their subscription is also where
            // the free route belongs (checklist N-2) — but only while it can be
            // taken: a device that already holds the grant gets no button back.
            if (state.accessKnown && CompanionOffer.isOffered(
                    state.companionStatus,
                    state.access,
                    state.accessReason,
                    storeLinkAllowed = org.token.english.BuildConfig.EXTERNAL_COMPANION_OFFER,
                )
            ) {
                // Installed-but-untrusted (N-3): the learner needs an update, not an install.
                val untrusted = state.companionStatus == CompanionStatus.UNTRUSTED
                Text(
                    text = if (untrusted) {
                        "«زریبار» روی این دستگاه نصب است اما نسخه‌اش تأییدنشده است؛ آن را " +
                            "از کافه بازار به‌روزرسانی کنید تا رایگان فعال شود."
                    } else {
                        "راه رایگان: با نصب «زریبار» از کافه بازار، همهٔ درس‌ها روی این " +
                            "دستگاه رایگان می‌شود."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecondaryButton(
                    text = if (untrusted) {
                        "به‌روزرسانی زریبار از کافه بازار"
                    } else {
                        "دریافت زریبار از کافه بازار"
                    },
                    onClick = onDownloadCompanion,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** What an engine's status pill says: it can speak, it is a download, or it is refused here. */
private enum class EngineTone { READY, WARNING, INACTIVE }

/**
 * One engine of the plan as its own card: name, status pill, one sentence of detail, and the one
 * action the verdict allows. A selected engine gets the primary border so the choice is visible
 * without reading the pill; the pill carries a word as well as its color.
 */
@Composable
private fun EngineCard(
    name: String,
    status: String,
    tone: EngineTone,
    detail: String,
    selected: Boolean,
    action: @Composable () -> Unit,
) {
    val extended = LocalAppExtendedColors.current
    val (pillBg, pillFg) = when (tone) {
        EngineTone.READY -> extended.successContainer to extended.onSuccess
        EngineTone.WARNING -> extended.warningContainer to extended.onWarning
        EngineTone.INACTIVE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    AppCard(
        borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        borderWidth = if (selected) 2.dp else 1.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnglishText(text = name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = pillFg,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(pillBg)
                        .padding(horizontal = AppSpacing.compact, vertical = AppSpacing.xs),
                )
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            action()
        }
    }
}

/** The filled pill a chosen engine shows instead of the outlined «انتخاب» button. */
@Composable
private fun SelectedEngineButton(onClick: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetMin)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(AppSpacing.xs))
        Text(
            text = "انتخاب‌شده",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/**
 * Opens Android's own text-to-speech settings, where engines are installed and voices picked.
 * No permission is needed and nothing is sent anywhere; falls back to the main settings page.
 */
private fun openSystemTtsSettings(context: Context) {
    val tts = Intent("com.android.settings.TTS_SETTINGS")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(tts) }.isSuccess) return // runCatching-ok: not a suspend call (B-9)
    runCatching { // runCatching-ok: not a suspend call (B-9)
        context.startActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** The words a blocker is shown with — the same reason the plan refused the engine, nothing more. */
private fun blockerText(blocker: TtsBlocker): String = when (blocker) {
    TtsBlocker.ANDROID_TOO_OLD -> "اندروید این گوشی قدیمی‌تر از نسخهٔ لازم است"
    TtsBlocker.ARM64_REQUIRED -> "پردازندهٔ ۶۴بیتی (arm64-v8a) لازم است"
    TtsBlocker.ENGINE_NOT_INSTALLED -> "موتور Google TTS روی این گوشی نصب نیست"
    TtsBlocker.ENGINE_DISABLED -> "موتور Google TTS روی این گوشی خاموش است"
    TtsBlocker.ARM_V82_REQUIRED -> "پردازنده از ARMv8.2 پشتیبانی نمی‌کند"
    TtsBlocker.RAM_TOO_LOW -> "حافظهٔ رم کمتر از ۲ گیگابایت است"
}

@Composable
private fun InfoRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetMin)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Icon(
            // ArrowForward auto-mirrors in RTL → points left (‹), the Persian
            // "go deeper" direction; the old KeyboardArrowLeft mirrored
            // to › and read as reversed (user report, Oct 2026).
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoPageBody(page: InfoPage, onOpenStorePage: () -> Unit) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        when (page) {
            InfoPage.ABOUT -> {
                // Wordmark first: the dialog title stays Persian, the brand is the
                // one Latin line and gets EnglishText's LTR re-assertion (AGENTS §6).
                EnglishText(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "برنامهٔ یادگیری انگلیسی برای فارسی‌زبانان: از سطح مبتدی تا پیشرفته، با درس روزانه و مرور فاصله‌دار.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "محتوای هر شش سطح CEFR — از A1 تا C2 — همراه برنامه نصب می‌شود: درس‌ها، واژگان، تمرین‌ها و آزمون تعیین سطح.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "نیازی به حساب کاربری نیست. پیشرفت، واژه‌های در حال مرور و آمار فقط روی همین دستگاه ذخیره می‌شوند و درس‌ها، واژگان و مرور فاصله‌دار بدون اینترنت هم کار می‌کنند.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "نسخه ${BuildConfig.VERSION_NAME} — ${BuildConfig.STORE_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "قابلیت‌های زیر به اتصال یا سرویس ابری نیاز دارند و فعلاً غیرفعال‌اند:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(
                    "همگام‌سازی و پشتیبان‌گیری ابری",
                    "دریافت بسته‌های محتوای جدید",
                ).forEach { feature ->
                    Text(
                        text = "• $feature",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Conversation practice used to be listed as suspended here, long
                // after it shipped on-device: the page contradicted the app.
                Text(
                    text = "تمرین مکالمه روی خود دستگاه و بدون اینترنت کار می‌کند؛ ارزیابی آن تطبیق متنِ شنیده‌شده با پاسخ درس است، نه نمرهٔ تلفظ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "برای گزارش خطا، پیشنهاد یا پیگیری نسخه‌های بعدی، از صفحهٔ برنامه در ${BuildConfig.STORE_NAME} استفاده کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            InfoPage.PRIVACY -> {
                Text(
                    text = "همه داده‌های یادگیری (پیشرفت، واژگان در حال مرور و آمار) فقط روی همین دستگاه ذخیره می‌شوند.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "برنامه حساب کاربری، تحلیل رفتار و ردیابی ندارد و هیچ اطلاعات یادگیری به سرور فرستاده نمی‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "میکروفون فقط در تمرین گفتاری و گفتگو، با اجازهٔ خودتان، به کار می‌رود؛ صدا روی همان دستگاه شنیده و سنجیده می‌شود، نمونه‌اش فقط تا پایان همان تمرین در حافظهٔ موقت می‌ماند و جایی فرستاده نمی‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "پرداخت اشتراک از طریق فروشگاه ${BuildConfig.STORE_NAME} انجام می‌شود؛ اطلاعات پرداخت هرگز در اختیار برنامه نیست.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "برای حذف کامل دادهٔ یادگیری، از گزینهٔ «پاک‌سازی پیشرفت و شروع دوباره» در همین صفحه استفاده کنید؛ نمونهٔ صدایی که نسخه‌های قدیمی‌تر ضبط می‌کردند و گفتگوهای انجام‌شده هم با همان گزینه پاک می‌شوند.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            InfoPage.TERMS -> {
                Text(
                    text = "این برنامه برای تمرین شخصی زبان انگلیسی ارائه شده است؛ محتوای آموزشی آن در اختیار شماست و بازنشر یا فروش آن مجاز نیست.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "دسترسی به محتوا با اشتراک فعال می‌شود. خرید، تمدید و لغو اشتراک از طریق فروشگاه ${BuildConfig.STORE_NAME} انجام می‌شود و بازپرداخت تابع قوانین همان فروشگاه است.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "محتوای آموزشی بدون تضمین نتیجه ارائه می‌شود و ممکن است در نسخه‌های بعدی بهبود یابد.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "برنامه بدون اینترنت هم کار می‌کند؛ بخش‌های نیازمند سرویس ابری در «درباره برنامه» فهرست شده‌اند.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            InfoPage.CONTACT -> {
                Text(
                    text = "ارتباط با ناشر از طریق صفحهٔ برنامه در فروشگاه ${BuildConfig.STORE_NAME} انجام می‌شود: در همان صفحه می‌توانید امتیاز بدهید، نظر بنویسید و خطا یا پیشنهاد خود را گزارش کنید.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "برنامه صندوق پستی و حساب کاربری ندارد، پس پیام‌های شما از همان صفحهٔ فروشگاه خوانده می‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedActionButton(
                    text = "صفحهٔ برنامه در ${BuildConfig.STORE_NAME}",
                    onClick = onOpenStorePage,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
