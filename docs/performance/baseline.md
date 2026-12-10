# Performance baseline

> What the app measures today, what it does not, and the exact commands that would close the gap.
> The first pass ran with the phone locked, so everything was marked `Blocked`; the second pass ran with
> the phone awake and unlocked, and those rows now carry **measured** debug-build numbers. Nothing here
> is estimated: a row with no number says `Blocked` and names the check that would fill it.

## Measured without a device (build-time facts)

| Metric | Value | Command |
|---|---|---|
| Debug APK (bazaar) | 102,580,177 B | `ls -l app/build/outputs/apk/bazaar/debug/app-bazaar-debug.apk` |
| Vosk model assets | ≈ 72.3 MB | `unzip -l <apk> \| sort -rn` |
| `libvosk.so` × 3 ABIs | ≈ 30.1 MB | same |
| Debug code (3 dex) | ≈ 69.6 MB | same |
| Content JSON | 1.95 MB | same |
| Unit suite wall time | ~4–6 min warm, 1064 tests / 114 classes | `./gradlew :app:testBazaarDebugUnitTest` |
| Lint | 0 errors, 8 accepted warnings | `./gradlew :app:lintBazaarDebug` + `node scripts/lint_budget.mjs` |

Those are build-time facts. They say nothing about frames.

## Measured on a second, weaker device (debug build, Redmi Note 7, Android 10 / MIUI 12)

The project's own "what is missing" list said a weak device had never been measured — every number
came from the Poco X3. A Redmi Note 7 (2019, Android 10, budget tier) was attached on 2026-12-04, so
that gap is closed for cold start. **Same debug build** (`bazaarDebug`, v82), installed over the
existing data (content already seeded, so no seed work in these runs).

| Run | `TotalTime` |
|---|---|
| 1 | 3678 ms |
| 2 | 4045 ms (taken while `logcat` was streaming — the noisy one) |
| 3 | 3851 ms |
| 4 | 3646 ms |
| 5 | 3673 ms |
| 6 | 3666 ms |

median **3676 ms** over the six, spread 3646–3851 ms without the streaming run.

**What it means:** the brand floor is still 1500 ms of that, so the work *outside* the floor is
≈ 2.1 s here against ≈ 0.1–0.6 s on the Poco — a device-class difference, not a regression. There is
no earlier build of this phone to compare against, so nothing here claims a change either way, and it
is still a debug build. What it does establish: on a weak phone the app is ~1.7× slower to Home than
on the reference device, and the splash's 8 s ceiling (`MAX_WAIT_MS`) has real headroom at 3.7 s.

StrictMode (debug) reports `DiskReadViolation` entries of 6–11 ms on the main thread during that
start — small individually, and the 2.5 s main-thread message MIUI's slow-looper warning names is the
first composition, not one flagged read.

## Cold start split into its two halves (2026-12-08, Redmi Note 7, API 29, debug, seeded)

`am start -W` reports the **first frame**, which here is the splash — so one number hid the brand floor.
Three cold launches (`am force-stop` before each, `ActivityTaskManager: Displayed` timestamps for both
activities):

| Run | `TotalTime` (first frame) | `MainActivity` drawn | Time to Home |
|---|---|---|---|
| 1 | 884 ms | 1663 ms after the splash | 2.55 s |
| 2 | 571 ms | 1659 ms after the splash | 2.23 s |
| 3 | 563 ms | 1659 ms after the splash | 2.22 s |

So the brand is visible after ~0.56 s, and Home appears **1.66 s later** — `MIN_SHOW_MS` (1500 ms) plus
the cross-fade. Time-to-Home is ≈ 2.2 s, of which **~68 % is the deliberate hold**, not work. No seeding
ran in these launches (v82 already on disk); a fresh install adds its 1.1–1.6 s on top, which is why
the earlier `verify_device.sh` figure for this phone (3676 ms) is larger — it measured to Home on a
first launch that seeded.

