package org.token.english

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.token.english.core.ads.AdHost
import org.token.english.core.audio.SpeechBus
import org.token.english.core.audio.VoskLifecycle
import org.token.english.di.AppContainer
import org.token.english.reminder.DailyReminder

class EnglishApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val containerDelegate = lazy { AppContainer(this, appScope) }

    val container: AppContainer by containerDelegate

    /** Started-activity count — study time only accrues while > 0 (checklist P7). */
    private var startedActivities = 0
    val isAppInForeground: Boolean get() = startedActivities > 0

    /**
     * Frees the speech model when nothing owns it and the learner cannot see the app.
     * [why] is only for the debug log that made the gap visible (`LingoVosk`).
     */
    private fun maybeReleaseSpeechModel(why: String) {
        if (!containerDelegate.isInitialized()) return
        val live = SpeechBus.isLive()
        val loaded = container.voskManager.isLoaded
        val released = VoskLifecycle.maybeRelease(
            inForeground = isAppInForeground,
            takeLive = live,
            loaded = loaded,
            release = { appScope.launch { container.voskManager.release() } },
        )
        if (BuildConfig.DEBUG && loaded) {
            android.util.Log.i(
                "LingoVosk",
                "$why: fg=$isAppInForeground live=$live loaded=$loaded release=$released",
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Adivery docs: configure once in Application.onCreate. The call is a
        // no-op when the key is missing or cannot be decrypted.
        AdHost.configure(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                // Leaving the app is when the recogniser's ~105 MB of native heap is worth handing
                // back: nothing on screen is waiting for it, a live take still owns it, and the reload
                // costs ~840 ms on the first take after the return (docs/performance/baseline.md).
                // A take cannot outlive the app being visible. The device showed why: pressing Home
                // mid-take left `live=true` forever (nothing ends a take the learner walked away from),
                // which held the microphone *and* blocked the model release — the memory fix was
                // refused by a state the policy could not see through. Stop the service first (it owns
                // the recorder), then blank the bus so a late emission of that take lands on nobody.
                if (!isAppInForeground && containerDelegate.isInitialized() && SpeechBus.isLive()) {
                    container.stopRecognition()
                    SpeechBus.reset()
                }
                maybeReleaseSpeechModel("stop")
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) {
                // The free-access companion (org.token.zaribar) can be installed or
                // removed between sessions; the grant must follow the install, not
                // wait for the next cold start.
                appScope.launch { container.refreshCompanionInstalled() }
            }

            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })

        // Offline content bundle → Room, in the background. Screens that need
        // content wait on container.contentSeeded instead of racing the seeder, and a
        // failed write becomes ContentStatus.FAILED — Home renders it with a retry
        // (retrying from here used to log and continue, leaving a fresh install on an
        // empty Home with nothing said).
        // The start decision comes after the seed: it reads the restored database (does this
        // install hold learner evidence? which band did it finish?) and, on a restore, writes the
        // answer down so the next launch does not repeat it (`v15 §I-9`).
        appScope.launch {
            container.seedContent()
            container.resolveStart()
        }
        // Keep the hot sound flag in sync for the (non-suspend) audio helper,
        // and (un)schedule the daily reminder from its persisted flag — one
        // place for both normal starts and post-reboot re-application.
        // Leaving the app is when the recogniser's ~105 MB of native heap is worth handing back — but
        // the device showed the stop alone is not enough: pressing Home while a take is still live
        // refuses the release, and nothing asked again once that take ended. Every bus emission is a
        // moment the predicate can finally hold, so it is re-read here too.
        appScope.launch {
            SpeechBus.state.collect { maybeReleaseSpeechModel("bus") }
        }
        appScope.launch {
            container.settingsRepository.settings.collect {
                container.soundEnabled = it.soundEnabled
                // The pace is applied to the player from the record, so a change is
                // heard on the next sentence and an upgrading install keeps 0.75.
                container.applySpeechPace(it.speechPace)
                // Same path for the engine: the learner may pick another voice system in Settings,
                // or uninstall one while the app is closed (then the stored name resolves to the
                // device default and the player is told so instead of failing to bind).
                container.applyTtsEngine(it.ttsEngine)
            }
        }
        appScope.launch {
            // Only a change of the reminder itself reschedules the alarm: this used to sit
            // in the settings collector above, so toggling sound or moving the pace replaced
            // the PendingIntent too. It is also applied on the first emission, which is what
            // post-reboot re-application has always relied on.
            container.settingsRepository.settings
                .map { it.dailyReminderEnabled to it.dailyReminderHour }
                .distinctUntilChanged()
                .collect { (enabled, hour) ->
                    if (enabled) DailyReminder.schedule(this@EnglishApp, hour)
                    else DailyReminder.cancel(this@EnglishApp)
                }
        }
        // Companion check: while the trusted Zaribar app is installed, ads are off.
        appScope.launch {
            container.refreshCompanionInstalled()
        }
    }
}
