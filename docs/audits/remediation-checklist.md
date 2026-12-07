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
| Semantic quality of writing | **Not possible today** | 12 writing items, graded on shape only (`writingStructuralOnly`) |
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
| Runtime + playback + engine selection | **Verified on a device, not heard** | On the Poco X3: `files/voices/kitten` holds the 20 MB model, Settings reports the row «آماده — قابل انتخاب» / «انتخاب‌شده», and a tap on «پخش تلفظ» produced a 24 kHz `MediaPlayer` track (27,000 frames ≈ 1.1 s) in the app process — the device's own engine speaks through `TextToSpeech`, so that track is the local WAV. The graph ran and the sound started; nobody has listened to it, so intelligibility and latency stay unjudged (procedure in `docs/testing.md`) |
| Backup does not carry the model | **Done** | `voices/` excluded in `backup_rules.xml` and in both sets of `data_extraction_rules.xml` — otherwise the 15–30 MB model crosses Auto Backup's 25 MB cap and silently cancels the learner's progress backup, the Vosk bug in a new place |
| Security scanner lead about `allowBackup` | **Dismissed, with reason** | `mobile-native-audit` flags `allowBackup="true"` because it does not read the rules; the rules exist and deliberately keep Room progress restorable while excluding `datastore/`, `vosk/` and now `voices/` |
| APK cost of the runtime | **Measured, open** | `libonnxruntime.so` is 102 MB across arm64/armeabi-v7a/x86_64; debug APK went 103 MB → 200 MB. An ABI split or compressed `jniLibs` packaging is a release/product decision, not taken here |
| Words outside the 124k dictionary | **Done** | the front end already skipped and reported them; the report now travels voice → player → container (`LocalVoice.speak(onSkipped)`, `AppContainer.kittenUnsaid`) and Settings shows «در آخرین جمله N کلمه خوانده نشد: …» while this voice is the chosen one. `KittenPhonemizerTest` pins that one pass answers both "what is spoken" and "what is missing" |
| End-to-end on a person's phone | **Half closed: heard by nobody** | The install path, the selection and the playback start are confirmed on the Poco X3 by driving the UI with `adb` (`uiautomator dump` + `input tap`, procedure in `docs/testing.md`); the share page's tap-through itself was not repeated this pass, the model was already in place. What remains is a person listening: pacing, clarity, and whether a learner can follow a lesson sentence |