**One measurement trap, found 2026-12-08:** the first launches after `scripts/install_debug.sh`
measured 3717 / 3691 / 3660 / 3671 / 3692 ms for the splash's first frame — 4× the numbers above, with
no change to the launch path. The fresh install had left ART without compiled code for the new APK:
after `adb shell cmd package compile -m speed -f org.token.english` the same build measured
**584 / 589 ms** (two `am start -W` runs). A post-install cold start is therefore not comparable to a
warm one, and ~3.7 s must never be read as a regression.

**Re-measured 2026-12-09, eight passes later (phases 9–16: the start decision from the database, the
backup-contract test, the companion-read gate, Home's greeting, Settings' loading branch).** Same
phone, same debug build, seeded, `datastore` already marked "first launch done". Three cold launches
measured **3697 / 3691 / 3714 ms**; after
`adb shell cmd package compile -m speed -f org.token.english` the same build measured
**608 / 605 / 597 ms**. Both ranges sit on top of the 2026-12-08 ones (+37 ms at most on the
interpreted end, +8…19 ms on the compiled one): no pass in between moved the launch outside its own
noise, and the 3.7 s figure is still the ART trap, not a regression. What this round did **not**
measure: a launch that seeds (needs cleared app data), time-to-Home on this build, and the 1500 ms
splash hold — the passes since 2026-12-08 did not touch the hold, and no measurement repeated it.

**That is the review item, not a verdict**: the floor is a brand choice, and the evidence that would
justify keeping it is a first-install symptom (a white flash, an empty Home), never a warm-start
number. Removing it would put this phone near 0.7 s to Home and reduce nothing else.

## The same pass, on the reference device: `verify_device.sh bazaar --require-device`

Passed, on 2026-12-04, with the device in airplane mode and app data cleared (a real fresh install):

| What | Result |
|---|---|
| First launch (cold, seeding) | **2645 ms** |
| Seed | `seeded v82 in 1132 ms` |
| Second launch (cold, seeded) | **1540 ms** |
| Airplane mode | on for both launches, restored afterwards |
| Crash sweep | clean |

## Measured on the device (debug build, Poco X3 NFC, Android 12, 120 Hz panel)

The phone was awake and unlocked for this round, so the rows that were `Blocked` are now numbers.
**They are debug numbers** (`assembleBazaarDebug`, no R8, no baseline profile): they are an upper bound
and must not be quoted as the release figure. Refresh rate reported by `dumpsys display`: 120 Hz.

### Cold start (process killed, `am force-stop`, then `am start -W`)

| Run | `TotalTime` |
|---|---|
| 1 | 2348 ms |
| 2 | 1787 ms |
| 3 | 1666 ms |
| 4 | 2031 ms |
| 5 | 1982 ms |

median **1982 ms**, spread 1666–2348 ms, `WaitTime` ≈ `TotalTime` (the launcher waits for the splash).

`ActivityTaskManager` first-frame lines from a second set of three starts:

| Run | SplashActivity displayed | MainActivity displayed |
|---|---|---|
| 1 | +1s622 | +133 ms |
| 2 | +2s36 | +131 ms |
| 3 | +1s977 | +141 ms |

**Where the time goes (verified):** `SplashActivity.MIN_SHOW_MS = 1_500` and the activity holds for at
least that long (`if (elapsed < MIN_SHOW_MS) delay(MIN_SHOW_MS - elapsed)`). Time-to-Home ≈ 1.7 s, of
which **≈ 1.5 s (86 %) is a deliberate brand floor**, and Home itself draws in ~130 ms. The splash's
first frame (1.6–2.0 s) is the process start + theme + Compose init on a debug build.

### Tab switching (`dumpsys gfxinfo`, 12 tab taps across 4 tabs)

