# Verification pass — what was actually tested

> The record of one test-and-evaluation round over everything this remediation program changed.
> Every row names the command or device observation behind it. A row that could not be run says so.

Date: 2026-12-03. Baseline commit `44ffd9f` + the uncommitted changes listed at the end.

## 1. Build and content gates

| Gate | Command | Result |
|---|---|---|
| Unit + typecheck | `./gradlew :app:testBazaarDebugUnitTest` | **880 tests / 90 classes, 0 failures** |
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
