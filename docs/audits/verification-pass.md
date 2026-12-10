# Verification pass — what was actually tested

> The record of one test-and-evaluation round over everything this remediation program changed.
> Every row names the command or device observation behind it. A row that could not be run says so.

Date: 2026-12-03. Baseline commit `44ffd9f` + the uncommitted changes listed at the end.

## 1. Build and content gates

| Gate | Command | Result |
|---|---|---|
| Unit + typecheck | `./gradlew :app:testBazaarDebugUnitTest` | **1064 tests / 114 classes, 0 failures** |
| Doc/code consistency | `./gradlew :app:docGuard` | pass (the quoted counts match the sources) |
| Content | `./gradlew validateContent --rerun` | pass — 192 lessons, 1154 words, 3159 exercises, 36 placement questions, 268 knowledge items, bundle v82 |
| Lint | `./gradlew :app:lintBazaarDebug` | 0 errors, 8 accepted warnings |
| Lint budget | `node scripts/lint_budget.mjs` | "8 warnings, all accepted" |
| Three flavors | `./gradlew :app:assembleBazaarDebug :app:assembleMyketDebug :app:assembleGooglePlayDebug` | BUILD SUCCESSFUL |

## 2. New tests added by this program

| Test | What it pins | Why it exists |
|---|---|---|
| `AppMotionTest` — "no single move is longer than the third of a second the tokens promise" | every `AppMotion` duration ≤ 350 ms, and `REVEAL_TOTAL_MS` equals its documented formula | the audit found the object's comment contradicting its own 580 ms page bound |
| `VoskLifecycleTest` (6 cases) | the model is freed only when loaded, no take is live, and the app is in the background; the predicate is re-read so a take ending *after* the app left still frees it | `VoskManager.release()` had no caller and 105 MB stayed held until process death |
| `DocCodeConsistencyTest` — "the remediation documents quote the suite the sources actually have" | every `NNN tests / MMM classes` claim under `docs/audits`, `docs/performance`, `docs/education`, `docs/animation` equals the counts the test sources spell | these files were the ones nobody guarded; the first draft of them quoted 872 while the suite had moved to 873 |
| `DocCodeConsistencyTest` — "every remediation document is reachable from the release-readiness index" | all nine reports are linked from `docs/release-readiness.md` | an unlinked report is one no release reads, which is how an audit becomes decorative |
| `ListeningCardTest` — "a voice installed while the card is on screen lifts the transcript" | the card's own install link leads to the device's settings; when the learner comes back with a voice the surface stops reporting the line as readable, hides nothing it should show and offers play again | the ViewModel-level resume test proved the state flipped, not that the rendered card reacts — a card still reporting `true` would suppress every answer on a device that can now play the line |
| `scripts/verify_device.sh` on the Redmi Note 7 (API 29, MIUI) | the script reported a fresh install while reusing the learner's old database, and called the phone a failure for not reaching Home inside a fixed 12 s wait | MIUI refuses `pm clear` (`SecurityException: … CLEAR_APP_USER_DATA`) and the script discarded `pm clear`'s output, so "the app did not reach Home" and "no seeder line" were both true and both meaningless; the wait is now a bounded 30 s poll and a refused clear is a loud failure, with uninstall + reinstall as the fallback |
| `CaptureTeardownTest` (8 cases) — "the thread ends the session when it leaves after the wait ran out", "a late thread cannot end a session the service already ended", "the two callers racing for real never end the session twice" | the race has one owner: the service ends the session only if its bounded wait saw the thread gone, the thread ends it only while the service is dying, and an end is claimed exactly once | `onDestroy` only *interrupted* the capture thread, so both paths could end the last session; the policy now lives in `CaptureTeardown` (instance, atomic claim) instead of two flags in the service, and 50 real two-thread rounds per run assert the model is never closed twice |
| `ConversationPracticeViewModelTest` — "a second tap on the microphone does not queue a second take" (the harness's recogniser never emits) | one tap, one capture, even when the service has published nothing yet | both screens guarded on `isListening \|\| isPreparing`, but `isPreparing` only arrived with the service's first emission — so two taps inside that window both passed the guard and queued two STARTs on one microphone, which is the defect the guard was added for |
| `LessonViewModelTest` — "a voice installed while the lesson was away brings the audio back" and `ReviewViewModelTest` — "a voice installed while the tab was away lets the card speak" | resume re-asks the engine; with a voice now installed the transcript fallback lifts and the card speaks | the fallback's own «نصب داده‌های صدا» leads to the device's settings, and `TtsAudioPlayer` treated its first "no voice" as final for the life of the process — so the learner who did exactly what the card asked came back to the same dead card until the app was killed |
| GitHub Actions run `47159853821` (commit `1e9d94b`) and the nine runs before it | the red build is two separate things: the `runCatching` gate (new, fixed by marking three native `Model.close()` calls) and **`Lint budget`, red on every run since 2026-11-15 for unrelated trees** | the budget required an exact count from two rules whose count moves when a library publishes, so an upstream release reddened a commit that changed nothing; a check that fails for reasons outside the tree stops being read |
| `CaptureTeardownTest` (4 cases) — "a thread still inside the recogniser blocks the free, and the wait is bounded" | `onDestroy` waits a bounded 400 ms for the capture thread and only ends the model's last session when nothing is inside it; the thread ends it otherwise | `stopRecording()` interrupts without joining on purpose, so the old order ended the session under a live `Recognizer` — a native crash rather than the leak it was trying to avoid |
| `LessonViewModelTest` — "a listening answer typed with the line on screen is not written as progress" and `ReviewViewModelTest` — "a listening card answered with its transcript on screen writes nothing" | in both surfaces the card's report reaches the write: the answer is graded, `transcriptShown` is set, the flag is consumed, no meter and no node move — and the lesson's history row is still kept so the step resumes | the use case's rule was pinned, the wiring was not: a screen that forgot to forward the flag would leave the owner-facing behaviour unchanged and every test green |
| `ListeningCardTest` (2 cases, Robolectric) | with no English voice the card shows the line, reports it as visible and offers «نصب دادههای صدا»; with audio the line stays hidden until the toggle, and showing it is reported | the layer above refuses evidence for a copy, so the card owes the learner the measurement (is the text up?) and the route out of the state that forces it — the review card had neither |
| `LessonViewModelTest` — "a second tap on the microphone does not open a second capture" and "a take that ended without words leaves the microphone open to another try" | one live take means one `start`; a take with no words still lets the next one open the mic | `SpeechRecognitionService.start()` announces `isPreparing` and queues the intent with no guard of its own, so a double tap put two capture loops on one microphone; the guard must not block the honest retry either |
| `EvidenceRuleTest` (3 cases) — "a listening answer given with the transcript on screen writes nothing" | a listening answer typed while the line's text was visible is graded and advanced but writes no claim, meter or node; the same answer without the text counts; the flag on a non-listening card cannot silently no-op an answer | the card shows its transcript either when the device has no English voice or when the learner taps «نمایش متن»; either way the answer is a copy of the question, and crediting it is progress the learner never made |
| `ModelOwnershipTest` (8 cases) | a release is deferred while a recogniser session exists, executed by the last `endSession()`, and a load that finishes after a close request closes what it built | closing under a live `Recognizer` is a native crash; a load outliving its request is the leak in a different dress |
| `ScreenSmokeTest` — "the lesson footer is pinned…" | on the vocabulary step, «ادامه» is displayed **before** any scrolling and still displayed after the page is dragged up | the reported bug: the button was the last item of the scroll and, at that offset, sat inside the gesture strip |

The footer test is the substitute for a device check that could not be run this round: the phone
presented MIUI's app-lock dialog (`com.miui.applicationlock.ConfirmAccessControl`), which needs the
owner's fingerprint/pattern. It is not a biometric bypass candidate, so the check moved to Robolectric
where it *is* checkable — the assertion fails if the button is put back inside the scroll (a footer in
the scroll leaves the viewport when the page is dragged).

## 3. Device checks

| Check | Evidence | Result |
|---|---|---|
| Cold start, 5 runs | `am start -W`: 2348 / 1787 / 1666 / 2031 / 1982 ms (median 1982) | measured, debug build |
| Splash → MainActivity | `ActivityTaskManager`: splash +1s622/+2s03/+1s977; MainActivity +131…141 ms | ~1.5 s of the ~1.7 s is the deliberate `MIN_SHOW_MS` floor |
| Tab switching, 12 taps | `dumpsys gfxinfo`: 523 frames, 48 janky (9.18 %), p99 200 ms | measured; an earlier 3.59 % figure was withdrawn (wrong tap coordinates) |
| 60 Hz vs 120 Hz | 60 Hz 33/463 janky (7.13 %), 120 Hz 30/427 (7.03 %), p99 97 ms both | jank is UI-thread work, not frame pacing |
| Reduced motion | `animator_duration_scale=0`: 1902 / 2500 / 1966 ms | unchanged — the splash floor is a `delay`, not an animation; setting restored to 0.5 |
| Speech model memory | `dumpsys meminfo` + `logcat VoskAPI`: take 128.9 MB native, Home → 41.6 MB at 25 s → 19.9 MB settled; next take reloads in 840 ms | fixed and verified on hardware |
| A take survives backgrounding | `logcat LingoVosk`: `stop: fg=false live=true … release=false` before the fix, `live=false … release=true` after | fixed and verified |
| Lesson footer on hardware | — | **not run**: MIUI app-lock dialog blocked the device; covered by the Robolectric test instead |
| Release-build numbers, weak device, animation recording | — | not run |

## 4. Evaluation

**Passed.** All five gates are green on the final tree; content validates; the three flavors assemble;
the model-release fix and the take-lifetime fix are verified on the phone; the two measurement errors
found during the programme (a wrong jank figure, an unmeasured claim of "Blocked" that later became
measurable) were corrected in the documents rather than left as comfortable numbers.

**Weak spots, stated as such.**

1. The performance numbers are **debug-build** numbers. R8 and a baseline profile are not in the build,
   so none of them is a user-facing figure; they are an upper bound and are labelled that way in every
   document.
2. The 840 ms reload was measured twice, on one device, from `logcat` timestamps — not from a
   `StartupTimingMetric` run. It is enough to justify the policy, not enough to promise a user experience.
3. The footer's *hardware* behaviour (does a real thumb tap land?) is not verified this round; the
   Robolectric test proves layout/pinning, not hit-testing against the system gesture strip.
4. Learning effectiveness has **no** measurement at all: the protocol is written, the study is not run,
   and the content audit's numbers (38 % of items accept one answer, listening is dictation, 12 writing
   items) are the honest ceiling of what can be claimed today.
5. `EnglishApp`'s new background behaviour has no Robolectric test; its evidence is the device log.

## 5. What would close the gaps, in order

1. One more device pass with the app lock off: the footer on the vocabulary step, plus a tap that advances.
2. A `:benchmark` module for release-build start/jank numbers and a baseline profile.
3. The listening schema change (`question` + `answer`) before any listening-comprehension claim.
4. The 24-learner study in `evaluation-protocol.md`.

## 6. Tree state at this pass

Uncommitted: `EnglishApp.kt`, `Motion.kt`, `LessonScreen.kt`, `AppMotionTest.kt`, `ScreenSmokeTest.kt`,
`core/audio/VoskLifecycle.kt`, `VoskLifecycleTest.kt`, five count-bearing docs, and the `docs/audits`,
`docs/performance`, `docs/education`, `docs/animation` folders.