| Metric | Paced (12 taps) | Rapid (20 taps, ~350 ms apart) |
|---|---|---|
| Frames rendered | 523 | 701 |
| Janky frames | **48 (9.18 %)** | 50 (7.13 %) |
| p50 / p90 / p99 | 10 / 20 / **200** ms | 10 / 15 / 200 ms |
| Slow UI thread | 43 | 47 |
| Slow draw commands | 5 | 3 |
| Slow bitmap uploads | 0 | 0 |

An earlier capture of this table reported 195 frames and 7 janky (3.59 %) — **withdrawn**: those taps
were aimed at y=1884, inside the content area, so they measured taps on Home rather than tab switches
(the bottom bar sits at y≈2261). The corrected numbers are the two columns above; the blame is still
UI-thread (only 2–5 slow draw commands, no bitmap work), which is what a tab that recomposes a long
list looks like — Vocabulary renders the whole word list on entry.

Refresh rate does not change the rate: the same 12-tap script gave 60 Hz 33/463 (7.13 %) and 120 Hz
30/427 (7.03 %), both p99 97 ms — so this is work, not frame pacing.

### Memory, idle Home

`dumpsys meminfo org.token.english`: **TOTAL PSS 192,106 KB**, RSS 279,956 KB — Java heap 14.9 MB, native
heap 24.4 MB, Graphics **52.5 MB**. The 52 MB Graphics line is a debug-build artefact of an unminified
Compose app and is the first thing a release build should shrink; the native heap of 24 MB is *below*
the ~300 MB a loaded Vosk model would add, so at idle **the model is not resident** (it loads on the
first take).

### Reduced motion (`animator_duration_scale = 0`)

Three cold starts with animations disabled: **1902 / 2500 / 1966 ms** — unchanged, exactly as predicted:
the 1.5 s floor is a `delay`, not an animation, so turning animations off does not shorten the start.
The setting was restored to the value it had before the test (`0.5` for all three scales).

### The recogniser's memory (measured, and the defect it found)

Conversation practice → «پاسخ دادن», one take, `dumpsys meminfo` around it:

| Moment | Native heap | TOTAL PSS |
|---|---|---|
| before the take (no model) | 29.5 MB | 244.6 MB |
| model loaded, take running | **135.0 MB** | **353.5 MB** |
| take finished (mic closed) | 137.0 MB | 346.8 MB |
| left the screen | 138.6 MB | 350.3 MB |

`logcat` (`VoskAPI`) shows the model reading from internal storage at 23:21:00.070 and the recogniser
created at 23:21:00.908 → **reload cost ≈ 840 ms**; the microphone opened at 23:21:00.992, i.e. ~80 ms
after the load.

**The defect:** +105 MB of native heap is held for the rest of the process. `VoskManager.release()`
existed but **had no caller** (a grep over `app/src/main` finds only the definition and the lazy
construction in `AppContainer`), so the model stayed resident after the take, after leaving the screen,
and until the process died.

**The fix, and the second defect the device exposed.** The first version released the model in
`EnglishApp.onActivityStopped` only. On the phone its own debug log said
`stop: fg=false live=true loaded=true release=false` — pressing Home **mid-take** left the take live
forever (nothing ends a take the learner walked away from, so the bus stayed `isListening`), which both
held the microphone in the background and refused the release. Two changes, from one cause:

1. `EnglishApp.onActivityStopped` now **stops the take** when the app leaves the foreground
   (`container.stopRecognition()` then `SpeechBus.reset()`, so a late emission of that take lands on
   nobody) before asking whether the model may go.
2. The decision is now `VoskLifecycle.maybeRelease(inForeground, takeLive, loaded) { … }`, re-evaluated on
   **every `SpeechBus` emission** as well as on the activity stop — a take that ends after the app is
gone is exactly the moment the predicate can finally hold.

**Verified on the device (same phone, second pass):**

| Moment | Native heap | Log |
|---|---|---|
| take running | 128.9 MB | `bus: fg=true live=true loaded=true release=false` |
| Home pressed | — | `stop: fg=false live=true … release=false` |
| 25 s after Home | **41.6 MB** | `bus: fg=false live=false loaded=true release=true` |
| 35 s after Home | **19.9 MB** (settled) | — |
| back in the app, second take | 131.9 MB | model reloaded 23:59:58.024 → .864 = **840 ms** |

