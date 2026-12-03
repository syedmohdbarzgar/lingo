# User complaints audit — effectiveness, speed, animation

> Baseline for a three-part complaint: «انگلیسی‌ام بهتر نمی‌شود», «کند است», «انیمیشن‌ها درست نیستند».
> This file separates what was **reproduced** from what is only **suspected**, and states what could not
> be measured and why. Nothing here is a claim that a fix was made — the fixes live in the checklist at
> the bottom, and each one is marked with its own status.

## Baseline

| Fact | Value | How it was read |
|---|---|---|
| Commit | `44ffd9f` (plus one uncommitted change: `LessonScreen.kt`, the step footer's navigation inset) | `git rev-parse HEAD`, `git status` |
| Content bundle | v82 · 192 lessons · 3159 exercises | `node` over `app/src/main/assets/content/*.json` |
| Room schema | v11 | `docs/release-readiness.md` |
| Build variant | `:app:assembleBazaarDebug` (debug, unminified) | `./gradlew`, `app/build/outputs/apk/bazaar/debug/` |
| APK | 102,580,177 B (97.8 MiB) | `unzip -l` + `ls -l` |
| Device | Xiaomi M2007J20CG (Poco X3 NFC), Android 12, arm64-v8a, 1080×2400 @ 440 dpi, gesture navigation (`navigation_mode=2`) | `adb shell getprop`, `wm size`, `settings get secure navigation_mode` |
| Device state at audit time | first pass **keyguard showing** (`isKeyguardShowing=true`, `mWakefulness=Dreaming`); second pass **awake and unlocked** | `dumpsys window`, `dumpsys power` |

The first pass left every runtime row `Blocked`. The second pass ran on the awake device and filled the
performance and animation rows with measured debug-build numbers
([`baseline.md`](../performance/baseline.md), [`animation-audit.md`](../animation/animation-audit.md)).
Anything still unmeasured says so and names the check that would close it.

## What the APK is made of (measured)

`unzip -l` summed by area — this is the only performance number that needs no device:

| Area | Size | Share of APK |
|---|---|---|
| Vosk model assets (`graph/Gr.fst` 24.0 MB, `graph/HCLr.fst` 22.4 MB, `am/final.mdl` 16.0 MB, `ivector/final.ie` 8.3 MB, rest small) | ≈ 72.3 MB | 71 % |
| `libvosk.so` × 3 ABIs (x86_64 10.3 MB, arm64 10.0 MB, armeabi-v7a 9.0 MB) | ≈ 30.1 MB | 29 % |
| Code (`classes.dex` 41.9 MB + `classes18` 16.3 MB + `classes19` 11.4 MB, debug build) | ≈ 69.6 MB | — |
| Content (`exercises.json` 1.95 MB, `resources.arsc` 1.75 MB) | ≈ 3.7 MB | 4 % |

The APK is ~98 MiB because it ships a speech recogniser and three ABIs of its native library. That is
a **download/install** complaint, not a frame-rate one, and ABI splits or an App Bundle are the lever.

## Complaint 1 — «کند است» (speed)

Confirmed by instrumentation? **Partly.** Cold start is now measured (median 1982 ms, of which ≈ 1.5 s is
the splash's `MIN_SHOW_MS` floor) and tab switching is captured (**9.18 % janky** of 523 frames, 60 Hz and
120 Hz the same), on a
**debug** build — the release figure is still unmeasured. What the code inspection shows, and what must
be measured before anything else is changed:

- `HomeViewModel` runs two coroutine tick loops (`delay(accessTickMillis)`, `delay(dueTickMillis)`) and
  `AppNavGraph` a third (`delay(60_000L)`); none of them blocks the main thread on its own, but their
  reads land on the main dispatcher (`viewModelScope`), so the cost of each read is on the UI thread
  unless the repository moves it. Whether that is visible in frame times is unmeasured.
- `Room` is opened with a single database instance through `AppContainer`; every screen's first read is
  a cold query after process start. Query latency, WAL checkpoint cost and seed-on-upgrade are unmeasured.
- Vosk `Model` allocation is the one native allocation the app makes; the release policy is documented
  in `docs/debt.md` and is **not** changed here because reloading the model costs seconds — that cost is
  also unmeasured.

→ See `docs/performance/baseline.md` for the measurement plan and the exact commands.

## Complaint 2 — «انگلیسی‌ام بهتر نمی‌شود» (effectiveness)

This one **is** auditable without a device, because the evidence is in the bundle and the engines:

- The exercise mix is recognition-heavy but not recognition-only: of 3159 items, multiple-choice +
  fill-blank are 1267 (40.1 %), `speaking` is 1052 (33.3 %), `word_recall` 289, `listening` 198 (6.3 %),
  `translation` 185, `sentence_production` 156, and `writing` **12** (0.38 %).
- Free production (`sentence_production` + `writing` + `translation`) is 353 items = 11.2 % of the
  bundle; a learner whose lessons happen to skip those can finish a level without ever writing a
  sentence nobody gave them.
- `speaking` is graded from the recogniser's transcript (`ConversationScorer` / `AnswerChecker` on
  `heardText`), so a perfect sentence said with a thick accent can be scored `RETRY` and a
  pronunciation error inside a window the recogniser fixes can pass. The app has no pronunciation
  model; this is a **known limitation**, not a defect that a threshold change would repair.
