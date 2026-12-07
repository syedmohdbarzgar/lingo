package org.token.english.core.audio

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.speech.tts.TextToSpeech

/**
 * A text-to-speech engine installed on this device — the "model" a learner can pick from Settings.
 *
 * Android's TTS is a **service**, not a library: a phone can carry Google's engine, a vendor's own,
 * and one or two the learner installed for a language the others cannot speak. Which one binds is a
 * system-wide choice the app can override per `TextToSpeech` instance, which is exactly what
 * [TextToSpeech]'s three-argument constructor is for — and what this type names.
 */
data class TtsEngine(
    val packageName: String,
    /** What the engine calls itself to the learner (its service label). */
    val label: String,
)

/**
 * The engines present on this device, and the rule for which one is selected.
 *
 * Two rules, both deliberate:
 *  - **`null` means the system default**, not "the first engine in the list". A device's default is
 *    set by the learner in Android's own settings, can follow the system language, and changes when a
 *    new engine is installed; hard-coding the default's package at install time would freeze a choice
 *    the learner never made here.
 *  - **A stored engine that is no longer installed falls back to `null`**, not to a crash and not to a
 *    silent second best. Uninstalling an engine is a normal thing to do; the app must keep speaking
 *    with whatever the device offers, and `TextToSpeech(context, listener, missingPackage)` would
 *    simply fail to bind and leave the learner with silent exercises.
 *
 * Nothing here writes learner data or unlocks anything; it is one `queryIntentServices` and two pure
 * branches, and the branches are what `TtsEngineSelectionTest` pins.
 */
object TtsEngines {

    /** Every engine this device exposes, best-effort labelled, de-duplicated and ordered by name. */
    fun installed(context: Context): List<TtsEngine> {
        val manager = context.packageManager
        val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
        return resolve(manager, intent)
            .mapNotNull { info -> info.serviceInfo?.let { service -> engineOf(manager, service.packageName, service) } }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * The engine a stored package name means now.
     *
     * @return the installed engine, or null for "the system default" — which is also what a stale
     *   stored name degrades to.
     */
    fun selection(stored: String?, installed: List<TtsEngine>): TtsEngine? =
        stored?.let { name -> installed.firstOrNull { it.packageName == name } }

    /**
     * True when the learner picked an engine that is no longer on the device.
     *
     * The downloaded voice is not a package, so it is never "missing" by this rule: a model that was
     * deleted is reported by the voice's own availability (`isEnglishAvailable == false`), and warning
     * the learner that an "engine is not installed" would send them to the Play Store for a file.
     */
    fun isMissing(stored: String?, installed: List<TtsEngine>): Boolean =
        !stored.isNullOrBlank() &&
            stored != TtsEnginePlan.KITTEN_PACKAGE &&
            selection(stored, installed) == null

    /**
     * The engine that actually speaks: the stored choice, or the device's own default.
     *
     * An empty record and a record naming the default are the **same choice**, and a screen that
     * compared only the record would show the default chip and the default engine's chip as two
     * different unselected things — or as two selected ones after a tap stored the package name.
     */
    fun effective(stored: String?, deviceDefault: String?): String? = stored ?: deviceDefault

    /**
     * What to store when the learner taps [tapped].
     *
     * Tapping the device's own default stores nothing: the record means "whatever the phone uses",
     * so writing the package name down would make the choice survive a change the learner makes in
     * Android's settings, and would give one choice two spellings on disk.
     */
    fun storedChoice(tapped: String?, deviceDefault: String?): String? = tapped?.takeIf { it != deviceDefault }

    private fun engineOf(
        manager: PackageManager,
        packageName: String,
        service: android.content.pm.ServiceInfo,
    ): TtsEngine {
        // A label read is allowed to fail (an uninstalling package, a broken engine); the package
        // name is still a usable name, and losing the whole list over one label would be worse.
        val label = try {
            service.loadLabel(manager)?.toString()?.takeIf { it.isNotBlank() }
        } catch (broken: Exception) {
            null
        } ?: packageName
        return TtsEngine(packageName = packageName, label = label)
    }

    @Suppress("DEPRECATION")
    private fun resolve(manager: PackageManager, intent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            manager.queryIntentServices(intent, 0)
        }
}