So the cycle is: release on leaving (−87 MB immediately, −109 MB settled), reload in 0.84 s on the next
take. Six `VoskLifecycleTest` cases pin the policy and the re-evaluation; the stop-the-take half is
verified by the log above, not by a unit test (`EnglishApp` has no Robolectric test).

### Ownership: the three ways that release could still be wrong

`shouldRelease` answers *should the memory go?*; it cannot answer *is it safe to close right now?*. Those
are different questions, and the second one has three failure modes, all handled by `ModelOwnership`
(pure, in `core/audio`, eight test cases):

1. **A recogniser holds the model.** `Model.close()` under a live `Recognizer` is a native crash. The
   speech service takes a session in `onCreate` and gives it back in `onDestroy` (after it has stopped the
   capture thread and closed the recogniser); a release requested during a session is remembered and
   executed by the last `endSession()`, never before it.
2. **A load outlives the request for it.** The learner can press Home while the ~105 MB model is being
   built; the old code then assigned a model nobody wanted, which is the leak in a different dress. Every
   load records the ownership epoch it started in, and a load that finishes after a close request closes
   what it just built instead of keeping it.
3. **Two closers.** The policy and the session end can both ask; the state machine answers `true` once and
   never twice, so the second `endSession()` does not claim to have closed anything.

### Still blocked

| Check | Why |
|---|---|
| Release-build cold start (R8 + baseline profile) | no release signing/`assembleBazaarRelease` run in this session |
| Vosk release *after* backgrounding (the fix) | policy is unit-tested; the heap drop needs another reachable take on the device |
| First frame of Home's content (post-seed) | needs `FrameTimingMetric`; `gfxinfo` only counts the frames that were drawn |
| Room query latency | no instrumentation exists; a JVM microbenchmark on the query is the next step |
| Main-thread blocking attribution | `Perfetto`/method tracing not captured |
| Compose recomposition counts | Layout Inspector not attached |
| A weak device (2 GB RAM / API 24) | only this one device is attached |

## Measurement setup the repository does not have yet

The project is a **single module** (`settings.gradle.kts` includes only `:app`) with no baseline profile
dependency (`grep -rn "profileinstaller\|macrobenchmark"` returns nothing). Adding measurement is
therefore a real change, and this audit does not make it blind:

1. `:benchmark` module (`com.android.test`), `macrobenchmark` + `uiautomator` for `StartupTimingMetric`,
   `FrameTimingMetric` and `JankStats`-style frame counting.
2. A `baselineprofile` module to generate a profile for `org.token.english` and wire
   `androidx.profileinstaller` into `:app`.
3. `androidx.metrics:metrics-performance` for jank attributed to a composable/activity, since the
   project's rule is that a number must name the thing it blames.
4. Release builds (R8 on) for every benchmark run: a debug number is not a user-facing number, and this
   project's own rules say so.

Until that exists, no change to the app's hot paths is justified by this audit. Guessing which
`delay()` loop or which query is expensive is exactly what the brief forbids.

## Byte-size lever (measured, already actionable)

The APK's 98 MiB is 71 % speech model and 29 % native libraries. Both are install-time costs, not frame
costs, and neither is fixed by adding animation or lessons:

- **App Bundle** for Play (per-ABI, per-density delivery) removes ~20 MB of `libvosk.so` from any single
  device's download; Bazaar/Myket APKs can be split per ABI in the same build.
- The model itself is only needed once the learner opens a lesson that speaks; shipping it as an asset is
  a choice, and moving it to an on-demand download would be a **connectivity** change, which AGENTS §4
  holds behind approval.

Neither is implemented here: the first changes the release ritual (`docs/release.md`), the second changes
the offline promise. Both are listed in the checklist.