- A `writing` answer that meets its floors and anchors is graded as a **shape** claim
  (`AnswerChecker.writingStructuralOnly`); it credits nothing, by design, because nothing compares the
  text to the prompt. Twelve items per bundle and zero content assessment is the honest state.
- Mastery needs two formats per node (`KnowledgeGates.MIN_FORMATS_TO_SECURE`) and the intervals are
  SM-2; neither was measured against delayed recall in this audit.

→ See `docs/education/learning-effectiveness-audit.md` for the per-level numbers and
`docs/education/evaluation-protocol.md` for the study that would settle the complaint.

## Complaint 3 — «انیمیشن‌ها درست نیستند» (animation)

Code-level audit only (the device was locked; nothing was watched moving). Three findings worth
recording, one of them a real inconsistency:

1. `AppMotion`'s own doc says "Nothing here is above ~0.35s", but `REVEAL_TOTAL_MS` is
   `(8-1)*40 + 300 = 580 ms` — the *page* reveal outlives the promise the file makes about itself.
   Either the sentence is wrong or the numbers are; a reader cannot tell which.
2. The reveal is one clock read by every card (`graphicsLayer`, not a visibility wrapper), which is the
   right shape: no layout jump, no per-card timers. Verified by reading `Reveal.kt`.
3. Route transitions are declared once on the `NavHost` and a move between two bottom-bar tabs is a
   cross-fade only. Verified by reading `AppNavGraph.kt` (lines 87–110, 240–280).

→ See `docs/animation/animation-audit.md` for the call-site inventory and the open risks.

## Confirmed defects vs unverified hypotheses

| # | Statement | Status |
|---|---|---|
| 1 | The step footer sat inside the scroll and, at its end, flush with the window's edge; no screen applies a navigation-bar inset anywhere | **Verified** (code + `dumpsys window`: `ITYPE_NAVIGATION_BAR frame=[0,0][0,0]`); fix written, not yet seen on the device |
| 2 | `AppMotion`'s doc contradicts its own `REVEAL_TOTAL_MS` | **Verified** (arithmetic) |
| 3 | The review session's question count outgrew the list's promise without saying why | **Verified and fixed** in `44ffd9f` (AGAIN re-queue, `requeuedCount`) |
| 4 | Free writing is 12 of 3159 items and is graded on shape only | **Verified** (bundle scan + `writingStructuralOnly`) |
| 5 | The app is slow | **Partially Verified** on the device: cold start median 1982 ms, of which ≈ 1.5 s is the splash's deliberate `MIN_SHOW_MS` floor; Home draws in ~130 ms (`docs/performance/baseline.md`) |
| 6 | Animations glitch on hardware | **Partially Verified**: 12 tab taps → **48 janky of 523 frames (9.18 %)**, p99 **200 ms**; 60 Hz and 120 Hz give the same rate (7.1 % vs 7.0 %), so it is UI-thread work, not pacing (`docs/animation/animation-audit.md`). An earlier 3.59 % figure was withdrawn — those taps missed the bottom bar |
| 9 | The speech model is held forever | **Verified and fixed**: a single take raised native heap 29.5 → 135.0 MB and nothing released it (`VoskManager.release()` had no caller). Now it is released when the app leaves the foreground (41.6 → 19.9 MB measured) and reloads in 840 ms |
| 10 | A take survives the app being backgrounded | **Verified and fixed**: pressing Home mid-take left the bus `live=true` forever — the microphone stayed open and blocked the release. `EnglishApp` now stops the take and blanks the bus on leaving the foreground (`stop: fg=false live=false … release=true`) |
| 7 | Listening exercises test comprehension | **Falsified**: 196 of 198 listening items accept the spoken line itself as the answer and none carries a question (`docs/education/content-review.md` §4) |
| 8 | Vosk release policy is wrong | **Hypothesis** — the reload cost is unmeasured, so no change is justified. At idle the model is not resident (native heap 24 MB) |
