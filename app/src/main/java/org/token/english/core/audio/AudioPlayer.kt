package org.token.english.core.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Audio abstraction (technical spec §35): UI never talks to a player implementation.
 *
 * The offline MVP speaks English through the on-device Android TTS engine, so
 * listening exercises work with no network and no bundled audio files.
 * A file-based player (bundled mp3s) or cloud TTS can replace this later
 * without touching any screen.
 *
 * Availability and failure contract (checklist B-3):
 *  - [isEnglishAvailable] is `null` while the engine connects, then flips to
 *    `true` (ready) or `false` (no engine / no English voice). When `false` the
 *    UI must fall back to text instead of pretending to play.
 *  - Every [speak] call finishes with [onDone] exactly once — success, failure
 *    or unavailable — so screen state (isPlaying) can never get stuck.
 *    [onError] fires in addition to [onDone] when no sound was produced.
 */
interface AudioPlayer {
    val isSpeaking: Boolean

    /** null = engine still connecting, true = English voice ready, false = unavailable. */
    val isEnglishAvailable: StateFlow<Boolean?>

    fun speak(text: String, onDone: (() -> Unit)? = null, onError: (() -> Unit)? = null)

    /**
     * The pace this player speaks at ([org.token.english.domain.model.SpeechPace]).
     *
     * It is a player property rather than a `speak` argument because the learner's
     * choice is app-wide: every English utterance is learning material, and passing a
     * rate per call would let one screen speak at a speed the setting does not say.
     * Applying it must reach the **next** utterance, not the next launch.
     */
    fun setSpeechRate(rate: Float)

    /**
     * Switches the engine that speaks ([org.token.english.core.audio.TtsEngines]).
     *
     * `null` asks for the device's own default. The player is not re-created for this: it is handed
     * around (screens and view models hold it), so a new instance would leave every holder speaking
     * through the old engine. The implementation rebuilds its engine instead, which also re-answers
     * "is there an English voice here" — a vendor engine may not have one, and the UI's transcript
     * fallback depends on that answer.
     *
     * Whatever was being said ends without being reported as a failure: the learner asked for a
     * different engine, so the sentence they were hearing is no longer the one they chose.
     */
    fun setEngine(enginePackage: String?)

    /**
     * Re-checks whether an English voice exists now.
     *
     * A voice the learner installed in the device's own settings while the app was in the
     * background is invisible to an engine object that already answered `false`: that answer is
     * terminal for the life of the process, so a learner who followed the card's
     * «نصب داده‌های صدا» came back to the same card still stuck in transcript mode until the app
     * was killed. Screens ask for this when they are resumed at the foreground.
     */
    fun refreshAvailability()

    fun stop()
    fun release()
}

