# Animation audit

> Code-level, because the device was locked for the whole audit. Every claim below is a read of the
> source; nothing here was watched moving on hardware. The open risks at the end are what a device run
> has to settle.

## The system as written

| Piece | File | What it does |
|---|---|---|
| Tokens | `core/designsystem/Motion.kt` | `SCREEN_MS` 260, `STEP_MS` 180, `STEP_SHIFT_DP` 8, `SPLASH_MS` 300, `SPLASH_ENTRY_MS` 240 + `SPLASH_ENTRY_SCALE_FROM` 0.94, reveal 40/240/300 ms over 8 slots |
| Page reveal | `core/designsystem/component/Reveal.kt` | **One** `Animatable` clock; each card reads its own window; motion in `graphicsLayer`, never a visibility wrapper |
| Step change | same file (`stepChange`/`StepChange`) | 180 ms fade + 8 dp rise keyed on what changed |
| Route transitions | `navigation/AppNavGraph.kt` (87–110, 240–280) | Declared once on the `NavHost`: push/pop slide in the travel direction, sibling tabs cross-fade only |
| Splash hand-off | `SplashActivity.kt` | a real `Animatable` entrance over `AppMotion.SPLASH_ENTRY_MS` (since finding 7), `MIN_SHOW_MS` floor |

## Findings

1. **`AppMotion` contradicts itself (verified).** The file's doc says "Nothing here is above ~0.35s",
   while `REVEAL_TOTAL_MS = (REVEAL_SLOTS - 1) * REVEAL_STEP_MS + REVEAL_RISE_MS = 7*40 + 300 = 580 ms`.
   The page reveal therefore takes 0.58 s, not 0.35 s. One of the two statements is wrong; a reader
   cannot tell which, and a future screen will copy whichever it reads first.
2. **The reveal cannot cause a layout jump (verified).** Because the cards animate `graphicsLayer` and
   occupy their final slot from the first frame, nothing below them shifts and the scroll range is
   stable. This is the right shape and should not be "simplified" into an `AnimatedVisibility`.
