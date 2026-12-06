# Performance results — the single reference

> Every performance number this project has, in one table, with the device, the build variant and how
> much it can be trusted. The detailed documents keep the reasoning; this one exists so nobody has to
> read four files to answer "how long does it take to start?" — and so a number can be quoted with its
> caveat attached instead of on its own.

**There is no release-build measurement yet.** Every runtime number below comes from
`assembleBazaarDebug`, which is R8-off and has no baseline profile. They are upper bounds, not the
learner's experience, and saying otherwise would be the one thing this file forbids.

## The numbers

| What | Value | How it was measured | Device / build | Trust |
|---|---|---|---|---|
| Cold start (process → splash drawn) | 1666–2348 ms, median **1982** (5 runs) | `am start -W` after `am force-stop` | Poco X3 NFC, Android 12, debug | measured; debug only |
| Cold start, weak device | 3646–3851 ms, median **3676** (5 clean runs of 6) | same | Redmi Note 7, Android 10 / MIUI 12, debug, data already seeded | measured; debug only, no earlier build of this phone to compare |
| Cold start of a fresh install, with the seed | **2645 ms** first launch, **1540 ms** second (seed `v82 in 1132 ms`) | `verify_device.sh bazaar --require-device` | Poco X3 NFC, airplane mode on, app data cleared | measured; debug only |
| Cold start of a fresh install, with the seed, on the weak phone | **4.6–4.9 s** first launch, **3.78–3.82 s** second, across three clean runs (first/second/seed: 4869/3799/1435, 4584/3784/1234, 4900/3819/1512 ms). MainActivity resumed 1 s after each launch was reported, the screen it showed was the onboarding intro (a cleared install starts there; the shell's gate logged `exempt`, because onboarding is a route the lock exempts), no crash | same, with MIUI refusing `pm clear` so the script uninstalled and reinstalled | Redmi Note 7, Android 10 / MIUI 12, airplane mode on, app data gone | measured; debug only, and the first launch is the one that pays the splash floor + seed |
| Splash first frame | +1s622 / +2s036 / +1s977 | `ActivityTaskManager: Displayed` | same | measured; debug only |
| Splash hand-off → MainActivity | +131…141 ms | same | same | measured; debug only |
| The brand floor inside that total | **1500 ms**, i.e. ~86 % of time-to-Home | `SplashActivity.MIN_SHOW_MS` + the same timings | code + log | measured; product decision, not a bug |
| Reduced motion (animations off) | 1902 / 2500 / 1966 ms — unchanged | `settings put global animator_duration_scale 0` + `am start -W` | same | measured |
| Tab switching, 12 taps | 523 frames, **48 janky (9.18 %)**, p50 10 / p90 20 / p99 **200 ms** | `dumpsys gfxinfo` | same | measured; debug only |
| Tab switching, 20 taps @350 ms | 701 frames, 50 janky (7.13 %), p99 200 ms | same | same | measured |
| Refresh-rate dependence | 60 Hz: 33/463 (7.13 %) · 120 Hz: 30/427 (7.03 %) | same, `peak_refresh_rate` toggled and restored | same | measured — jank is UI-thread, not pacing |
| Idle memory at Home | PSS **192 MB**, RSS 280 MB (graphics 52.5 MB) | `dumpsys meminfo` | same | measured; debug only |
| Speech model, before a take | native heap **29.5 MB** | `dumpsys meminfo` | same | measured |
| Speech model, during a take | native heap **135.0 MB**, PSS 353.5 MB | same | same | measured |
| Speech model, 25 s after Home | native **41.6 MB**, then **19.9 MB** settled | same + `logcat LingoVosk` (`release=true`) | same | measured (fix verified) |
| Model reload after a release | **840 ms** (two independent runs) | `logcat VoskAPI` first/last line | same | measured, small sample |
| APK size | bazaar **102,589,750 B**; myket 102,810,418; googlePlay 103,339,979 | `ls -l` on the built APKs | debug | measured |
| APK composition | Vosk assets ≈ 72.3 MB (71 %), `libvosk.so` ×3 ABI ≈ 30.1 MB (29 %), code ≈ 69.6 MB, content 3.7 MB | `unzip -l` | debug | measured |
| Bundle | 192 lessons, 1154 words, 3159 exercises, 268 knowledge nodes, v82 | `validateContent` | — | measured |

## What is *not* here, and why

| Missing | Why | What would produce it |
|---|---|---|
| Release-build cold/warm start | no `keystore.properties` in this workspace; R8 + baseline profile not in the build | `:benchmark` module + a signed release variant |
| First-frame time of Home's *content* (post-seed) | `gfxinfo` counts drawn frames only | `FrameTimingMetric` |
| Frame times for lesson/review/scroll paths | not captured | `FrameTimingMetric` + `JankStats`-style attribution |
| Room query latency | no instrumentation | method tracing or a JVM microbenchmark |
| Vosk load time from a cold file cache | the model was already materialised on disk | fresh install + timed take |
| A third device, and any release-build row on a second phone | two devices is a start (Redmi Note 7, 2026-12-04), a distribution is not | attach a third phone; a signed release build |
| Perfetto / Frame Timeline captures | not taken | a trace on a release build |

## How to add a number

1. Put the raw observation in the document that owns the area (`baseline.md` for start/jank/memory,
   `optimization-results.md` for before/after).
2. Add the row here with device, build variant and trust level — a number without those is not a result.
3. If it replaces an earlier number, say which one it replaces and why (the 3.59 % jank figure in the
   animation audit is the model: it was withdrawn, not quietly deleted).

## Sources

- [`baseline.md`](baseline.md) — the measurements in full, with commands.
- [`optimization-results.md`](optimization-results.md) — before/after for the one optimization made.
- [`../animation/animation-audit.md`](../animation/animation-audit.md) — the motion findings and the capture.
- [`../audits/verification-pass.md`](../audits/verification-pass.md) — the pass that produced most of these.