class TtsAudioPlayer(
    context: Context,
    /** The pace the learner had stored when this player was created. */
    initialSpeechRate: Float = LEARNER_SPEECH_RATE,
    /** The engine the learner had stored when this player was created; null = device default. */
    initialEnginePackage: String? = null,
    /**
     * The downloaded voice, when the learner picked it ([TtsEngineKind.KITTEN]).
     *
     * A provider rather than an instance: the model may not be on disk yet when the player is built,
     * and the container is the only place that knows whether it is. It is asked again on every engine
     * switch, so downloading a model into a running app is enough — no restart.
     */
    private val localVoiceProvider: () -> LocalVoice? = { null },
    /**
     * Told what a downloaded voice could not say in each sentence.
     *
     * The player does not decide what to do with it — a screen does — but it is the only object both
     * the voice and the container hold, so it carries the report across.
     */
    private val onSkippedWords: (List<String>) -> Unit = {},
    /**
     * Told when the downloaded voice was chosen, claimed to be ready, and then produced no sound.
     *
     * A screen has to say something: the row in Settings still reads «آماده» because the files are on
     * disk, so only the runtime knows the model is not speaking.
     */
    private val onVoiceFault: () -> Unit = {},
) : AudioPlayer {

    /** Held so a rebuilt engine can be created after the first one was shut down. */
    private val appContext = context.applicationContext

    private var tts: TextToSpeech? = null
    private var ready = false

    /** The learner's pace; applied to the engine on every utterance (see [setSpeechRate]). */
    @Volatile
    private var speechRate: Float = initialSpeechRate
    private var pending: String? = null
    private var listener: (() -> Unit)? = null
    private var errorListener: (() -> Unit)? = null

    /**
     * Which engine is current.
     *
     * [refreshAvailability] replaces the engine, and both the old bind's init callback and its
     * utterance listener can still fire afterwards — on a slow OEM engine the callback is the whole
     * point of the rebuild, so it arrives *late*. Without this, a replaced engine answering "no
     * English voice" would put the learner back in the transcript fallback they just fixed, and its
     * `onDone` would end a request the new engine had already started. Every callback checks the
     * generation it was created for and drops itself if it no longer matches.
     */
    @Volatile
    private var engineGeneration = 0

    /** The engine to bind; null lets the platform pick the learner's device default. */
    @Volatile
    private var enginePackage: String? = initialEnginePackage

    /** The downloaded voice when [enginePackage] names it; null while a TTS service speaks. */
    @Volatile
    private var localVoice: LocalVoice? = null

    private val _isEnglishAvailable = MutableStateFlow<Boolean?>(null)
    override val isEnglishAvailable: StateFlow<Boolean?> = _isEnglishAvailable.asStateFlow()

    override var isSpeaking: Boolean = false
        private set

    init {
        createEngine()
    }

    /**
     * Rebuilds the engine and re-asks whether an English voice exists.
     *
     * Rebuilding, not `setLanguage` on the live object: an engine that already answered "no voice"
     * keeps its stale voice list, and several OEM engines only rescan their voices after a fresh
     * bind. While it reconnects the answer is `null` (unknown), which is what gives a card that was
     * forced into its transcript fallback its play button back.
     */
    override fun refreshAvailability() {
        tts?.shutdown()
        tts = null
        ready = false
        pending = null
        _isEnglishAvailable.value = null
        createEngine()
    }

    /**
     * Switches the engine and re-asks whether it has an English voice.
     *
     * See [AudioPlayer.setEngine] for why this rebuilds instead of replacing the player.
     */
    override fun setEngine(enginePackage: String?) {
        if (this.enginePackage == enginePackage) return
        this.enginePackage = enginePackage
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
        pending = null
        // Ends the sentence in flight without calling it a failure: the learner changed the voice.
        finishRequest(failed = false)
        _isEnglishAvailable.value = null
        createEngine()
    }

    private fun createEngine() {
        if (enginePackage == TtsEnginePlan.KITTEN_PACKAGE) {
            bindLocalVoice()
            return
        }
        // A TTS service speaks from here on; a downloaded voice that was speaking is silenced.
        localVoice?.stop()
        localVoice = null
        val generation = ++engineGeneration
        tts = TextToSpeech(appContext, { status ->
            // A stale bind answering (or failing) after a rebuild says nothing about this engine.
            if (generation != engineGeneration) return@TextToSpeech
            val engine = tts
            if (status == TextToSpeech.SUCCESS && engine != null) {
                // The learner's pace, not the engine default (1.0 = native speed).
                // Native speed is a *native listener's* speed: on a fresh A1 ear the
                // words run together and the sentence is gone before it is parsed —
                // reported on a real device as «TTS پخش می‌شود ولی نمی‌فهمم». The app
                // therefore ships at 0.75 and lets the learner move it ([SpeechPace]);
                // below ~0.6 most engines slur, which is why the slowest step is there.
                engine.setSpeechRate(speechRate)
                // B-3: the locale result was ignored before — a device without an
                // English voice silently "played" nothing and the UI hung on
                // "در حال پخش…". Check it and report availability instead.
                val langResult = engine.setLanguage(Locale.US)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    markUnavailable()
                } else {
                    _isEnglishAvailable.value = true
                    ready = true
                    pending?.let { speakNow(it) }
                    pending = null
                }
            } else {
                markUnavailable()
            }
        }, enginePackage)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (generation != engineGeneration) return
                isSpeaking = true
            }

            override fun onDone(utteranceId: String?) {
                // A replaced engine finishing its last line must not end the new engine's request.
                if (generation != engineGeneration) return
                finishRequest(failed = false)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (generation != engineGeneration) return
                finishRequest(failed = true)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (generation != engineGeneration) return
                finishRequest(failed = true)
            }
        })
    }

    override fun speak(text: String, onDone: (() -> Unit)?, onError: (() -> Unit)?) {
        if (_isEnglishAvailable.value == false) {
            // No English voice: end the request immediately so callers unstick,
            // and let the UI know no sound was produced.
            onDone?.invoke()
            onError?.invoke()
            return
        }
        listener = onDone
        errorListener = onError
        if (ready) {
            speakNow(text)
        } else {
            pending = text
        }
    }

    /**
     * Binds the downloaded voice instead of a TTS service.
     *
     * The same availability contract applies: no model on disk answers the same question a missing
     * English voice does, so the UI shows the transcript rather than a play button that does nothing.
     */
    private fun bindLocalVoice() {
        val generation = ++engineGeneration
        tts?.shutdown()
        tts = null
        ready = false
        localVoice?.stop()
        val voice = localVoiceProvider()
        if (generation != engineGeneration) return
        if (voice != null && voice.isReady) {
            localVoice = voice
            _isEnglishAvailable.value = true
            ready = true
            pending?.let { speakNow(it) }
            pending = null
        } else {
            localVoice = null
            markUnavailable()
        }
    }

    private fun speakNow(text: String) {
        localVoice?.let { voice ->
            isSpeaking = true
            voice.speak(
                text = text,
                rate = speechRate,
                onDone = { finishRequest(failed = false) },
                onError = { finishRequest(failed = true) },
                onSkipped = onSkippedWords,
                // The voice produced nothing: this sentence and the engine both end here.
                onUnavailable = { localVoiceProducedNothing() },
            )
            return
        }
        // Re-applied per utterance: the setting can change between two sentences, and
        // the engine ignores a rate set before it connected.
        tts?.setSpeechRate(speechRate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "utterance-${System.currentTimeMillis()}")
            ?: finishRequest(failed = true)
    }

    override fun setSpeechRate(rate: Float) {
        speechRate = rate
        // Live engine: the change is heard on the next sentence, not after a restart.
        tts?.setSpeechRate(rate)
    }

    /**
     * The chosen voice could not speak a sentence it was asked for.
     *
     * The model passed `isReady` — the graph, the dictionary and the voices are all on disk — so the
     * files being present is no longer evidence that the voice works. What a learner experienced
     * until this existed was **silence**: `onDone` + `onError` were reported and the screen kept
     * showing a play button, because `isEnglishAvailable` still said `true`. Silence is
     * indistinguishable from a broken app, so the session stops offering this voice: it is released,
     * availability drops to `false` (every screen already answers that with the transcript and the
     * engine card), and the container is told so Settings can say the model needs downloading again
     * instead of claiming «آماده».
     */
    private fun localVoiceProducedNothing() {
        localVoice?.release()
        localVoice = null
        ready = false
        _isEnglishAvailable.value = false
        finishRequest(failed = true)
        onVoiceFault()
    }

    /** Engine died between init and speak — treat as a failed request. */
    private fun markUnavailable() {
        _isEnglishAvailable.value = false
        ready = false
        pending = null
        finishRequest(failed = true)
    }

    /** Ends the current request: onDone always, onError additionally on failure. */
    private fun finishRequest(failed: Boolean) {
        isSpeaking = false
        val done = listener
        val error = errorListener
        listener = null
        errorListener = null
        done?.invoke()
        if (failed) error?.invoke()
    }

    override fun stop() {
        listener = null
        errorListener = null
        pending = null
        isSpeaking = false
        localVoice?.stop()
        tts?.stop()
    }

    override fun release() {
        localVoice?.release()
        localVoice = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
        pending = null
        listener = null
        errorListener = null
        _isEnglishAvailable.value = false
    }

    private companion object {
        /**
         * 1.0 is native speed; 0.75 is the rate the app shipped at, and the value a
         * player built before any setting was read starts from. The learner's stored
         * pace overrides it ([setSpeechRate]).
         */
        const val LEARNER_SPEECH_RATE = 0.75f
    }
}
