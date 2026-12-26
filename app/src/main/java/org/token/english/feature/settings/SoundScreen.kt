package org.token.english.feature.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.token.english.core.audio.DeviceCapabilities
import org.token.english.core.audio.TtsBlocker
import org.token.english.core.audio.TtsEngineKind
import org.token.english.core.audio.TtsEnginePlan
import org.token.english.core.audio.TtsEngines
import org.token.english.core.audio.kitten.KittenCatalog
import org.token.english.core.common.bidiNumber
import org.token.english.core.common.persianMeasure
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.LocalAppExtendedColors
import org.token.english.core.designsystem.TouchTargetMin
import org.token.english.core.designsystem.component.AppCard
import org.token.english.core.designsystem.component.AppChip
import org.token.english.core.designsystem.component.AppEmptyState
import org.token.english.core.designsystem.component.AppSwitch
import org.token.english.core.designsystem.component.EnglishText
import org.token.english.core.designsystem.component.InfoBanner
import org.token.english.core.designsystem.component.OutlinedActionButton
import org.token.english.core.designsystem.component.SecondaryButton
import org.token.english.core.designsystem.component.SectionHeader
import org.token.english.di.settingsViewModelFactory
import org.token.english.domain.model.SpeechPace

/**
 * Sound and speech: the pronunciation switch, the speaking pace and which engine speaks.
 *
 * It was the middle of Settings — three screens of engine rows between «هدف روزانه» and the
 * reminder, which made the page long and put advanced engine management next to the two
 * settings a beginner changes (design audit, item 7). The page owns the same state holder as
 * Settings (`SettingsViewModel`); nothing about how a choice is saved moved.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SoundScreen(
    onBack: () -> Unit,
    /** Opens the Kitten voice's download screen (the model is served by the datacenter). */
    onOpenKittenVoice: () -> Unit = {},
    /**
     * Whether a verified Kitten model is on disk and readable.
     *
     * A function rather than a value: the screen is re-entered after a download, and a value
     * captured when the graph was first built would still say "not installed" after a fetch.
     */
    kittenInstalled: () -> Boolean = { false },
    /** The words the downloaded voice could not pronounce in the last sentence. */
    kittenUnsaid: StateFlow<List<String>>? = null,
    /** True once the downloaded voice was chosen and produced no sound. */
    kittenFault: StateFlow<Boolean>? = null,
    /** Choosing the voice again is a reason to try it once more. */
    onClearKittenFault: () -> Unit = {},
    vm: SettingsViewModel = viewModel(factory = settingsViewModelFactory()),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("صدا و گفتار", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                },
            )
        },
    ) { padding ->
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

