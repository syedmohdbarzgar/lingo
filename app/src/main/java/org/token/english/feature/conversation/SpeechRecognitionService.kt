package org.token.english.feature.conversation

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.token.english.R
import org.token.english.core.audio.CaptureTeardown
import org.token.english.core.audio.SpeechBus
import org.token.english.core.audio.SpeechError
import org.token.english.core.audio.SpeechState
import org.token.english.core.audio.TakeRecorder
import org.token.english.core.audio.TakeWindow
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Owns the microphone and the on-device recogniser while conversation practice is
 * running, so a screen-off take is not cut short (the learner says a whole
 * sentence with the phone against their ear).
 *
 * Design notes:
 *  - **One capture thread.** AudioRecord + Vosk are blocking native calls; a
 *    dedicated thread with a plain loop beats a coroutine per read: no dispatch
 *    overhead in the hot path, and the thread is interruptible in one place.
 *  - **`microphone` foreground type is passed to [ServiceCompat.startForeground]**
 *    *and* declared in the manifest — API 34+ needs both, and drops the type
 *    silently if only one is present.
 *  - The service never scores. It publishes text; the domain engine decides what
 *    it means. Keeping grading out of a Service is what makes it unit-testable.
 */
class SpeechRecognitionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var captureThread: Thread? = null

    /**
     * The service is in `onDestroy`. It must not serve a queued START after that, and it owns the
     * model's last session — ended by whoever leaves the recogniser last (see [onDestroy] and
     * [finishCapture]).
     */
    @Volatile
    private var destroying = false

    /** The take's own audio, written while it is recognised (see [TakeRecorder]). */
    @Volatile
    private var takeRecorder: TakeRecorder? = null

    @Volatile
    private var keepRecording = false

    /**
     * Identifies the take the service is allowed to open the mic for; 0 means none.
     *
     * Both a START and a STOP can be in flight at once — the screen calls
     * [start] again for «تلاش دوباره» while the first take is still copying the
     * model — and the plain `keepRecording` boolean could not tell them apart: a
     * STOP during the load set it false, then the older START set it true again
     * and the mic opened after the service had already been told to stop. Each
     * START takes a number and a STOP invalidates it, so a take that was abandoned
     * while loading can never capture, and never takes ownership from a newer one.
     */
    private val takeSequence = AtomicInteger(0)

    /**
     * Which take may still touch the screen (see [TakeWindow]). Two different ends are
     * distinguished by *who asks*, not by a second intent action: a STOP is the learner
     * finishing and must publish, while `SpeechBus.reset()` — every abandon path in both
     * screens emits it — bumps the epoch and makes this window refuse every emission and
     * discard the in-progress WAV. A separate CANCEL action would be a second signal for
     * the same fact, and the screen's own state is the authoritative one.
     */
    private val takeWindow = TakeWindow(newest = { takeSequence.get() })

    private var audioRecord: AudioRecord? = null
    private var recognizer: Recognizer? = null

    private val vosk: VoskManager get() = (application as org.token.english.EnglishApp).container.voskManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Foreground FIRST, whatever the action. Android requires
        // startForeground() shortly after startForegroundService(), and this
        // service's own start is not instantaneous — the first take also copies
        // ~40 MB of model out of assets. Two crashes proved it on a real device
        // (Android 12): loading before entering the foreground, and a STOP that
        // overtook the START and tore the service down while the system was still
        // waiting. Satisfying the contract here covers every action, including the
        // STOP that arrives after a START the user already abandoned.
        val foreground = enterForeground()
        when (intent?.action) {
            ACTION_START -> if (foreground) startRecording() else return START_NOT_STICKY
            ACTION_STOP -> stopRecordingAndSelf()
            else -> stopRecordingAndSelf()
        }
        // Never restarted by the system after a kill: a practice take interrupted
        // by the OS is over; the screen shows "تلاش دوباره" and the learner retries.
        return START_NOT_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        // While this service exists a Recognizer may be built from the model, so the model is held:
        // a release requested during a take is deferred to onDestroy instead of closing it under the
        // recogniser (a native crash). Paired with the endSession in onDestroy.
        vosk.beginSession()
    }

    override fun onDestroy() {
        // The service is dying: no capture may start from here on, and the last session is this one.
        destroying = true
        val capture = captureThread
        stopRecording()
        serviceScope.cancel()
        // Last owner leaving, but only once it is safe: `stopRecording` interrupts the capture thread
        // without joining it, so a `Recognizer` may still be inside the model. Ending the session here
        // would free that model under a live recogniser — a native crash. If the bounded wait runs out,
        // the thread's own `finishCapture` ends the session when it finally leaves (a leak beats a crash).
        if (CaptureTeardown.awaitStopped(capture)) vosk.endSession()
        super.onDestroy()
    }

    private fun startRecording() {
        val take = takeSequence.incrementAndGet()
        // A take is still on its way out (its thread has not exited yet). It no
        // longer owns the mic, and this START is served by its finishCapture —
        // dropping it left «تلاش دوباره» pressed right after «پایان پاسخ» with a
        // spinner and no take at all.
        if (captureThread != null) {
            stopRecording() // closes the mic: the old take no longer owns it
            return
        }
        beginTake(take)
    }

    /**
     * Loads the model and opens the mic for [take]. A newer START only replaces the
     * take when its load finishes and finds itself still current; this one is
     * never cancelled mid-load by anything but a STOP, which the checks below see.
     */
    private fun beginTake(take: Int) {
        takeWindow.begin(take)

        serviceScope.launch {
            // Ownership-checked like every other emission: the learner can leave between
            // the START and this line (the copy of the model is the longest wait there
            // is), and a spinner put back on a blanked screen is the same leak as a
            // partial from an abandoned take.
            publishFor(take) { it.copy(isPreparing = true, error = SpeechError.NONE) }
            val loaded = vosk.ensureModelLoaded()
            if (loaded.isFailure) {
                val error = if (assetsMissing(loaded.exceptionOrNull())) {
                    SpeechError.MODEL_MISSING
                } else {
                    SpeechError.ASSET_COPY_FAILED
                }
                // A failure of a take whose screen is gone reaches nobody: no error
                // banner for a question the learner already moved on from.
                publishFor(take) { it.copy(isPreparing = false, error = error) }
                stopForegroundAndSelf()
                return@launch
            }
            val model = vosk.modelOrNull()
            if (model == null) {
                publishFor(take) { it.copy(isPreparing = false, error = SpeechError.MODEL_MISSING) }
                stopForegroundAndSelf()
                return@launch
            }
            // The model load is the long part of a first take, so it is the window
            // in which «پایان ضبط» / leaving the screen arrives most often. When that
            // happened, this take is dead: it must not open the microphone, and it
            // must not tear the service down for whatever START came after it.
            // Silent: either a STOP already published the reset, or a newer take
            // owns the screen state and must not have its spinner cleared here.
            if (!isCurrentTake(take)) return@launch
            // A Recognizer holds per-utterance state, so it is built per take and
            // released with it; the heavy Model stays cached in VoskManager.
            //
            // The grammar is the turn's own accepted answers: the small English
            // model is open-vocabulary, and on a Persian accent it turns "for" into
            // "four" and "pharmacy" into "farmers see". Constraining the search to
            // the sentences the turn can accept removes most of that, and `[unk]`
            // (added by ConversationScorer.speechGrammar) keeps a genuinely
            // different take from being forced into one of them.
            val grammar = SpeechBus.grammar
            val rec = try {
                if (grammar.isNullOrBlank()) {
                    Recognizer(model, VoskManager.SAMPLE_RATE)
                } else {
                    Recognizer(model, VoskManager.SAMPLE_RATE, grammar)
                }
            } catch (t: Throwable) {
                publishFor(take) { it.copy(isPreparing = false, error = SpeechError.INTERRUPTED) }
                stopForegroundAndSelf()
                return@launch
            }
            if (!isCurrentTake(take)) {
                closeQuietly(rec)
                return@launch
            }
            beginCapture(rec, take)
        }
    }

    /** Whether [take] is the one still allowed to open the mic. */
    private fun isCurrentTake(take: Int): Boolean = takeWindow.mayOpenMic(take)

    /**
     * Whether [take] may still publish what the screen shows. The newest START owns
     * the screen: a STOP does *not* take that away (the screen must still learn the
     * take ended), while a newer take does — its own publish is the truth then. And
     * neither does a *reset*: an abandoned screen owns no take at all.
     *
     * Using "is this take active" here was a real bug on the phone: a STOP clears the
     * active take before the capture loop exits, so the take the learner ended looked
     * superseded, never published `isListening = false`, and the screen sat on «در حال
     * صحبت…» with the microphone long closed. [TakeWindow] keeps those two answers
     * apart, which is why the rule can be read (and tested) on its own.
     */
    private fun ownsScreenState(take: Int): Boolean = takeWindow.mayPublish(take)

    /**
     * Opens the mic for [take]. Runs after the model load (a background
     * coroutine), not on the main thread: the foreground state was already
     * established by [onStartCommand], which is where Android requires it.
     */
    private fun beginCapture(rec: Recognizer, take: Int) {
        // Ask before touching AudioRecord: the permission can be revoked between
        // the screen's check and this call (and the OS would throw inside the
        // constructor). The learner gets the same "blocked" copy either way.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            rec.close()
            publishFor(take) { it.copy(isPreparing = false, error = SpeechError.PERMISSION_DENIED) }
            stopForegroundAndSelf()
            return
        }

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer == AudioRecord.ERROR || minBuffer == AudioRecord.ERROR_BAD_VALUE) {
            rec.close()
            publishFor(take) { it.copy(isPreparing = false, error = SpeechError.NO_MICROPHONE) }
            stopForegroundAndSelf()
            return
        }

        // VOICE_RECOGNITION, not MIC: that source turns on the platform's speech
        // processing (noise suppression, AGC) and keeps the capture mono/unprocessed
        // in the way recognisers expect. With plain MIC the same sentence came back
        // with words missing, which is half of why learners had to repeat themselves.
        // It is not implemented everywhere, so an uninitialised stream falls back to
        // MIC instead of failing the take.
        val record = openAudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, minBuffer)
            ?: openAudioRecord(MediaRecorder.AudioSource.MIC, minBuffer)
        if (record == null) {
            rec.close()
            publishFor(take) { it.copy(isPreparing = false, error = SpeechError.NO_MICROPHONE) }
            stopForegroundAndSelf()
            return
        }
        // A STOP or a newer START can land between the permission check above and
        // this point; without the re-check that take would capture with the service
        // already shutting down, and the microphone would look live forever.
        if (!isCurrentTake(take)) {
            record.release()
            closeQuietly(rec)
            return
        }

        audioRecord = record
        recognizer = rec
        // One take, two outputs: the transcript the scorer reads and the audio the
        // learner hears back. The file starts empty and is patched when the take
        // ends (TakeRecorder), so a take that dies half-way still leaves nothing to
        // play; a failure to open it costs the playback, never the verdict.
        takeRecorder?.discard()
        takeRecorder = TakeRecorder(File(cacheDir, TAKE_AUDIO_FILE))

        // Already foreground since onStartCommand (see enterForeground); refresh
        // the text now that the mic is genuinely live.
        updateNotification()

        // The last gate before the screen is told the mic is live. A reset can land
        // between opening the recorder and this line, and the state it publishes is the
        // one the *next* screen would render — a mic button looking live on a screen that
        // never asked for a take.
        if (!isCurrentTake(take)) {
            audioRecord = null
            recognizer = null
            takeRecorder?.discard()
            takeRecorder = null
            record.release()
            closeQuietly(rec)
            return
        }

        keepRecording = true
        // Published through the ownership check, not straight to the bus (P0 review): the
        // gate above runs a few instructions earlier, and a reset landing between them
        // would still have announced a live mic to the next screen. `publishFor` asks
        // `mayPublish` at the moment of writing, so the announcement and the decision that
        // allowed it cannot disagree.
        publishFor(take) {
            it.copy(isListening = true, isPreparing = false, partial = "", finalText = "")
        }

        captureThread = Thread({
            runCaptureLoop(record, rec, take)
        }, "vosk-capture").also { it.start() }
    }

    /** An initialised [AudioRecord] for [source], or null — the caller tries the next source. */
    private fun openAudioRecord(source: Int, minBuffer: Int): AudioRecord? {
        // Re-checked here even though the take already checked: the permission can be
        // revoked between the screen and this call, and the constructor throws without
        // it. Keeping the check inside the method that opens the recorder is also what
        // lets a reader (and lint) see the guard next to the call it protects.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val record = try {
            AudioRecord(
                source,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                // 2× min: a full buffer is a ~100 ms take, small enough for low
                // partial latency and large enough not to underrun.
                minBuffer * 2,
            )
        } catch (t: Throwable) {
            return null
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        return record
    }

    /**
     * The capture loop: read PCM → feed Vosk → publish partials, and the take's
     * transcript when Vosk detects an utterance boundary (silence). Runs on its
     * own thread; every exit path funnels through [finishCapture].
     *
     * The take keeps its OWN transcript. Vosk finalises an utterance at every
     * pause and the result JSON then holds only that segment — the one before it
     * is gone. Publishing that JSON straight to the screen (the first version)
     * meant a learner who breathed mid-sentence watched the first half disappear
     * and had to start over, which on a long sentence makes a correct answer
     * almost impossible. So every segment is appended here and the screen always
     * sees the whole take.
     */
    private fun runCaptureLoop(record: AudioRecord, rec: Recognizer, take: Int) {
        val transcript = StringBuilder()
        val buffer = ShortArray(BUFFER_SAMPLES)
        // End-of-take detection. The learner had to tap «پایان ضبط» to finish a
        // sentence, which is exactly the moment a speaking screen should not
        // demand: a learner who pauses to find the next word either stopped too
        // early (half a sentence graded) or kept the take open and collected the
        // room's noise. After [SILENCE_END_MS] of quiet, with nothing still in
        // flight, the take ends on its own. The window is deliberately long: a
        // pause for thought is not the end of the sentence, and an auto-end that
        // fires mid-sentence brings back the «اگر مکث کنم جمله‌ام می‌شکند» report
        // this service already had to fix once (see [runCaptureLoop]). The exact
        // windows live in [EndOfTakePolicy]; a take that is already a whole accepted
        // answer gets a shorter fuse, and an A1 turn a longer one.
        var heardSomething = false
        var lastSoundAt = 0L
        try {
            record.startRecording()
            // An abandoned take stops reading too: the screen that asked for it has
            // bumped the epoch, so the microphone is no longer for anybody. Waiting
            // for the silence fuse would keep it open for up to half a minute after
            // the learner left, which is exactly the window a voice recording must
            // not survive.
            while (keepRecording && isCurrentTake(take) && !takeWindow.isAbandoned(take)) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) {
                    // ERROR_INVALID_OPERATION / ERROR_DEAD_OBJECT: the recorder
                    // was yanked out from under us — surface it, don't spin. Not
                    // when the learner ended the take: `read` reports the same
                    // negative codes for a stream stopped on purpose.
                    if (keepRecording && isCurrentTake(take)) {
                        publishFor(take) { it.copy(error = SpeechError.INTERRUPTED) }
                    }
                    break
                }
                val bytes = ByteArray(read * 2)
                for (i in 0 until read) {
                    bytes[i * 2] = (buffer[i].toInt() and 0xFF).toByte()
                    bytes[i * 2 + 1] = (buffer[i].toInt() shr 8).toByte()
                }
                // The same buffer Vosk just heard, appended for the learner's own
                // playback — one capture, so "what I said" and "what it graded"
                // cannot drift apart.
                takeRecorder?.append(bytes, bytes.size)
                // Vosk's Java API exposes these as getResult()/getPartialResult()/
                // getFinalResult(); Kotlin sees the getters as properties, so the
                // bare `result()` form does not resolve.
                // What Vosk has not settled yet. A take ends on silence only when
                // nothing is in flight — a phrase still being recognised is not a
                // pause.
                var inFlight = ""
                if (rec.acceptWaveForm(bytes, bytes.size)) {
                    val segment = parseText(rec.getResult())
                    appendSegment(transcript, segment)
                    if (segment.isNotBlank()) {
                        heardSomething = true
                        lastSoundAt = SystemClock.elapsedRealtime()
                    }
                    publishFor(take) { it.copy(finalText = transcript.toString(), partial = "") }
                } else {
                    val partial = parsePartial(rec.getPartialResult())
                    inFlight = partial
                    if (partial.isNotBlank()) {
                        heardSomething = true
                        lastSoundAt = SystemClock.elapsedRealtime()
                    }
                    publishFor(take) { it.copy(partial = partial) }
                }
                // The exit is a plain `break`, never `keepRecording = false`: that
                // flag belongs to the service, and clearing it here stopped a NEW
                // take the learner had already started with «تلاش دوباره» (the old
                // take's trailing silence then killed the new take's loop).
                //
                // Whether this *should* be the last iteration is the policy's call
                // (EndOfTakePolicy): a complete answer closes on a short fuse, any
                // other take on silence, and an A1 turn gets longer still.
                val quietFor = SystemClock.elapsedRealtime() - lastSoundAt
                if (
                    EndOfTakePolicy.shouldEnd(
                        heardSomething = heardSomething,
                        inFlight = inFlight.isNotBlank(),
                        silenceMs = quietFor,
                        completeAnswer = SpeechBus.acceptedAnswer(transcript.toString()),
                        hesitant = SpeechBus.hesitant,
                    )
                ) {
                    break
                }
            }
            // Flush whatever was still in the buffer as a final utterance. This
            // runs on EVERY exit, not only on an unexpected one: the common path
            // is the learner tapping «پایان ضبط» mid-sentence, and that last
            // in-flight utterance used to be dropped because the loop had already
            // left on `keepRecording == false`.
            appendSegment(transcript, parseText(rec.getFinalResult()))
            publishFor(take) { it.copy(finalText = transcript.toString(), partial = "") }
        } catch (t: Throwable) {
            // A take the learner ended is not a failure; only a recorder that
            // died underneath a take still meant to be running is.
            if (keepRecording && isCurrentTake(take)) {
                publishFor(take) { it.copy(error = SpeechError.INTERRUPTED) }
            }
        } finally {
            finishCapture(record, rec, take)
        }
    }

    /** A recogniser that never opened must not keep the native model alive. */
    private fun closeQuietly(rec: Recognizer) {
        try {
            rec.close()
        } catch (t: Throwable) {
            // Already closed.
        }
    }

    /**
     * Joins the take's segments with single spaces, skipping empty ones and the
     * word Vosk repeats across the join.
     *
     * A segment restarts at the last word the previous one already emitted, so a
     * pause produced "the the bank is on the left …" and "… stay at home home" —
     * the recogniser joining itself, not the learner repeating a word. Shown to the
     * learner as their own transcript, that reads as a stutter.
     */
    private fun appendSegment(transcript: StringBuilder, rawSegment: String) {
        var segment = rawSegment.trim()
        if (segment.isBlank()) return
        val previous = transcript.toString().trim()
        if (previous.isNotEmpty() &&
            previous.substringAfterLast(' ').equals(segment.substringBefore(' '), ignoreCase = true)
        ) {
            segment = segment.substringAfter(' ', "")
            if (segment.isBlank()) return
        }
        if (transcript.isNotEmpty()) transcript.append(' ')
        transcript.append(segment)
    }

    /** Main-thread cleanup after the capture thread is done. */
    private fun finishCapture(record: AudioRecord, rec: Recognizer, take: Int) {
        cleanup(record, rec, take)
        // The loop owns its thread, so it also clears the field: a stale, finished
        // thread left there made [startRecording] believe a take was still running
        // and refuse the next one.
        if (captureThread === Thread.currentThread()) captureThread = null
        // A dying service frees the model here, because this thread is the last thing that was inside
        // it: `onDestroy` either saw this thread already gone (and ended the session itself) or timed
        // out and left the session to us.
        if (destroying) {
            vosk.endSession()
            return
        }
        val newest = takeSequence.get()
        if (newest != take) {
            // A START landed while this take was still leaving; serve it now that
            // the microphone is free (see [startRecording]).
            if (!takeWindow.hasActiveTake) beginTake(newest)
            return
        }
        // The newest take tears the service down whether or not its screen still owns
        // it: an abandoned take must not leave the microphone type foregrounded with a
        // notification on screen. A take that a newer START replaced returned above, so
        // it cannot stop the service underneath the take that had just begun.
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (t: Throwable) {
            // Already stopped — nothing to detach.
        }
        stopSelf()
    }

    private fun stopRecordingAndSelf() {
        stopRecording()
        stopForegroundAndSelf()
    }

    /**
     * Posts the ongoing notification and enters the foreground state, which must
     * happen before the (possibly slow) model load. Returns false when the type
     * could not be granted (e.g. a device that refuses the microphone type).
     */
    private fun enterForeground(): Boolean = try {
        // The type is what grants mic access in the background on API 34+.
        //
        // Gated at R, not Q (lint `InlinedApi`): the microphone type constant was
        // added in API 30, while `ServiceCompat.startForeground(…, type)` starts
        // forwarding a type at 29 — so the Q branch handed Android 10 a type the
        // platform does not define. 0 is "use the manifest's own declaration",
        // which is exactly what a 29 device can act on. Nothing is lost: the type
        // only begins to matter at 34, and every version from 30 up still gets it.
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            },
        )
        true
    } catch (t: Throwable) {
        // Never silent: a refused foreground type is exactly the kind of failure
        // that otherwise reaches the user as "the mic does nothing".
        Log.e(TAG, "could not enter the foreground state", t)
        SpeechBus.publish { it.copy(isPreparing = false, error = SpeechError.INTERRUPTED) }
        stopSelf()
        false
    }

    private fun updateNotification() {
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        } catch (t: Throwable) {
            // The notification is a courtesy; the take does not depend on it.
        }
    }

    /** One exit path for every failure: drop the notification, then the service. */
    private fun stopForegroundAndSelf() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (t: Throwable) {
            // Never entered the foreground state — nothing to detach.
        }
        stopSelf()
    }

    private fun stopRecording() {
        // Invalidates a take still copying/loading the model, so it cannot open the
        // mic after this stop, and leaves no take current for the next START.
        takeWindow.end()
        keepRecording = false
        // A take stopped while it was still preparing never reaches cleanup(), so
        // without this the screen keeps showing the loading spinner of a take the
        // learner already cancelled.
        SpeechBus.publish { it.copy(isPreparing = false) }
        // The loop releases its own record/recorder on exit; joining here would
        // block the main thread, so just ask and let finishCapture run.
        captureThread?.interrupt()
        captureThread = null
    }

    private fun cleanup(record: AudioRecord, rec: Recognizer, take: Int) {
        try {
            record.stop()
        } catch (t: Throwable) {
            // Never started — fine.
        }
        record.release()
        try {
            rec.close()
        } catch (t: Throwable) {
            // Already closed.
        }
        // A take that may no longer speak is thrown away **on disk**, not finished:
        // `finish()` patches the WAV sizes and keeps the file, which is exactly the
        // wrong answer for an abandoned take. Its writer is still open at this point,
        // so `discard()` is also the only thing that closes it — the reason a
        // cancelled take used to leave a playable WAV in the cache.
        val owned = ownsScreenState(take)
        val audio = if (owned) {
            takeRecorder?.finish()
        } else {
            takeRecorder?.discard()
            null
        }
        takeRecorder = null
        // A finished take may already have been replaced by a newer one, or its screen
        // may have been abandoned. Clearing the live take's fields or publishing «not
        // listening» here would make a new take look dead — and the screen grades the
        // end of a take by that flag, so the learner's next sentence would be scored
        // against the old one. Nothing is published at all: a blank state is the
        // truth for an abandoned take, and a newer take publishes its own.
        if (!owned) return
        audioRecord = null
        recognizer = null
        // The audio is closed before the state that announces the end of the take:
        // the screen starts offering playback from that same emission, and a file
        // still open would play back truncated (its WAV sizes are patched on close).
        SpeechBus.publish {
            it.copy(isListening = false, isPreparing = false, takePath = audio?.absolutePath)
        }
    }

    /**
     * Publishes only while [take] still owns the screen.
     *
     * Every emission in the capture loop goes through here, not just the final one: a
     * partial that lands after the learner left would repaint a blanked screen with a
     * sentence from the abandoned take, and an `INTERRUPTED` error would report a
     * failure for a take nobody was waiting for.
     */
    private fun publishFor(take: Int, update: (SpeechState) -> SpeechState) {
        if (ownsScreenState(take)) SpeechBus.publish(update)
    }

    /** Vosk result JSON: `{"text": "go straight and turn left"}`. */
    private fun parseText(json: String): String = try {
        cleanRecognised(JSONObject(json).optString("text"))
    } catch (t: Throwable) {
        ""
    }

    /** Vosk partial JSON: `{"partial": "go straight and"}`. */
    private fun parsePartial(json: String): String = try {
        cleanRecognised(JSONObject(json).optString("partial"))
    } catch (t: Throwable) {
        ""
    }

    /**
     * Drops the recogniser's `[unk]` placeholder. The grammar is asked for it so a
     * different take is not forced into one of the allowed sentences, but it is a
     * marker, not speech: shown verbatim it reached the learner as "[unk] [unk]
     * [unk] i am going to visit my family" under «شما گفتید», and as a word it
     * darkened the score of a sentence that had been said correctly.
     */
    private fun cleanRecognised(raw: String): String =
        raw.split(Regex("\\s+"))
            .filter { it.isNotBlank() && !it.equals(UNK_TOKEN, ignoreCase = true) }
            .joinToString(" ")
            .trim()

    private fun assetsMissing(t: Throwable?): Boolean =
        t is java.io.FileNotFoundException || t?.message?.contains("fetch_vosk_model") == true

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_speech),
                NotificationManager.IMPORTANCE_LOW, // silent: no sound while the learner speaks
            )
            manager.createNotificationChannel(channel)
        }
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, SpeechRecognitionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.notif_speech_title))
            .setContentText(getString(R.string.notif_speech_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .addAction(0, getString(R.string.notif_speech_stop), stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "org.token.english.action.START_SPEECH"
        const val ACTION_STOP = "org.token.english.action.STOP_SPEECH"
        private const val CHANNEL_ID = "speech_practice"
        private const val TAG = "SpeechRecognition"
        private const val NOTIFICATION_ID = 4711
        const val SAMPLE_RATE = 16_000

        /**
         * One take, one file: the next take overwrites it, and leaving the feature
         * deletes it (`SpeechBus.reset`). Cache dir, so the OS may clear it too — and
         * so it is never part of the learner's backed-up data.
         */
        private const val TAKE_AUDIO_FILE = "speech_take.wav"
        private const val BUFFER_SAMPLES = 1600 // 100 ms at 16 kHz mono

        /**
         * Quiet time after the last recognised sound that ends a take by itself.
         * Comfortably longer than the three-second thinking pause the device
         * checklist says must survive: ending a take mid-sentence grades half of
         * what the learner meant to say.
         */
        private const val SILENCE_END_MS = 4_000L

        /** Vosk's unknown-word marker; it is never part of what the learner said. */
        private const val UNK_TOKEN = "[unk]"

        /**
         * Start (or restart) a take. Safe to call repeatedly — the service dedupes.
         * `ContextCompat` handles minSdk 24: `startForegroundService` only exists
         * from API 26, and below that a plain start is the correct behavior.
         */
        fun start(context: Context) {
            // Announced synchronously, before the intent is even queued: between the
            // request and the service's own `isPreparing` there is a window in which a
            // screen that leaves immediately would see "nothing live" — and then skip
            // the stop that would have cancelled this very take.
            SpeechBus.publish { it.copy(isPreparing = true, error = SpeechError.NONE) }
            val intent = Intent(context, SpeechRecognitionService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        /**
         * Stop the take and dismiss the notification. Safe when not running — and a
         * no-op when it is not, on purpose: a plain `startService` for a service that
         * does not exist *creates* it, which enters the foreground state and flashes a
         * notification just to tear itself down. Every step change calls this, so an
         * idle call is the common case, not an edge one.
         */
        fun stop(context: Context) {
            if (!SpeechBus.isLive()) return
            val intent = Intent(context, SpeechRecognitionService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