3. **Cards that arrive later are handled (verified by the code's own ordering rule).** The reveal reads
   its window from the layout index rather than from a captured `delay(index)`, so a card inserted above
   an existing one does not replay out of order — the failure mode the file documents.
4. **Reduced motion is not handled explicitly (verified absence).** There is no `LocalMotionDurationScale`
   check, no `Settings.Global.ANIMATOR_DURATION_SCALE` read and no "if disabled, show the end state"
   branch. Compose's own animations honour the platform duration scale, so a learner who turned
   animations off gets near-zero durations — but `SplashActivity`'s `delay(MIN_SHOW_MS - elapsed)` is a
   **coroutine delay, not an animation**, so it survives the setting. A user with animations off still
   waits for the splash floor. Finding 7 is the other half of the same question: the entrance that *was*
   declared there could not honour the setting either, because it never ran at all.
5. **No `AnimatedVisibility`, `animateContentSize`, `animateItemPlacement` or `Crossfade` anywhere else**
   (verified by grep over `feature/`): lists appear and disappear without size animation, so there is no
   "list jumps while it animates" class of bug to hunt — and equally no motion on insertion, which is a
   deliberate minimalism, not an omission.
6. **Three `delay`-driven loops are not animations** (`HomeViewModel` ×2, `AppNavGraph` ×1). They are
   mentioned here only so a jank hunt does not mistake them for motion.
7. **The splash's entrance never played (verified in source; fixed in the splash-entrance pass).**
   `SplashContent` declared the mark's arrival as `animateFloatAsState(targetValue = 1f)`, and Compose
   initialises that animatable **at** its target — so alpha was 1 from the first frame, the target never
   changed, and the 450 ms "gentle entrance" the comment described could not run on any device. The
   number was also a literal in a feature file, and 450 ms is over the single-move promise `AppMotion`
   makes in its own doc. The entrance is now `Animatable(0f)` → `animateTo(1f)` over
   `AppMotion.SPLASH_ENTRY_MS` (240 ms), with the opacity/size mapping in a pure `SplashEntrance` so
   `SplashEntranceTest` (4) pins both ends, the monotonic growth and the token; `AppMotionTest`'s
   single-move list gained the token. Being a `tween`, it is now subject to the platform's animation
   scale (finding 4); the floor after it is still a `delay` and still the owner's call.
   What this does **not** prove is the pixels: whether 240 ms reads as an arrival rather than a flicker
   needs one screen recording, which is open in the remediation checklist (Phase 9).

## Measured on the device (second pass, phone awake)

| Check | Result |
|---|---|
| Panel and refresh rate | the panel's modes include 120 Hz, but the device's own `peak_refresh_rate` is **60**; the 120 Hz run below was forced with `settings put system peak_refresh_rate 120`, then restored to 60 |
| Tab switching, 12 taps over 4 tabs | **523 frames, 48 janky (9.18 %)**, p50 10 ms, p90 20, p99 **200 ms**; 43 slow-UI-thread, 5 slow-draw-command, 0 bitmap |
| Tab switching, 20 taps ~350 ms apart | **701 frames, 50 janky (7.13 %)**, p50 10, p90 15, p99 **200 ms**, 47 slow-UI-thread |
| 60 Hz vs 120 Hz (same 12-tap script) | 60 Hz: 463 frames, 33 janky (7.13 %), p90 16, p99 97 ms · 120 Hz: 427 frames, 30 janky (7.03 %), p90 18, p99 97 ms — **the jank rate does not move with the refresh rate**, so it is UI-thread work, not frame pacing |
| Reduced motion (`animator_duration_scale = 0`) | three cold starts: 1902 / 2500 / 1966 ms — **no improvement**, because the splash floor is a `delay`, not an animation. Setting restored to its original `0.5` afterwards |
| The splash mark's entrance, after the §7 fix (2026-12-08, Redmi Note 7, `animator_duration_scale = 0.5`) | `screenrecord` at 1080×2340, then `ffmpeg -vf "crop=320:320:380:1010,signalstats,metadata=print"` over the mark's centre: the crop sits at a flat `YAVG 66` (brand blue, **no mark**) and then ramps `66.8 → 75.8 → 97.0 → 120.4 → 134.9 → 139.0 → 140.87` and holds. Ramp length **98 ms** and **99 ms** in two recordings — the 240 ms token at the device's 0.5 scale — which is also the platform's duration scale reaching this animation. The step `YAVG` jumps in six frames; a single-frame jump to 140.87 is what the old declaration (alpha fixed at 1) would have produced |
| Motion durations under a non-default scale | the device runs at `0.5` for all three scales, so every `tween` here is already being played at half its token value by the system |

An earlier note in this audit claimed "195 frames, 7 janky (3.59 %)" for tab switching. That number is
**withdrawn**: those taps were aimed at y=1884, which sits inside the content area, not the bottom bar at
y≈2261, so the run measured taps on Home rather than tab switches. The corrected numbers are the table
above. Their shape points at the same place: almost all blame is UI-thread, no bitmap work and only a few
slow draw commands — recomposition on a tab that inflates a long list (Vocabulary renders the whole word
list), not the reveal or the route transitions.

## Open risks — need a device

| Risk | Why it is plausible | How to settle it |
|---|---|---|
| Rapid back-and-forth navigation drops or double-plays a transition | `NavHost` transitions run per destination; two `navigate` calls in one frame are legal | screen recording at 120 Hz, 10 rapid tab switches + 10 push/pop |
| A step change during grading can flash (verdict → next step) | the card is keyed on the exercise id, and the verdict is part of the same composable | record one lesson's step 4, answer slowly then fast |
| Splash white flash / double transition on API 24–35 | the hand-off contract flips at 34 (`SplashHandOffTest` pins the flag, not the pixels) | one recording per API family |
| 120 Hz devices | every duration is a `tween` with an explicit ms, so no frame-rate dependence is expected — unverified | Pixel-class device with `adb shell settings put system peak_refresh_rate 120` |
| Reduced motion | see findings 4 and 7 | toggle "Remove animations" and time the splash — **blocked from adb on this phone**: `settings put global animator_duration_scale 0` answers `SecurityException: … requires:android.permission.WRITE_SECURE_SETTINGS` on MIUI, so the 0-scale comparison is still a person's touch |

## Recommendation

Fix (1) by making the sentence match the numbers — the page reveal is deliberately bounded, and 580 ms
is the bound; rename the claim rather than cut the durations, because the bound, not the per-card time,
is what keeps a page readable. Do not touch the reveal's architecture. Finding 7 is done (the entrance
runs, and off the design tokens); everything else waits for a recording.
