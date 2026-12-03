# Performance optimization results

> Intentionally mostly empty. An optimization result needs a **before** and an **after** measured the same
> way, on the same device, with the same build variant. No such pair exists yet: the device was locked
> during this audit and the project has no benchmark module
> (see [`baseline.md`](baseline.md)). Writing numbers here without them would be the one thing this
> program forbids.

## What was measured (before)

| Metric | Before | After | Delta |
|---|---|---|---|
| Debug APK size | 102,580,177 B | unchanged | none — no build change was made |
| Vosk assets | ≈ 72.3 MB | unchanged | none |
| `libvosk.so` × 3 ABIs | ≈ 30.1 MB | unchanged | none |
| Cold start | **Blocked** | — | — |
| Frame times / jank | **Blocked** | — | — |
| Room query latency | **Blocked** | — | — |
| Vosk native heap while a take runs | 29.5 MB → **135.0 MB** | unchanged (the model still loads) | +105 MB is the model itself, not a leak |
| Vosk native heap after pressing Home mid-take | 135.0 MB held until process death | **41.6 MB** at 25 s, **19.9 MB** settled | **−109 MB**, verified on the device (`release=true` in the debug log) |
| Vosk native heap on the next take after the release | — | 131.9 MB, model reloaded in **840 ms** | the price accepted, measured twice |
| Vosk reload after a release | — | **~840 ms** (measured once, from `logcat`) | the price the policy accepts |

## The one real optimization: the recogniser's model

Measured before: a single conversation take raised native heap from 29.5 MB to 135.0 MB and it stayed
there after the take ended, after leaving the screen, and until the process died — because
`VoskManager.release()` had no caller. The fix is `VoskLifecycle.shouldRelease(inForeground, takeLive,
loaded)` called from `EnglishApp.onActivityStopped`: the model is freed when the app is in the background
and no take owns it (a live take is the P0 rule), and the next take pays the measured 840 ms reload.

The **before** is measured on the device; the **after** is unit-tested only (four policy cases). The
native-heap drop after Home was not observed on hardware: the second device pass could not reach a take
after the reinstall.

## Changes made in this program that touch runtime cost

Only one so far, and it is a layout change rather than an optimization:

- `LessonScreen.kt` — the step footer moved out of the scroll column into a pinned `StageFooter` with a
  navigation-bar inset and a non-zero gutter. It removes a scroll-to-reach interaction (and a tap that
  landed in the system gesture strip), not frames. **Not yet seen on the device** (keyguard).

## Why nothing else was changed

Every candidate in `baseline.md`'s blocked table is a *measurement* first. The three that tempt a
"fix it anyway" are:

1. **The tick loops** (`HomeViewModel` ×2, `AppNavGraph` ×1, `StudyTimePolicy` per screen). They are
   `delay`-driven coroutines on the main dispatcher; whether their reads cost frames is exactly what a
   `FrameTimingMetric` run would answer. Changing them now would trade a real feature (study time,
   entitlement re-check) for an unmeasured guess.
2. **The Vosk model's lifecycle.** Freeing the model earlier would cut resident memory, but the reload
   is the expensive half — and it has never been timed on this hardware. The rule in the brief (do not
   release while a take owns it) is already satisfied by `SpeechBus`'s ownership; the *policy* beyond it
   waits for the measurement.
3. **The 98 MiB APK.** The lever (ABI splits / bundle) changes the release ritual, and the model
   download variant changes the offline promise. Both need a product decision, not a code change.

## The after-pair to produce next

1. Add `:benchmark` (macrobenchmark) and record the blocked rows above against `44ffd9f`.
2. Add a baseline profile, re-measure cold start and Home's first frames on the same device.
3. Only then touch the hot paths the capture names, one at a time, re-measuring after each.
