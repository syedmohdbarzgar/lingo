# Remediation checklist — status of the four phases

> Every box is either **done with evidence** (the evidence is named), **open** (with what closes it), or
> **blocked** (with the blocker). No box is ticked because the code compiles.
> Device pass: Poco X3 NFC (M2007J20CG), Android 12, 120 Hz panel, debug build, phone awake and unlocked.

## Phase 1 — P0 performance

| Item | State | Evidence / what closes it |
|---|---|---|
| Cold start + first frame | **Measured** | 5 runs `am start -W`: 2348 / 1787 / 1666 / 2031 / 1982 ms (median 1982). `ActivityTaskManager`: splash displayed +1s622 / +2s36 / +1s977, MainActivity +131…141 ms. Debug build — release not measured |
| Home display + tab switching | **Measured** | Home draws ~130 ms after the splash; 12 tab taps → **523 frames, 48 janky (9.18 %)**, p50 10 / p90 20 / p99 200 ms, blame on the UI thread (`dumpsys gfxinfo`). 60 Hz and 120 Hz give the same rate |
| Vosk memory before / during / after a conversation | **Measured** | before 29.5 MB native / 244.6 MB PSS → during **135.0 / 353.5** → after the take 137.0 / 346.8 → after leaving 138.6 / 350.3. Reload ≈ **840 ms** (`logcat` `VoskAPI`) |
| Model ownership while a recogniser/recording uses it | **Verified by tests** | `ModelOwnership` (8 cases): a release during a session is deferred to the last `endSession()`, never executed under a live recogniser |
| Exit during the model load | **Verified by tests** | a load that finishes after the close request closes what it just built (epoch check) instead of assigning it |
| Exit during recording | **Verified by tests + log** | the service stops the capture thread and closes the recogniser in `onDestroy` before `endSession()` performs the deferred close |
| Model lifecycle + release after measuring reload cost | **Verified on the device** | `VoskManager.release()` had **no caller** (+105 MB held until process death). Now `VoskLifecycle.maybeRelease` is re-read on every speech-bus emission and on the activity stop, and a take cannot outlive the foreground. Measured: 128.9 MB during the take → 41.6 MB at 25 s after Home → **19.9 MB** settled; the next take reloads in **840 ms**. Six `VoskLifecycleTest` cases |
| Heavy work on the main thread | **Audited, no defect found** | `EnglishApp.onCreate` puts seeding, settings collection, entitlement refresh on `Dispatchers.IO`; `VoskManager.ensureModelLoaded` hops to IO; repositories have no `withContext` (Room's suspend DAOs and DataStore dispatch internally). The 7 slow-UI-thread frames are recomposition, not blocking I/O |
| APK + heavy resources | **Measured** | 102,580,177 B: Vosk ≈ 72.3 MB (71 %), `libvosk.so` ×3 ABIs ≈ 30.1 MB (29 %), dex ≈ 69.6 MB, content 3.7 MB |
| Frame drops on a weak device | **Blocked** | the Redmi Note 7 is attached (Android 10, 4 GB) but a scripted run cannot measure it: its only display mode is 60 Hz, MIUI refuses injected input (`SecurityException: Injecting to another application requires INJECT_EVENTS permission`, 2026-12-05), and a cleared install opens on the onboarding intro, which no injected input can get past — so there are no tabs to tap. Needs a person tapping, or an install holding access |

**The one actionable performance finding:** ≈ 1.5 s of the ~1.7 s time-to-Home is `SplashActivity.MIN_SHOW_MS`,
a deliberate brand floor, and it survives "remove animations". That is 86 % of the complaint's felt
cost. Shortening it (or making it conditional on seeding) is a *product* decision — measured, not changed.

## Phase 2 — P0 learning effectiveness

| Item | State | Note |
|---|---|---|
| Spaced recall test at 1 / 3 / 7 days | **Designed, not run** | `docs/education/evaluation-protocol.md`; needs ≥ 24 learners |
| Grammar transfer to independent sentences | **Designed** | day-7 four-prompt production is the primary endpoint |
| New-word use in a new sentence | **Designed** | same endpoint, per-word scoring |
| Listening comprehension without the text | **Falsified by the content** | 196 of 198 listening items accept *the spoken line itself* as the answer, and 0 carry a separate question (`docs/education/content-review.md` §4). No study can measure this until the item type encodes a question |
| Speech judged beyond transcription | **Not possible today** | the only signal is the Vosk transcript; no pronunciation model exists |
| Semantic quality of writing | **Not possible offline; structure criteria now named** | 18 writing items. The prompt lists the word floor, sentence floor and required structures; a miss names the open criterion (`AnswerChecker.writingReport`, four new cases). Meaning is still not judged — that needs a model or a teacher |
| Placement vs real performance after weeks | **Designed** | day-0 placement + day-7 outcomes in the protocol |
| Record real learning, not lessons completed | **Designed** | the protocol scores recall and production off-device; the app's own counters are explicitly not the ground truth |

## Phase 3 — P1 animation

| Item | State | Note |
|---|---|---|
| Audit all navigation transitions | **Done** | declared once on the `NavHost`; tabs cross-fade, push/pop slide (`AppNavGraph.kt` 87–110, 240–280) |
| Lesson step change | **Audited, not watched** | 180 ms fade + 8 dp rise, keyed on the changed content; device recording still missing |
| Review card reveal | **Done** | one clock, `graphicsLayer`, no layout jump; ordering property pinned by `AppMotionTest` |
| Home reveal | **Done** | same component; `REVEAL_TOTAL_MS` = 580 ms, now documented as the page bound (the comment used to claim 0.35 s) |
| 60 Hz and 120 Hz | **Half done** | the device is a 120 Hz panel and the 195-frame capture above is from it; no 60 Hz capture, no per-refresh comparison |
| Reduced Motion | **Measured** | with `animator_duration_scale = 0` the start is unchanged (1902/2500/1966 ms) because the splash floor is a `delay`; Compose tweens do honour the scale |
| Loading / error / rapid-change states | **Open** | needs a recording: rapid tab switching and a step change during grading |
| Before/after video | **Not started** | no video was captured; the frame counters above are the substitute |

## Phase 4 — P1 content

| Item | State | Note |
|---|---|---|
| Real difficulty of 192 lessons | **Audited** | 0 of 192 lessons are flat (every lesson mixes ≥ 2 levels); 72.5 % of items sit at `difficulty: 2`, so the scale barely discriminates |
| Naturalness of the English examples | **Measured, needs a reader** | only 198 English lines in the bundle, 7.6 words on average, 1.5 % contractions, 0 lines over 14 words |
| Accepted / alternative answers | **Measured** | 1013 typed items: 477 accept exactly one string, 463 two, 64 three, 9 four |
| Quality of sentence-production items | **Audited** | 156 items, all with `mustUse` + a Persian cue — the right shape, and the format to grow |
| Gradual exposure to natural conversation | **Open** | the bundle carries no graded ladder; the dialogue feature's content was not reviewed here |
| Recognition vs active recall balance | **Measured** | recognition 40.1 % (MC 896 + fill-blank 371), speaking 33.3 %, free production 11.2 %, writing 0.38 % |

## What the next session should do, in order

1. Finish the Vosk half: complete a take, capture PSS/native before-during-after and the reload cost.
2. Record the animation states (rapid switching, 60 Hz, error) — the only Phase 3 boxes left.
3. Ask for a product decision on the 1.5 s splash floor; it is the single biggest felt cost.
4. Add a `question` + `answer` to `listening` items (a schema change with a content migration), which is
   the precondition for the listening endpoint in Phase 2.

## Phase 5 — the downloaded voice (Kitten TTS)

> The first engine the app runs itself. Its identity, its front end and its recipe were each closed
> before the runtime existed; the runtime then landed on top of them.

| Item | State | Evidence / what closes it |
|---|---|---|
| Archive identity is checked, not trusted | **Verified by tests** | `KittenCatalogTest` (7): both hosted variants carry name/bytes/SHA-256 pinned in the build, the two cannot be confused, and each survives the parser the downloader uses |
| Download → verify → flat unpack → internal storage | **Verified by tests, not by a device tap** | `KittenArchiveTest` (8), `KittenFetcherTest` (8), `KittenVoiceStoreTest` (8): a truncated archive, `../` entry and a mismatched digest are all refused; the new model replaces the old directory completely. The `my.files.ir` page itself has not been tapped through on a phone |
| Text front end (dictionary → the model's alphabet) | **Verified by tests** | `KittenPhonemizerTest` (10), `KittenLexiconTest` (5), `KittenModelLibraryTest` (6) over the archive's own `config.json`/`vocab.json`/dictionary values |
| Training recipe on the real graph | **Verified on a desktop** | `scripts/verify_kitten_onnx.py`: 38 phonemes → 41 tokens → 152 frames → 82,200 samples (3.42 s at 24 kHz, RMS 0.15, peak 0.74) |
| Runtime + playback + engine selection | **Verified on a device, and heard** | On the Poco X3: `files/voices/kitten` holds the 20 MB model, Settings reports the row «آماده — قابل انتخاب» / «انتخاب‌شده», and a tap on «پخش تلفظ» produced a 24 kHz `MediaPlayer` track (27,000 frames ≈ 1.1 s) in the app process — the device's own engine speaks through `TextToSpeech`, so that track is the local WAV. The graph ran and the sound started; **the owner later listened on a phone and reports the voice is clear and correct (2026-12-12)**; latency and pacing were not timed (procedure in `docs/testing.md`) |
| Backup does not carry the model | **Done** | `voices/` excluded in `backup_rules.xml` and in both sets of `data_extraction_rules.xml` — otherwise the 15–30 MB model crosses Auto Backup's 25 MB cap and silently cancels the learner's progress backup, the Vosk bug in a new place |
| Security scanner lead about `allowBackup` | **Dismissed, with reason** | `mobile-native-audit` flags `allowBackup="true"` because it does not read the rules; the rules exist and deliberately keep Room progress restorable while excluding `datastore/`, `vosk/` and now `voices/` |
| APK cost of the runtime | **Paid down, measured** | `libonnxruntime.so` is 102 MB across arm64/armeabi-v7a/x86_64 and AGP ships `.so` uncompressed, so the debug APK was 210,001,320 B (200.3 MiB). `packaging.jniLibs.useLegacyPackaging = true` brings it to **130,202,672 B (−79.8 MB, −38 %)**, and the packaged release (R8, unsigned) is **100,667,887 B** — both measured, and the app was reinstalled and its audio re-checked after the change. A release-only `ndk.abiFilters` to drop x86_64 was measured to be a no-op (AGP unions the filters) and removed; the decision and residuals are in `docs/debt.md` |
| Words outside the 124k dictionary | **Done** | the front end already skipped and reported them; the report now travels voice → player → container (`LocalVoice.speak(onSkipped)`, `AppContainer.kittenUnsaid`) and Settings shows «در آخرین جمله N کلمه خوانده نشد: …» while this voice is the chosen one. `KittenPhonemizerTest` pins that one pass answers both "what is spoken" and "what is missing" |
| End-to-end on a person's phone | **Closed: heard by the owner (2026-12-12)** | The install path, the selection and the playback start are confirmed on the Poco X3 by driving the UI with `adb` (`uiautomator dump` + `input tap`, procedure in `docs/testing.md`); the share page's tap-through itself was not repeated this pass, the model was already in place. The listening itself is now done: the owner reports the Kitten voice is clear and correct, and that Vosk recognises speech correctly on the same phone |

## Phase 6 — the clock, and what stops a release

> The v15 checklist asked two things this repo had only answered in prose: *how long does the launch
> actually take*, and *what stops a release*. One is now a two-part measurement, the other a page.

| Item | State | Evidence / what closes it |
|---|---|---|
| Cold start, split into its two halves | **Measured on hardware** | Redmi Note 7 (API 29, debug, content already seeded), three cold launches after `am force-stop`: first frame 884 / 571 / 563 ms; `MainActivity` drawn 1663 / 1659 / 1659 ms after the splash; time-to-Home ≈ 2.2 s. The table, method and the reason the older 3676 ms figure differs are in `docs/performance/baseline.md` |
| Is the 1500 ms brand floor necessary? | **Open — owner's call, now with a number** | the floor is ~68 % of time-to-Home on a mid-range phone; without it that phone would reach Home near 0.7 s. The only evidence that could justify keeping it is a first-install symptom (a white flash, an empty Home), never a warm-start figure |
| Release-stop criteria | **Written** | `docs/release.md` § *When not to ship*: five build-level refusals (each run and watched to fail — Bazaar RSA key, companion digest, Vosk model, content validation, the test/docGuard/lint gates) and seven human stop conditions (a crash on a shipped ABI, an unverified model played, progress lost on upgrade, an entitlement without a purchase, a network needed offline, a take graded but not kept, an unexplained permission or host) |
| Suite, content gate and lint on this tree | **Verified 2026-12-08** | `validateContent --rerun` + `:app:testBazaarDebugUnitTest` (1074 tests / 114 classes, 0 failures), `:app:lintBazaarDebug`, `node scripts/lint_budget.mjs` — all exit 0 |

## Phase 7 — who owns the speaker

> The audio checklist (v15 §F) asks for four things the code already did and nothing could prove:
> one sentence at a time, a stop that cancels a synthesis already running, no stale sound after the
> voice changes, and a released model actually released. All four were decisions buried in the
> `MediaPlayer` adapter, where only a phone could see them — so they moved into a policy object and
> became tests.

| Item | State | Evidence / what closes it |
|---|---|---|
| One request at a time; the newest wins | **Verified by tests** | `VoiceRequest` (new, `core/audio/kitten`) owns the generation counter; `VoiceRequestTest` (7) drives it with inline threading: an overtaken sentence is never played and is deleted |
| A stop during synthesis cancels it | **Verified by tests** | the same suite: a stopped sentence plays nothing, reports nothing and leaves no WAV in the cache |
| No stale playback or stale report after a newer request | **Verified by tests, behaviour changed** | the missing-word report used to fire even for a request that had already been overtaken — a learner could read another sentence's unsayable words; it is now reported only while the request still owns the speaker |
| A released voice releases the model | **Verified by tests** | `release()` stops and closes the synthesizer (`VoiceRequestTest`), which is the ONNX session's `close()` on a real voice |
| Playback callbacks run on the main thread | **Implemented, device-only** | `KittenVoiceSpeaker` posts through a `Handler(Looper.getMainLooper())`; the JVM suite cannot see a real looper, so this half stays a phone check (`docs/testing.md`) |
| Two taps during one synthesis on a phone | **Open** | needs a person tapping a second word while the first is being synthesised and confirming exactly one sentence is heard |

## Phase 8 — what a failing voice says

> The trust checklist (v15 §I-3/§I-4) asks for an understandable error when the voice cannot speak.
> The gap was worse than a bad message: the downloaded model could pass `isReady`, produce no WAV,
> and the app **reported success** — the screen kept its play button and the learner heard silence.

| Item | State | Evidence / what closes it |
|---|---|---|
| Silence is reported as an engine failure, not as "done" | **Verified by tests** | `LocalVoice.speak(onUnavailable)` is now a distinct outcome (no sound at all) from `onError` (played, then failed); `VoiceRequest` calls it instead of `onDone`+`onError`, and the player releases the model, drops `isEnglishAvailable` to `false` and ends the request. `TtsVoiceFaultTest` (3) and the updated `VoiceRequestTest` (7) pin it |
| The screen stops offering a voice that just failed | **Verified by tests** | the same suite: the released voice is not asked again, and a later tap answers immediately via the transcript path instead of waiting for sound |
| Settings says the model needs downloading again | **Implemented** | `AppContainer.kittenFault` → the Kitten row shows «این صدا نتوانست یک جمله را بسازد… تا دانلود دوباره، متن جایگزین صدا می‌شود», cleared when the learner selects the voice again (`SettingsScreen.onClearKittenFault`) |
| A broken model on a real phone | **Open** | needs a device with a deliberately truncated graph: the app should show the transcript and the Settings line, never a dead play button |

## Phase 9 — the splash's arrival, and the setting that should shorten it

> The motion checklist (v15 §H-7) asks one thing of an app: when the learner turns animations off,
> motion gets out of the way. The audit had already measured that the 1.5 s splash floor is untouched
> by the setting — and reading the entrance in front of that floor turned up something worse: the
> entrance had never played, on any device.

| Item | State | Evidence / what closes it |
|---|---|---|
| The mark's entrance actually runs | **Fixed, verified by tests** | it was declared `animateFloatAsState(targetValue = 1f)`, and Compose initialises that animatable **at** its target — alpha was 1 from the first frame, the target never changed, so the documented entrance could not run. `SplashContent` now drives `Animatable(0f)` → `animateTo(1f)` and reads it inside the `graphicsLayer` block. `SplashEntranceTest` (4) pins the start (invisible, clamped), the settle (opaque at full size), that the mapping only ever grows, and that the duration is the token |
| The entrance is the design system's number, not a literal | **Fixed, verified by tests** | `AppMotion.SPLASH_ENTRY_MS` (240) and `SPLASH_ENTRY_SCALE_FROM` (0.94) replace `tween(450)` and the inline `0.94f + 0.06f * entry`; `AppMotionTest`'s single-move list now includes the token, so the "no single move over ~0.35 s" sentence covers every duration in that object — the literal it replaced (450 ms) was over it |
| The platform's "remove animations" reaches this motion | **Verified by construction, not watched** | the arrival is now a `tween` on the frame clock, so Compose's duration scale (fed by `Settings.Global.ANIMATOR_DURATION_SCALE`) resolves it instantly; the previous declaration could honour no setting because it never animated. What the setting still cannot reach is `MIN_SHOW_MS` — a `delay`, not motion, and Phase 6's owner decision |
| Watching it on a phone | **Measured, two runs** | `screenrecord` on the Redmi Note 7 (animations at the phone's `0.5`), then `ffmpeg` `signalstats` over a 320×320 crop at the mark's centre: the field is a flat `YAVG 66` with **no mark**, then ramps `66.8 → 75.8 → 97.0 → 120.4 → 134.9 → 139.0 → 140.87` and holds — **98 ms** and **99 ms** to settle in the two recordings, i.e. the 240 ms token at the device's half scale. A one-frame jump to the settled value is what the old fixed alpha would have shown. Full numbers in `docs/animation/animation-audit.md` |
| The same with animations **off** | **Blocked on this phone** | `adb shell settings put global animator_duration_scale 0` is refused on MIUI (`SecurityException: … requires:android.permission.WRITE_SECURE_SETTINGS`), so the 0-scale comparison needs a person toggling *Remove animations* and one more recording; nothing was left changed by the attempt (the phone still reads `0.5`) |

## Phase 10 — a restored learner is not a new learner

> The recovery checklist (v15 §I-8/§I-9) asks what an update and a restore leave behind. The update
> half already had its answer — every Room step ships with a migration and `RoomMigrationTest` /
> `DatabaseUpgradeTest` walk them on a real SQLite. The restore half did not: Auto Backup carries
> `english.db` and skips `datastore/` (correctly — that file holds the subscription mirror), so the
> learner's history arrives while the two facts that describe them do not.

| Item | State | Evidence / what closes it |
|---|---|---|
| The intro is decided from the data, not from a missing key | **Fixed, verified by tests** | `isFirstLaunch` is `prefs[FIRST_LAUNCH] ?: false → not()`, i.e. **true for any install without the key**, a restored phone included — the learner who had restored a hundred finished lessons was greeted by onboarding, and the placement test it leads to folds fresh answers into the restored skill meters. `LearnerStart.needsIntro(flag, hasLearnerData)` asks the database too; `AppContainer.resolveStart()` (after seeding) writes a restored install down as onboarded, so the next launch takes the cheap path; `MainActivity` opens on `startsOnboarding` and treats `null` as "not decided yet" (the branded spinner), never a flash of Home. `LearnerStartTest` (6) and `RestoreRecoveryTest` (3) |
| The CEFR band survives too | **Fixed, verified by tests** | the chosen band lives in the same excluded file, so a restored B2 learner resumed on the **A1 shelf** — `GetTodayPlanUseCase` picks the next lesson with `nextLessonFor(…, settings.level)`. `LessonRepository.completedLevels()` joins finished `lesson_state` rows to the authored lesson level, `LearnerStart.resumeLevel` takes the furthest, and `resolveStart` stores it. A lesson merely *opened* is not evidence, and the enum order that makes "furthest" mean anything is pinned by a test |
| "Restored" is asked of the tables only a learner can write | **Verified by tests** | `ProgressRepository.hasLearnerData()` counts `lesson_attempt`, `question_attempt`, `knowledge_state`, `conversation_done` and `review_attempt`, short-circuiting from likeliest to rarest. The content tables are excluded on purpose: they are seeded on every install and would call an unused phone restored. Five plain `COUNT(*)` probes rather than one `EXISTS … OR …` — Room refuses to infer a type for the clever form and fails the DAO off the build (measured, three times) |
| What a restore deliberately still does not carry | **Written, not a bug** | `themeMode`, `dailyGoalMinutes`, `soundEnabled`, the reminder hour, the speech pace, the TTS engine choice and the subscription mirror all live in the excluded file. Restoring the entitlement would replay a purchase that never happened on this device; the rest is a settings default, not progress. Recorded in `docs/debt.md` |
| A real Auto Backup restore on a phone | **Open** | needs a device with Auto Backup enabled: learn something, uninstall, restore from the cloud, and see Home at the restored band instead of the intro. The JVM half proves the rule and the SQL, never the transport — procedure in `docs/testing.md` |

## Phase 11 — the backup contract is a test

> Phase 10 decided what a restored install *does*; this one makes the rules behind it impossible to
> change by accident. Neither `backup_rules.xml` nor `data_extraction_rules.xml` was read by any test,
> and one of those files has already cost a learner their progress once: the extracted Vosk model
> (~67 MB) crossed Auto Backup's 25 MB cap, which **silently cancels the whole backup** — taking the
> database with it.

| Item | State | Evidence / what closes it |
|---|---|---|
| The learner's progress stays in the backup | **Verified by the gate** | `BackupContractTest` refuses any exclude for the database domain, `english.db`, or a catch-all path, in both files |
| The entitlement mirror travels nowhere | **Verified by the gate** | `datastore/` must be excluded in `backup_rules.xml` **and** in both halves of `data_extraction_rules.xml` (cloud backup and device-to-device) — three contexts, three assertions, so a second path cannot quietly keep it |
| A model can never cancel the backup | **Verified by the gate** | `vosk/` and `voices/` excluded in the same three contexts (15–67 MB each, either one over the cap) |
| The rules are actually wired | **Verified by the gate** | the manifest must carry `allowBackup="true"`, `dataExtractionRules="@xml/data_extraction_rules"` and `fullBackupContent="@xml/backup_rules"` — a rule that no element references backs up nothing |
| A new exclusion is a decision, not a diff | **Verified by the gate** | the excluded set must be **exactly** `datastore/`, `vosk/`, `voices/` in each context; a fourth fails the build until the list (and the reason in `docs/debt.md`) is updated. Nothing was broken when the gate was written — it is insurance, stated as such |
| A real restore on a phone | **Open** | the same device item as Phase 10: the JVM half proves the files agree with the decision, never that the platform obeys them |

## Phase 12 — every suite is named, and nothing is a placeholder

> Each earlier phase had to say *why* its cases exist, and the repo already answers that in
> `docs/testing.md` and `docs/testing-history.md`. Auditing that answer found two holes: the Android
> template's `ExampleUnitTest` — `assertEquals(4, 2 + 2)` — still sat in the tree counting as a class
> in every number the docs quote, and twelve real suites were named nowhere, their reasons living
> only inside a group paragraph.

| Item | State | Evidence / what closes it |
|---|---|---|
| The template's placeholder is gone | **Verified** | `ExampleUnitTest.kt` deleted — the same stance that removed the template's instrumented suite instead of keeping a false signal; counts moved 1048/115 → 1048/114 in all eight documents — the placeholder's case left and the inventory case arrived, so the test total held while the class count fell by one |
| Every suite is named with its reason | **Verified** | twelve one-line reasons added to `docs/testing.md` (`AnswerCheckerTest`, `CaptureTeardownTest`, `EndOfTakePolicyTest`, `ExplanationCoverageTest`, `KittenDownloadHostTest`, `LearningStagePlanTest`, `ListeningCardTest`, `ModelOwnershipTest`, `ScorePlacementTest`, `TtsVoiceFaultTest`, `VoiceRequestTest`, `VoskLifecycleTest`); the check found exactly these thirteen names, no more |
| The next orphan fails the build | **Verified by the gate** | `DocCodeConsistencyTest` now reads every `app/src/test/**/*Test.kt` name and fails, listing them, when one appears in neither doc; it also fails when the scan finds ≤ 100 classes, so a broken reader cannot pass by finding nothing, and case-forbids `ExampleUnitTest` from returning |
| The history's own chain | **Verified** | `docs/testing-history.md` now opens at the suite-inventory pass and chains back through the backup-contract, restore-start and splash-entrance passes, each with what changed and why |
| A *named* suite whose reason is wrong | **Open** | naming is what the gate checks; whether the line says the right thing stays a review obligation (stated in `docs/testing.md`) — no automated check can tell a lazy sentence from a true one |

## Phase 13 — the gate waits for both half-answers

> Found on the device after the install succeeded, not by reading code: every cold start logged
> `LingoGate: exempt` and then `paywall` 186 ms later, on an install whose own paywall said
> «اشتراک رایگان زریبار روی این دستگاه نصب است». Two separate faults sat behind it, and the first
> fix alone did not clear it — the phone then logged `paywall (redirected)`, which is how the second
> one was found.

| Item | State | Evidence / what closes it |
|---|---|---|
| The gate did send a granted install to the paywall | **Reproduced on the device** | `describe` now names its cause; the phone logged `paywall (redirected)` at 166 ms (Redmi Note 7, 2026-12-09 00:49) — before this, `paywall` meant both “sent there” and “already there”, so the line could not be read |
| Fault 1 — a pending answer read as “no companion” | **Verified by tests** | `LockGate.locked(accessLevel, companionKnown)` + three `LockGateTest` cases; `AppContainer.companionResolved` is set at the end of `refreshCompanionInstalled` on the success *and* failure path, so a throwing lookup locks the app as before instead of holding it open |
| Fault 2 — a *stale* answer | **Verified on the device** | `container.companionInstalled` is a `stateIn(WhileSubscribed)` wrapper: its mapper runs only once a collector arrives, so it still said `false` after the lookup had answered. The graph reads `container.companionStatus` now |
| The result on the phone | **Verified 2026-12-09** | after both fixes: rebuilt, reinstalled, force-stopped, launched → `LingoGate: exempt` then `LingoGate: content`, and the screen is Home with «اشتراک رایگان فعال است» and no paywall over it |
| A genuinely locked install reaches the paywall later | **Accepted** | the wait is one `PackageManager` call, tens of milliseconds; the alternative is asking a paying or granted learner to pay |
| The wrapper's other readers | **Closed (Phase 18)** | the row guessed that Home read the wrapper; it does not — `HomeViewModel` and `PaywallViewModel` take the raw `companionStatus`, and only the navigation graph ever used `companionInstalled`, which now reads the raw status too |

## Phase 14 — the greeting knows where night starts

> Reported from the phone at 12:30 AM: the top bar said «صبح بخیر» while the clock beside it said
> ۱۲:۳۰. The greeting was an inline `when` on the hour with no test, and it read "before noon is
> morning" — which is true for 11:00 and wrong for 00:30.

| Item | State | Evidence / what closes it |
|---|---|---|
| Midnight is night, not morning | **Verified by tests** | the boundaries moved into `TimeUtil.greetingFa(hour)`, a pure function that takes the hour; `TimeUtilTest` gained two cases — 00:00/03:00/23:00 are «شب بخیر», and the 4→5, 11→12, 17→18 edges with hours outside `0..23` folded by `Math.floorMod` |
| Home shows the fixed greeting | **Verified on the device 2026-12-09** | rebuilt, reinstalled and opened at 00:5x; the top bar reads «شب بخیر» |
| An app left open across midnight | **Accepted** | the greeting is computed when Home rebuilds, and Home's 60-second ticks rebuild it — so the old word can stand for up to a minute, not for the whole session |

## Phase 15 — Settings waits for its own record

> Found by reading the screen against `v15 §H-6` (loading states): `SettingsUiState.isLoading` was
> computed and read by **nobody**. The screen guarded `loadFailed` only, so a cold open drew a whole
> page of defaults — level A1, reminder 19:00, sound on, the default pace — and replaced them when
> the record landed. The file's own comment says a default switch is not "the stored settings"; that
> was true one step later than it needed to be.

| Item | State | Evidence / what closes it |
|---|---|---|
| A loading page of invented values | **Fixed** | `SettingsUiState.isReady` (`!isLoading && !loadFailed && settings != null`); the screen draws a progress row with «در حال خواندن تنظیمات…» until it is true |
| The state the screen may draw | **Verified by tests** | two `SettingsViewModelTest` cases: the default state is not ready and holds no record, a record makes it ready, a failed read is not ready *and* says why; the ViewModel half covers the fake's immediate answer and a throwing repository |
| The loading branch itself | **Verified by a screen test (Phase 16)** | `SettingsScreen` had no `vm` seam, so the state could not be reached on the JVM; it has one now and `ScreenSmokeTest` holds the read open to see both states |

## Phase 16 — Settings gets the screen test its loading state needed

> The previous phase could only pin the *state*: `SettingsScreen` built its own ViewModel, so no test
> could hold the read open and look at the screen. Home, Lesson and Review already take a `vm`
> parameter for exactly this; Settings was the one screen without it.

| Item | State | Evidence / what closes it |
|---|---|---|
| The seam | **Added** | `vm: SettingsViewModel = viewModel(factory = settingsViewModelFactory())` as the last parameter — the production call site is unchanged |
| A read the test can hold | **Added** | `FakeSettingsRepository.settingsGate` (a `CompletableDeferred`): the fake's settings flow waits until the test releases it, which is the only way to see a state the real record answers before the first frame |
| Both states on screen | **Verified by test** | one `ScreenSmokeTest` case: «در حال خواندن تنظیمات…» displayed and «سطح یادگیری» absent while the gate is closed; after it opens, the level section exists and the loading row is gone |
| The transition itself | **Not covered** | the two ends are asserted, the flash between them is not a recording — the same limit the ViewModel half has |

## Phase 17 — the launch, measured again after eight passes

> The numbers in `docs/performance/baseline.md` were taken before phases 9–16 changed the start path
> (the start decision now reads the database, the gate waits for the companion answer, Home’s greeting
> moved into a function, Settings waits for its record). A measurement pass, not a change: nothing in
> this phase touched the app.

| Item | State | Evidence |
|---|---|---|
| Cold start, ART without compiled code | **Measured 2026-12-09** | three `am start -W` runs after `am force-stop`: **3697 / 3691 / 3714 ms** — inside the 2026-12-08 range (3660–3717) |
| Cold start after `cmd package compile -m speed` | **Measured 2026-12-09** | **608 / 605 / 597 ms** — against 584 / 589 in December: +8…19 ms, which three runs on this phone cannot tell from noise |
| A launch that seeds | **Not measured** | needs cleared app data; the seeding path adds 1.1–1.6 s and was last measured on 2026-12-04 |
| Time-to-Home on this build | **Not measured** | the split into „splash drawn“ and „Home drawn“ was measured on 2026-12-08; this round only took the first-frame number |

## Phase 18 — the open row from Phase 13, checked and closed

> Phase 13 left a row open: “Home reads `companionInstalled` for its banners; the first frame can be
> the stale `false`.” Reading the constructor shows it was already wrong about Home: `HomeViewModel`
> and `PaywallViewModel` both take `companionStatus` — the raw flow the gate now reads — and only the
> navigation graph ever used the `stateIn(WhileSubscribed)` wrapper. No code change is needed, and the
> row is corrected rather than left standing as a risk that does not exist.

| Item | State | Evidence |
|---|---|---|
| Home’s banner source | **Checked, no defect** | `HomeViewModel(companionStatus: StateFlow<CompanionStatus>)` collects the raw status; the wrapper was only ever passed to `AppNavGraph` |
| The paywall’s source | **Checked, no defect** | same constructor parameter, same raw flow |
| The Phase 13 row | **Closed with the correction** | the risk was written from memory of the wrapper, not from the constructor list |

## Phase 19 — shipped code holds no force-unwrap

> An audit of `!!` in `app/src/main` found two, and both were guarded. Guarded is not the same as
> safe: the guard sat three lines above the tap handler in one case and behind a `filter` in the
> other, which is the arrangement that rots when either half is edited.

| Item | State | Evidence / what closes it |
|---|---|---|
| Home's retest tap | **Fixed** | the two ids are bound as locals inside the branch, so the lambda closes over non-null values instead of re-reading and asserting |
| The difficulty audit's per-band report | **Fixed** | `mapNotNull { level to item }` then `groupBy` on the pair — no filter-then-assert, same items and same order |
| The next one | **Verified by the gate** | `DocCodeConsistencyTest` fails, naming file and line, when a `!!` appears in `app/src/main`; comments and string literals are stripped first |
| Behaviour | **Unchanged** | `DifficultyAuditTest` and the Home smoke cases pass untouched; the refactors are the same values, bound earlier |

## Phase 20 — the swallowed plan refresh: audited, no change

> `refreshAdaptivePlan()` ends with `runCatchingCancellable { getTodayPlan(…) }.getOrNull() ?:
> return@launch`, which reads like the fault every other Home read avoids — so a fix was written. The
> audit behind it turned out to be wrong, and the fix was reverted.

| Item | State | Evidence |
|---|---|---|
| Is a read failure silent to the learner? | **No** | the base plan is built in `rebuild()` from reads guarded by `catchLoadFailure`, so a read that throws still shows the error card; the failed call costs the planner's ordering and reasons, not the day |
| Is that policy or oversight? | **Policy, stated in code** | `GetTodayPlanUseCase` swallows the miss mix on purpose («a hint must not turn Home into an error screen»); the plan refresh is the same kind of enrichment |
| The fix that was tried | **Reverted** | routing the failure into `onLoadFailure` when no plan is on screen: Home always holds a plan by then, the branch was dead, and its `HomeViewModelTest` case could not fail it |
| Test count | **Unchanged by this audit** | the case that came with the fix left with it (1057 at the time; 1058 after Phase 21) |
| The lesson | **Recorded** | two failed test attempts in a row were the audit being wrong twice, not the code: the miss window is swallowed on purpose, and the plan-only read leaves no state to observe |

## Phase 21 — the voice screen's management (storage, delete, first open)

> Three things on the one screen a learner meets when they download a voice: what it costs, what a
> delete does, and telling the truth on the first open.

| Item | State | Evidence |
|---|---|---|
| A stored model reported as missing on first open | **Fixed** | `install` started at `Absent` and the screen only read the disk on «بررسی دوباره», so opening it with a model in place said «مدلی روی گوشی نیست». A `LaunchedEffect` now runs the same read on open |
| Storage shown | **Fixed** | `KittenVoiceStore.totalBytes()` counts the files, not the manifest — a `.part` or a stale model takes space too — and the screen prints the megabytes |
| One tap from losing a download | **Fixed** | «حذف مدل» now asks first, with the size it frees and how to get it back |
| The screen's visual change | **Not viewed** | built and unit-tested only; the phone cannot take injected taps on this build |

## Phase 22 — a phone with no voice says so in one sentence

> A Huawei with no Google engine reads three refused rows, each with its own reason, and has to add
> them up to learn the answer: this phone has no voice. On Android 10 the row for the one model the
> app can run is refused too, because its gate asks for Android 12.

| Item | State | Evidence |
|---|---|---|
| The learner's state is a fact the plan can state | **Fixed** | `TtsEnginePlan.speaksToday`, `speaksAfterDownload`, `hasNoPath` — one flag each, computed from the same verdicts the rows use |
| Only a download that ends in speech counts as a path | **Fixed** | Phonon is downloadable and still silent (no inference engine), so the path is Kitten alone; counting Phonon would promise a download that ends in the same silence |
| The screen says it, and names the way out | **Implemented, not viewed** | a banner above the rows: «صدایی ندارد، مدل Kitten را دانلود کن» when a download helps, «هیچ موتور صدایی ندارد» and why when none does |
| A Huawei on Android 10 | **Pinned as it is** | test: no engine, 1.5 GB RAM, no ARMv8.2, SDK 29 → no voice today and no download that adds one. The gate is `MIN_SDK_KITTEN = 31`; the ONNX runtime's own AAR merges at minSdk 24, so that gate is **stricter than the runtime** and lowering it is a device test, not a code guess |
| The change to that gate | **Ask first** | it decides which phones may download a 15–30 MB model and run inference on an old CPU; the evidence to lower it is a timed run on such a phone |

## Phase 23 — the stored voice names itself

> With Pico installed and the Nano chip selected, the screen said «مدلی روی گوشی نیست» while 15 MB sat
> in the folder: the status was read against the **selected** variant only, and nothing on disk said
> which variant was installed.

| Item | State | Evidence |
|---|---|---|
| Which variant is on disk | **Fixed** | `KittenVoiceStore.installedArchive()` reads the archive marker the install already wrote; `KittenCatalog.variantFor(digest)` maps it to the entry |
| The marker is the only record | **Named** | an unpacked model has no single file left to measure, so the digest is the honest answer — and it is what `installArchive` already wrote for `state()` |
| An unknown digest | **Reported as unknown** | null, not a guessed name: a model from an older build or a re-packaged drive file has no entry that describes it |
| The screen's two new sentences | **Not viewed** | «نسخهٔ دیگری روی گوشی است: …» and the variant label in the status line; Compose text, and no injected taps on this build |
| Switching still replaces | **Unchanged** | `installArchive` clears the directory first; the screen now says so before the download starts |

## Phase 24 — a download page that fails says so

> The drive page lives in a `WebView` with no error handling. Offline, or with the host down, the
> learner pressed «باز کردن صفحهٔ دانلود» and got a blank white 420dp box — an app that promises an
> offline core, showing nothing at all about why. The screen had no error state, which is the rule
> every other screen follows.

| Item | State | Evidence |
|---|---|---|
| A failed page load | **Fixed** | `onReceivedError` on the main frame only sets one sentence — «صفحهٔ دانلود باز نشد» with what to do next — and a reload button; a missing image is not a failed page and stays silent |
| Stuck on a blank box | **Fixed** | «بستن صفحهٔ دانلود» puts the steps back, and «تلاش دوباره» reloads once per tap (`LaunchedEffect(reloadTick)`, not a reload on every recomposition) |
| The first load skipped the host rule | **Fixed** | `shouldOverrideUrlLoading` guarded taps but `loadUrl(variant.pageUrl)` ran unchecked, so an entry on another host would open while every later navigation was refused. The load is now behind the same `KittenDownloadHost.allows` |
| The catalog and the host rule agree | **Verified by test** | `KittenCatalogTest` (one new case): every `pageUrl` passes `KittenDownloadHost.allows`, and a foreign host still fails — so the pair cannot drift in one direction |
| The error text on a phone | **Not viewed** | Compose + WebView state; no injected taps on this build, and the drive was not taken down to force the error |

## Phase 25 — a listening item can ask a question, not only ask for a copy

> P0 finding, measured: **198 of 198** listening items accepted their own transcript, so a right
> answer proved a copy, not understanding. `docs/audits/p0-audit-2026-12-10.md` records the numbers.

| Item | State | Evidence |
|---|---|---|
| The format has a comprehension mode | **Fixed** | `Exercise.Listening.questionFa`: a Persian question about the line, with `accepted` holding the answer to it |
| An author cannot dress a dictation as comprehension | **Fixed** | `ContentValidator`: with a question set, an `accepted` equal to the spoken text is an error; with none, the Phase-3 rule still requires it |
| The first items use it | **Done, 198 of 198** | `a1.greetings.ex.05` (what the thanks is for → `help`) and `a1.greetings.ex.09` (who is met → `sara`) in bundle 83; then **all 43 A1 items** in bundle 84 via `v84_a1_listening.mjs`, each asking a fact from its own line (where the father works, which hour the shop closes, how many children are in the park) |
| A2 | **Done, bundle 85** | 32 more items via `v85_a2_listening.mjs`; each asks the fact its line states plainly |
| B1 | **Done, bundle 86** | 30 items via `v86_b1_listening.mjs`; a quantity, a result, a contrast, and one yes/no for polite disagreement |
| B2 | **Done, bundle 87** | 32 items via `v87_b2_listening.mjs`; mostly what the speaker committed to, not what they said |
| C1 | **Done, bundle 88** | 31 items via `v88_c1_listening.mjs`; claims under debate, one asking stated-vs-implied |
| C2 | **Done, bundle 89** | 30 items via `v89_c2_listening.mjs`; the term or turn the line hinges on |
| The numbers cannot drift | **Verified by test** | `ContentValidationTest` bundle case: 198 comprehension, 0 dictations, and no item accepts its own line |
| Coin-flip questions | **Fixed, bundle 90** | the 14 yes/no items now ask for the fact behind the answer; measured after: 0 yes/no; `ContentValidationTest` refuses a new one |
| Question quality | **Open, measured nowhere** | 198 questions authored, none answered by a learner. The remaining weak shape is inherent to a one-clause item: 187 of 198 answers are a word the line also says |
| The gate's two sides | **Verified by test** | two fixtures: a question that accepts the transcript fails, the same item with `door` passes |
| The screens | **Implemented, not viewed** | «گوش کن و پاسخ بده» and the question above the answer field in the lesson step and the review card; Compose text, no injected taps |
| The listening format | **No dictation left** | `ContentValidationTest` fails if a new item accepts its own line |
| A1's questions | **Not tried by a learner** | the text is not viewed either: the lesson step renders it, but this build takes no injected taps |
