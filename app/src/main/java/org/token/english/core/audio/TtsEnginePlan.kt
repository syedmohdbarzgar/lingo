package org.token.english.core.audio

/**
 * The three speech engines the app knows how to talk about.
 *
 * They are not alternatives in the same sense: [GOOGLE] is a service the phone already ships and the
 * app only binds, while [PHONON] and [KITTEN] are model files downloaded after the phone proves it
 * can run them (`TtsEnginePlan`), and neither has an inference engine in the app yet — which is a
 * fact the Settings card states rather than hides.
 */
enum class TtsEngineKind {
    GOOGLE,
    PHONON,
    KITTEN,
}

/** What can be done with an engine on **this** device, decided before the learner is offered it. */
enum class TtsAvailability {
    /** The device can speak through it now. */
    READY,

    /** The device can run it; the model still has to be downloaded. */
    DOWNLOADABLE,

    /** The device cannot run it, so no download is offered. */
    INCOMPATIBLE,
}

/** Why an engine is not [TtsAvailability.READY]; the screen turns each into a sentence. */
enum class TtsBlocker {
    ANDROID_TOO_OLD,
    ARM64_REQUIRED,
    ENGINE_NOT_INSTALLED,
    ENGINE_DISABLED,
    ARM_V82_REQUIRED,
    RAM_TOO_LOW,
}

/**
 * What the phone is, as far as speech engines care.
 *
 * A plain value, not a probe: `DeviceCapabilities` fills it on Android and the tests fill it by hand,
 * so the compatibility rules can be read and pinned without a device. Every field is a fact,
 * not a decision, so two runs on one phone cannot disagree.
 */
data class DeviceFacts(
    val sdkInt: Int,
    val abis: List<String>,
    val ramMb: Int,
    /** ARMv8.2 support, detected from the CPU feature flags (`asimdrdm`). Best-effort: false = unknown. */
    val armV82: Boolean,
    val googleTtsInstalled: Boolean,
    val googleTtsEnabled: Boolean,
) {
    /** 64-bit ARM: what the system Google TTS engine is built for. */
    val isArm64: Boolean get() = abis.any { it.equals("arm64-v8a", ignoreCase = true) }

    companion object {
        /** Google's engine ships from Android 8.0 on. */
        const val MIN_SDK_GOOGLE = 26

        /** Kitten's small models are meant for LiteRT on Android 12+. */
        const val MIN_SDK_KITTEN = 31

        /** Phonon's streaming model needs room to hold its weights and its audio buffers. */
        const val MIN_RAM_MB_PHONON = 2048
    }
}

/** One engine's verdict on one device. */
data class TtsEngineOption(
    val kind: TtsEngineKind,
    val availability: TtsAvailability,
    /** Empty when [availability] is not [TtsAvailability.INCOMPATIBLE]. */
    val blockers: List<TtsBlocker>,
    val recommended: Boolean,
) {
    /** Tapping the engine changes the app's voice only when it can actually speak. */
    val selectable: Boolean get() = availability == TtsAvailability.READY

    /** The device can run it, so a download may be offered — never before that. */
    val downloadable: Boolean get() = availability == TtsAvailability.DOWNLOADABLE

    /**
     * The app can **speak** through it today.
     *
     * Downloading a verified model and playing sound with it are different promises: no inference
     * engine ships for Phonon or Kitten yet, so a downloaded model is a file nothing reads. The screen
     * asks this — never [downloadable] — before it draws anything that looks like a choice, because a
     * learner who tapped "download" would otherwise believe the voice had changed.
     */
    val playable: Boolean get() = availability == TtsAvailability.READY
}

/**
 * The hardware check the learner's three choices are built from — the order the app decides in:
 *
 *  1. **Google TTS** if the phone is Android 8.0+, 64-bit ARM and the engine is installed **and**
 *     enabled. It costs the APK nothing and is the voice the phone already uses.
 *  2. Otherwise **Phonon TTS** if the CPU is ARMv8.2 (roughly 2019 and later) and the phone has 2 GB
 *     of RAM: a ~50 MB streaming model, better sound, no APK cost (it is downloaded).
 *  3. Otherwise **Kitten TTS** for what is left over — its Pico/Nano models are 4–20 MB, run on the
 *     CPU, and need Android 12+ because that is where LiteRT is supported.
 *
 * Nothing here downloads anything or knows about this phone: it maps facts to a verdict so the
 * screen can be honest *before* offering a model, which is the point the request makes ("the app
 * must check the hardware first, then offer"). The rules are pinned by `TtsEnginePlanTest`.
 */
