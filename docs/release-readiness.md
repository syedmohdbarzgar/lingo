# Release readiness — what is proven, and what still needs a device

> Companion to [`release.md`](release.md) (the ritual) and [`testing.md`](testing.md) (the inventory).
> This file exists because the roadmap's **P2** block cannot be closed on a laptop: every item in it
> needs hardware, an emulator boot or a CI run, and "it compiles" is not evidence. Nothing here is a
> wish list — each row says what the check produces and where that evidence goes.

## What the code already proves (no device needed)

These are green as of bundle **v82** and do not need re-proving for a release unless the area changes.
The three APK rows were rebuilt from v82 source on 2026-11-15 (commit `b526147` plus the one-line P0
ownership fix in `SpeechRecognitionService`, which no flavor row depends on) and now carry their own
numbers instead of the v80 ones; the CI row in the table below is still unrecorded, because a GitHub
Actions run needs a push this machine never made.

| Area | Check | Evidence |
|---|---|---|
| Content bundle | `./gradlew validateContent --rerun` | 192 lessons, 1154 words, 3635 exercises (forty-eight of them `writing` texts), 36 placement questions, 268 nodes, bundle v118 |
| Learning core, engines, ViewModels | `./gradlew :app:testBazaarDebugUnitTest --rerun` | 1043 tests / 114 classes, 0 failures (quoted by `DocCodeConsistencyTest`) |
| Lint, against the accepted list | `./gradlew :app:lintBazaarDebug` then `node scripts/lint_budget.mjs` | 8 warnings, all named in the budget with their reason (`CustomSplashScreen`, AGP ×2, `NewerVersionAvailable` ×4 — jna, both Kotlin plugins and robolectric 4.18.1 — and `UseTomlInstead`) |
| Room schema and migrations | `RoomMigrationTest`, `DatabaseUpgradeTest` on the JVM | every exported schema 1→11 validates; the v10 `conversation_done` step and its one-time import, and the v11 `wordsJson` column defaulting to `'[]'` |
| Atomic evidence | `AnswerTransactionTest`, `EvidenceTransactionTest`, `LessonCompletionTransactionTest`, `PlacementSeedTransactionTest` | a failure inside each write rolls the whole answer back |
| Splash hand-off contract | `SplashHandOffTest` | below API 34 the finishing splash declares it, from 34 the entered activity does — never both |
| The lesson's spoken answer | eleven `LessonViewModelTest` cases over `FakeSpeech` | `CORRECT`/`NEAR` write one transaction and are credited, `RETRY` writes nothing, a silent or broken take is never scored, and the no-recogniser install can leave the step unclaimed |
| The take's own audio | `TakeAudioTest` (six JVM cases) + three playback cases in `LessonViewModelTest` + four in `ConversationPracticeViewModelTest` | a canonical mono 16 kHz WAV whose sizes are patched to what was appended, no file for an empty take, the path reaching the player on both screens, and playback stopping when the item, the turn or the screen moves on |
| Word-level speech feedback | nine `SpokenWordFeedbackTest` cases + three `LessonViewModelTest` and two `ConversationPracticeViewModelTest` cases | the dropped content word is named, a dropped article is not, a reordering is not punished, a contraction / homophone / dialect spelling still counts as heard, one utterance satisfies one repeated word, and both screens show the list under the verdict but never on a hit or a typed answer |
| All three flavors compile | `:app:assembleBazaarDebug`, `:app:assembleMyketDebug`, `:app:assembleGooglePlayDebug` | three debug APKs built from v82 (17 m 24 s cold, 1124 / 1139 / 1182 entries, 98 / 98 / 99 MB) — the entry counts match the v80 build pack for pack, so no flavor picked up or lost a file on the way to 82 |
| Each flavor packages only its own store SDK | `unzip -p <apk> 'classes*.dex' \| grep -a -o <package> \| wc -l` | occurrences, not lines (that is why these are larger than the v80 row's `-c` numbers): bazaar `ir/cafebazaar/poolakey` 451, myket 0, play billing 0 · myket `ir/myket/billingclient` 160, poolakey 0, play billing 0 · googlePlay `android/billingclient` 578, poolakey 0, myket 0 |
| Release R8 build and keep rules | `:app:packageBazaarRelease`, then `app/build/outputs/mapping/bazaarRelease/mapping.txt` | **2026-12-25**: unsigned `app-bazaar-release-unsigned.apk` built (100,770,847 B, R8 on, no "Missing class" warning), and the mapping keeps `org.vosk.Model`, `org.vosk.LibVosk`, `com.sun.jna.Native` and `ai.onnxruntime.OrtSession` unmangled — `src/main/keepRules/rules.keep` does its job, and `ReleaseKeepRulesTest` fails if the rules are removed. This proves the build, **not** a run: the APK is unsigned (no `keystore.properties`) and was not installed; the device check is row 7 below |
| Each APK ships the bundle the tests read | `unzip -p <apk> assets/content/exercises.json \| grep -o '"contentVersion".*'` | the v82 build: all three say `contentVersion` 82 with the same 3159 exercises the suite reads — the APK cannot ship content the suite did not read, and now it does not |

## What still needs a device, an emulator or CI

| # | Check | Needs | Evidence to record here |
|---|---|---|---|
| 1 | Home first paint and bottom-bar tab switching | real device, Android Studio Profiler (CPU + jank) | frame times for a cold Home and for each of the four tabs; any frame > 16 ms named with the composable responsible |
| 2 | Splash across Android versions | emulators at API 24, 26, 31, 34, 35 (or one device per API family) | for each API: the fade is visible, there is no white flash and no double transition; note that API 34+ is where the contract flips |
| 3 | Three-flavor build in CI | GitHub Actions `assemble` job (runs on a tag, a schedule or a dispatch — not on every push) | the job's green run for the release tag, with all three APKs in its artifacts |
| 4 | Vosk offline conversation **and the lesson's speaking item** | real device, airplane mode on, Vosk model present | first recognition latency, peak memory during a take, memory released after the take ends, and a full dialogue scored with no network — plus one lesson `speaking` take: the transcript it heard, the verdict, that the step's answer appears in Progress as Speaking evidence, that the played-back WAV **is** that take (same words, no pitch shift), and that no word is dropped on a long sentence while the file is being written |
| 5 | Room 10 → 11 on a real install (and 9 → 11 in one upgrade), then Backup/Restore | device with a v10 build installed, then the v11 build over it, then Auto Backup + restore | progress survives the upgrade, `conversation_done` is carried, `wordsJson` comes up `[]` and a re-seed fills the authored words without deleting mastery, the finished dialogue is still marked after a restore, and the next lesson stays open |
| 6 | Launch smoke on Android | `scripts/verify_device.sh bazaar --require-device` (the CI `device` job) | **Run on hardware 2026-12-05, Redmi Note 7 (API 29, MIUI 12), bazaarDebug, airplane mode on**: installed; `pm clear` refused by MIUI so the uninstall+reinstall fallback gave a real fresh install; first launch **4869 ms** (seed `v82 in 1435 ms`), second **3799 ms**; MainActivity resumed with no network, showing the onboarding intro — a cleared install starts there, and the shell's gate decision is now logged and reported by the script (`LingoGate: exempt`, because onboarding is a route the lock exempts) rather than the activity being called Home; no `AndroidRuntime` crash; exit 0. The CI emulator job itself is still unrecorded (it runs only on a tag, a schedule or a dispatch), and it cannot be reproduced on this laptop: the emulator refuses to start without hardware acceleration (`x86_64 emulation currently requires hardware acceleration! … HAXM is not installed`, 2026-12-05), so the CI runner is the only place the emulated path runs. **2026-12-06, Poco X3 (API 31, MIUI)**: the same check passed again — first launch **2518 ms** (seed `v82 in 1641 ms`), second **1604 ms**, gate `exempt`, no `AndroidRuntime` crash, exit 0 — so it is a second device and a second API. CI run **#111** (schedule, `0c55d06`) actually ran the emulator job and it **failed** at `Boot emulator and run the device check` with only "sh exited 1"; since the runner log is unreadable without an authenticated session, the workflow now prints `adb devices -l` and a logcat tail before failing, so the next scheduled run states whether the emulator never booted or the app failed the smoke |

| 7 | Release APK run (signed): one speaking take (Vosk + JNA) and one Kitten voice (ONNX Runtime) | signed release build on a real device — needs `keystore.properties` (store key + `bazaarRsaKey`), airplane mode on | the take is recognised and graded, the Kitten voice plays a sentence, and no `UnsatisfiedLinkError` / `ClassNotFoundException` appears in logcat. The release stands **Blocked** until this row is recorded |
| 8 | One real Myket purchase and a Bazaar checkout interrupted by rotation | Myket panel test account + `myketPublicKey`, Myket app installed; a phone for rotation | Myket: purchase returns to the app and the paywall closes, a cancelled checkout keeps the previous receipt and an expired one is consumed; Bazaar: rotating mid-checkout either still delivers the result or is recorded as the debt in [`debt.md`](debt.md) |

## The user-complaints program (2026-12)

The three complaints — slow, ineffective, glitchy motion — were audited at commit `44ffd9f` and are
recorded separately, because each needs a different kind of evidence:

| Area | Document | State |
|---|---|---|
| Complaint triage, measured baseline, verified vs hypothesis | [`audits/user-complaints-audit.md`](audits/user-complaints-audit.md) | written; device rows **Blocked** (keyguard) |
| Runtime performance — every number in one place | [`performance/results.md`](performance/results.md) | the single reference; each row carries its device, build variant and trust level |
| Runtime performance — the detail | [`performance/baseline.md`](performance/baseline.md), [`performance/optimization-results.md`](performance/optimization-results.md) | cold start, tab frames, idle memory and the recogniser's memory **measured on the device (debug)**; a release build and a weak device still **Blocked** |
| Educational effectiveness | [`education/learning-effectiveness-audit.md`](education/learning-effectiveness-audit.md), [`education/content-review.md`](education/content-review.md), [`education/evaluation-protocol.md`](education/evaluation-protocol.md) | audited from the bundle (listening is dictation: 196/198 accept the spoken line); the study is designed, **not run** |
| Animation | [`animation/animation-audit.md`](animation/animation-audit.md) | code-level findings + a 120 Hz jank capture and a reduced-motion measurement; rapid-change recordings still **Not Started** |
| What is still open, in priority order | [`audits/remediation-checklist.md`](audits/remediation-checklist.md) | open |
| The test-and-evaluation pass over all of it (gates, device evidence, weak spots) | [`audits/verification-pass.md`](audits/verification-pass.md) | 1043 tests / 114 classes, 0 failures; every gate green |

Nothing in those documents is a pass: the APK's composition and the bundle's mix are measured, and
everything that needs an awake phone is marked as such rather than estimated.

## Release readiness criteria (roadmap), restated as checks

- **The difficulty of every level is judged against the real content.** Done in code: all six levels are
  read item by item (`scripts/difficulty/*.json`), and since v77 no lesson is flat either —
  `ContentDistributionTest` fails the build when any single lesson's choice items share one number.
- **The selector never invents weakness where there is no evidence.** Done in code:
  `AdaptiveExerciseSelector` classifies by `isEstablished()` first, and eight cases pin the
  weak/consolidated × easy/hard matrix.
- **A level change is explainable from the learner's performance.** Done in code: `DifficultyAudit`
  reads the answer log with an 8-answer / 2-day bar; it proposes and never writes.
- **Content tests and all three flavors build.** Content tests are green; the flavors build locally
  (row 6 above turns that into a CI fact for the release tag).
- **Device checks are documented.** Rows 1–6 above are the list; each is only "documented" once its
  evidence column is filled.

## How to use this file

Work the table top to bottom at a release point, and replace the evidence cell with what was actually
observed (device model, API level, numbers). An empty cell is an unproven claim: it is not a bug, and
it must not be described as verified. When an item becomes automatable (a benchmark, a CI device
matrix), move it to the first table and delete the row — the point of this document is to get shorter.