data class TtsEnginePlan(
    val facts: DeviceFacts,
    val options: List<TtsEngineOption>,
) {
    val recommended: TtsEngineOption? get() = options.firstOrNull { it.recommended }

    /**
     * True when something on this phone can speak right now.
     *
     * The case this answers is a Huawei with no Google engine and a voice that was never downloaded:
     * every row is refused, each with its own reason, and the screen used to leave the learner to add
     * those reasons up themselves. One flag, one sentence.
     */
    val speaksToday: Boolean get() = options.any { it.playable }

    /**
     * True when a download would give this phone a voice.
     *
     * Only Kitten counts: its runtime ships in the app, so a verified model is a voice. Phonon is
     * downloadable and still silent (no inference engine for it), and counting it here would promise a
     * path that ends in the same silence.
     */
    val speaksAfterDownload: Boolean
        get() = option(TtsEngineKind.KITTEN).let { it.playable || it.downloadable }

    /** Nothing speaks now and nothing a download could add: the phone has no voice at all. */
    val hasNoPath: Boolean get() = !speaksAfterDownload

    fun option(kind: TtsEngineKind): TtsEngineOption = options.first { it.kind == kind }

    companion object {
        /**
         * The stored value that names the **downloaded** voice.
         *
         * Not a package name, and stored in the same field as one: the learner's choice is one choice,
         * and a second record would let the two disagree. Anything that reads the record compares it
         * to this constant before treating it as a TTS service.
         */
        const val KITTEN_PACKAGE = "org.token.english.kitten"

        /**
         * @param kittenInstalled whether a verified Kitten model is on disk **and** readable. Without
         *   it the engine is a download, not a voice — the difference a learner could not see before
         *   the row was gated.
         */
        fun of(facts: DeviceFacts, kittenInstalled: Boolean = false): TtsEnginePlan {
            val googleBlockers = buildList {
                if (facts.sdkInt < DeviceFacts.MIN_SDK_GOOGLE) add(TtsBlocker.ANDROID_TOO_OLD)
                if (!facts.isArm64) add(TtsBlocker.ARM64_REQUIRED)
                if (!facts.googleTtsInstalled) add(TtsBlocker.ENGINE_NOT_INSTALLED)
                else if (!facts.googleTtsEnabled) add(TtsBlocker.ENGINE_DISABLED)
            }
            val phononBlockers = buildList {
                if (!facts.armV82) add(TtsBlocker.ARM_V82_REQUIRED)
                if (facts.ramMb < DeviceFacts.MIN_RAM_MB_PHONON) add(TtsBlocker.RAM_TOO_LOW)
            }
            val kittenBlockers = buildList {
                if (facts.sdkInt < DeviceFacts.MIN_SDK_KITTEN) add(TtsBlocker.ANDROID_TOO_OLD)
            }

            fun verdict(kind: TtsEngineKind, blockers: List<TtsBlocker>): TtsAvailability = when {
                blockers.isNotEmpty() -> TtsAvailability.INCOMPATIBLE
                // Google is a service the phone already runs. Kitten is a file, so it is a voice only
                // once that file is on disk and readable; until then it is a download.
                kind == TtsEngineKind.GOOGLE -> TtsAvailability.READY
                kind == TtsEngineKind.KITTEN && kittenInstalled -> TtsAvailability.READY
                else -> TtsAvailability.DOWNLOADABLE
            }

            val verdicts = listOf(
                TtsEngineKind.GOOGLE to verdict(TtsEngineKind.GOOGLE, googleBlockers),
                TtsEngineKind.PHONON to verdict(TtsEngineKind.PHONON, phononBlockers),
                TtsEngineKind.KITTEN to verdict(TtsEngineKind.KITTEN, kittenBlockers),
            )
            // One recommendation, in the order the request gives: the engine that is already there,
            // then the better downloaded model, then the small one.
            val recommended = verdicts.firstOrNull { it.second == TtsAvailability.READY }?.first
                ?: verdicts.firstOrNull { it.second == TtsAvailability.DOWNLOADABLE }?.first

            val blockersOf = mapOf(
                TtsEngineKind.GOOGLE to googleBlockers,
                TtsEngineKind.PHONON to phononBlockers,
                TtsEngineKind.KITTEN to kittenBlockers,
            )
            return TtsEnginePlan(
                facts = facts,
                options = verdicts.map { (kind, availability) ->
                    TtsEngineOption(
                        kind = kind,
                        availability = availability,
                        blockers = blockersOf.getValue(kind),
                        recommended = kind == recommended,
                    )
                },
            )
        }
    }
}
