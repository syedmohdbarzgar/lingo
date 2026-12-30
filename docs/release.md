# Release prep & toolchain

> Moved out of the root `AGENTS.md` (checklist v10). The everyday dev loop (unit tests +
> `validateContent`, and `scripts/install_debug.sh`) stays in the root file; this is the
> release-point ritual and the toolchain facts not to "fix" casually.

## Version number policy

`versionCode` in `app/build.gradle.kts` is a positive integer that **must go up by at least 1 for
every APK uploaded to any store** (Cafe Bazaar, Myket and Google Play all reject a repeated
`versionCode` for the same `applicationId`). `versionName` is the human version shown in the store
listing: `MAJOR.MINOR`, bumped per store release. Raise `versionCode` in the same commit that
prepares the release, before `assemble*Release`/`bundle*Release` — no Gradle gate checks it, so a
forgotten bump only fails at upload time. Current: `versionCode 2`, `versionName "1.0"`.

## Release points only

```bash
./gradlew :app:assembleBazaarDebug      # Cafe Bazaar APK (Poolakey billing)
./gradlew :app:assembleMyketDebug       # Myket APK (myket-billing-client)
./gradlew :app:assembleGooglePlayDebug  # Google Play APK (Play Billing 9)
```

Release `assemble*`/`bundle*` tasks **fail closed**, in three ways:

1. they refuse to build until `keystore.properties` holds the four release signing properties
   (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) so the APK is signed; assets and
   the five Adivery ids are plain and no longer encrypted with the certificate (the old
   `ReleaseCipher` used public inputs and broke when a store re-signed the APK, e.g. Play App
   Signing; `ReleaseCipher`, `SecureAssets` and `EncryptReleaseAssetsTask` were removed);
2. they refuse to build until `CompanionApp.EXPECTED_SIGNING_SHA256` is filled in — otherwise any
   APK declaring `org.token.zaribar` would unlock the paid tier (see [`docs/billing.md`](billing.md));
3. they refuse to build until the offline Vosk model is unpacked into
   `src/main/assets/vosk/vosk-model-small-en-us-0.15` (checked by the `uuid` marker plus `am/` and
   `graph/`, the same three markers `scripts/release_check.sh` trusts). The model is fetched
   (`scripts/fetch_vosk_model.sh`) and git-ignored, so a release built from a clone that skipped the
   fetch would install and then have a conversation-practice screen that can only report
   «مدل گفتار پیدا نشد» — a dead feature no compiler catches.

Debug is unaffected, so the everyday loop never needs those values.

Before a release, run the pre-flight so a missing value does not surface six minutes into an
`assemble*Release`:

```bash
scripts/release_check.sh            # checks the signing key, bazaarRsaKey, the companion digest,
                                    # and that the offline Vosk model is in assets
scripts/release_check.sh --print-template   # prints a keystore.properties template
```

**Companion digest re-read (N-1 — before every release).** `CompanionApp.EXPECTED_SIGNING_SHA256`
must match the certificate of the Zaribar build **the store publishes** (verified in Oct 2026
against the Cafe Bazaar build — same V2 digest as the sideloaded one; a changed key would fail
closed for every store install). To re-read it:

```bash
# 1. Ask Bazaar for the published artifact of the companion:
curl -sS -H 'Content-Type: application/json' --data-binary @- \
  'https://api.cafebazaar.ir/rest-v1/process/AppDownloadInfoRequest' <<'JSON'
{"properties":{"language":2,"clientVersionCode":1100301,"androidClientInfo":{"sdkVersion":33,"cpu":"x86,armeabi-v7a,armeabi"},"clientVersion":"11.3.1","isKidsEnabled":false},"singleRequest":{"appDownloadInfoRequest":{"downloadStatus":1,"packageName":"org.token.zaribar","referrers":[]}}}
JSON
# 2. Download the first URL of singleReply.appDownloadInfoReply.fullPathUrls, then:
$ANDROID_HOME/build-tools/<ver>/apksigner verify --print-certs zaribar.apk   # read the V2 digest
```

**Fallback when the API breaks (N-5).** The call above is undocumented and hard-codes
`clientVersionCode 1100301`, so it may stop answering without notice. It is not the only way:
open the Zaribar page in the Bazaar app on a device and download it there, or pull the APK from
any device that already installed it (`adb shell pm path org.token.zaribar` + `adb pull` every
listed path — this is also the only way to read a Myket/Play copy, if one exists), then run the
same `apksigner verify --print-certs` and compare the V2 digest. `scripts/release_check.sh`
prints this reminder (with the fallback) on every pre-flight, so the re-read cannot be skipped.

**Known item for the next release notes (B-11, decided v14).** Study time became interaction-based
(P7): a lesson or review screen only credits time while the learner has acted within the last
4 minutes — the cap stands as a confirmed product decision. Daily totals and streaks earned under
the old auto-counting were left untouched, not corrected; the release notes should say so once.

**Only the Bazaar build carries the companion offer (N-4, decided v14, executed v65; narrowed in
the navigation pass).** The free-route offer opens Cafe Bazaar from the `bazaar` build. `googlePlay`
and `myket` declare `EXTERNAL_COMPANION_OFFER = false` — the offer card is hidden on
Home/Paywall/Settings/Onboarding and `CompanionApp.openDownloadPage` returns before it builds an
intent, so those builds neither show the route nor reach Bazaar if a future call site forgets the
flag. Play is gated because Play's external-content-links program is US-only and needs enrollment
plus destination disclosure; Myket is gated because the link opens *Cafe Bazaar* and Zaribar has no
verified Myket listing ([`debt.md`](debt.md)) — the grant itself still follows the package on any
install. `PlayStoreLinkGateTest` fails if the Play or Myket flag flips back, if `bazaar` loses the
offer, if a surface stops reading the flag, or if this paragraph stops naming it. Re-enabling the
offer in Play means enrolling in that program first ([`billing.md`](billing.md)).

## Readiness check (Phase 4, Nov 2026)

Measured on the dev machine, no device attached. Everything below is a real run, not an
assertion of intent:

| Gate | Command | Result |
| --- | --- | --- |
| Content | `./gradlew validateContent --rerun` | pass |
| Unit + typecheck | `./gradlew :app:testBazaarDebugUnitTest` | **1066 tests / 114 classes, 0 failures** |
| Lint | `./gradlew :app:lintBazaarDebug` then `node scripts/lint_budget.mjs` | **0 errors**, 8 warnings, all accepted by the budget (7 version nags + 1 `CustomSplashScreen`, one of them a documented false positive); `UnusedResources`, `ObsoleteSdkInt`, `UseKtx` and `EmptySuperCall` are all zero |
| Flavors | `assembleBazaarDebug`, `assembleMyketDebug`, `assembleGooglePlayDebug` | 3/3 build; the only permission difference is the marketplace billing one |
| DB upgrade | `DatabaseUpgradeTest`, `RoomMigrationTest` (in the unit suite) | v1→v11 chain executed on real SQLite with learner rows; every value survives, the tables each step introduces arrive empty |

One gate is deliberately absent from that table because it did not run here: the hardware half. This
machine has no attached phone and its emulator cannot boot (HAXM is not installed), so
`scripts/verify_device.sh` was exercised only in its no-device mode (exit 0 by default, exit 1 with
`--require-device`). The `device` job runs it in CI; until the first scheduled or tagged run, that
job is written and reviewed but unexecuted, and should be treated that way.

The lint row is a budget, not a wish: `scripts/lint_budget.mjs` fails on an unbudgeted rule, on a
rule that grew past its allowance, and on an entry that was fixed but left in the list. The
reason behind each accepted warning is in `docs/debt.md`, next to the splash entry it belongs to.
The Kotlin compiler is held to the same rule: a forced recompile of the main sources now reports
**no warnings at all** — the last one, the deprecated splash transition, is version-gated (the
pre-34 branch is the only place the old call survives, under `@Suppress("DEPRECATION")` behind
`SplashHandOff.usesNewApi`, whose `@ChecksSdkIntAtLeast` is what lets lint keep the `NewApi` check
on rather than being silenced) — and the budget script refuses to run on a lint report whose numbers
drifted from that decision list. The transition's *pixels* are a device check, not a compiler one:
see the splash entry in `docs/debt.md`.

The rehearsal is worth running on a tree that has changed since the last release point: it is how
the `InlinedApi` finding surfaced (`SpeechRecognitionService` passed the microphone foreground type
from API 29, though the constant only exists from 30; now gated at `R`, so 29 falls back to the
manifest's own declaration). The resource pass took the nine `UnusedResources` warnings to zero:
`values/colors.xml` now holds only the entries the theme and splash window read, and the two
orphan `drawable/ic_launcher_*` vectors are gone — the adaptive icon takes its background from
`@color/ic_launcher_background` and its foreground from the `mipmap-*` webps. The warning pass then
cleared the rest of the code-level noise: the five `ObsoleteSdkInt` were `tools:targetApi="l"`
metadata that minSdk 24 already outlives (removed; the `s` attributes stay, since they are real),
the four `UseKtx` became `String.toUri()` in `StorePage`/`CompanionApp`, and the one `EmptySuperCall`
was a `super.onCleared()` that only called the framework's empty base. What is left is accepted
noise, named so a new warning stands out: `CustomSplashScreen`, the deliberately blank system splash
whose brand field `SplashActivity` draws, and the six version nags, which are dependency updates
rather than defects.

APKs: `bazaar` 102,213,988 B, `myket` 102,417,951 B, `googlePlay` 102,963,716 B (~98 MiB each,
debug), all three shipping exactly `arm64-v8a`, `armeabi-v7a`, `x86_64`. `INTERNET` is still the
only online permission, still involving no server of ours beyond the store ([`connectivity.md`](connectivity.md));
the one downloaded artifact — the optional Kitten voice — goes into internal storage, not onto the SD card.

### 16 KB page size — found broken, fixed here

Android 15+ devices can boot with 16 KB memory pages, and a native library whose `LOAD` segments
are only 4 KB-aligned cannot be loaded there: conversation practice would die at model load on new
hardware, with the whole rest of the app fine. `libvosk.so` from **vosk-android 0.3.47** was exactly
that (measured with `llvm-readelf -l`, per ABI, in the shipped APK):

| vosk-android | arm64-v8a | armeabi-v7a | x86 | x86_64 |
| --- | --- | --- | --- | --- |
| 0.3.47 (was shipped) | 0x1000 | 0x1000 | 0x1000 | 0x1000 |
| 0.3.75 (shipped now) | **0x4000** | 0x1000 | 0x1000 | **0x4000** |

The fix is two lines: `vosk = "0.3.75"` in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml)
and an `ndk { abiFilters }` in `app/build.gradle.kts` that keeps `arm64-v8a`, `armeabi-v7a` and
`x86_64` only (the APK used to carry JNA's dead `armeabi`/`mips`/`mips64` natives plus a 32-bit
`x86` copy of `libvosk` — ~10 MB nobody can load). The 32-bit ABIs stay at 0x1000 by design: they
run on 4 KB pages only, and Google's requirement covers the 64-bit ABIs. Re-verify after any native
dependency bump:

```bash
unzip -l app/build/outputs/apk/bazaar/debug/app-bazaar-debug.apk | grep '\.so$'
$ANDROID_HOME/build-tools/<ver>/zipalign -c -P 16 -v 4 app/build/outputs/apk/bazaar/debug/app-bazaar-debug.apk
llvm-readelf -l lib/arm64-v8a/libvosk.so | grep LOAD   # every Align must be 0x4000
```

Both now pass: `zipalign -c -P 16` prints `Verification successful` and every 64-bit `.so` in the
APK is aligned 0x4000, `libvosk.so` included.

### What only a phone can answer (`scripts/verify_device.sh`)

No emulator can start on this machine (no hardware acceleration) and no phone was attached, so
these were **not** run: an install/upgrade on real hardware, the recogniser itself (loading the
model, a spoken take, a verdict), and the 16 KB load path on a 16 KB device. `scripts/verify_device.sh`
performs the hardware half deliberately — install, clear data, **airplane mode on**, cold start
(timed, seeding), second cold start, the seeder's own `seeded vN in … ms` line, and a logcat crash
sweep — and exits 0 as a no-op when nothing is attached (add `--require-device` to make a missing
device a failure, which is what the `device` job does).

## When not to ship (stop criteria)

The build already refuses most of these; this page exists so a person at a release point reads one
list instead of inferring the policy from Gradle files and CI jobs.

**The build fails, so there is nothing to ship** — each gate below was run and watched to fail, not
assumed:

- `bazaarRsaKey` missing from `keystore.properties` → `assembleBazaarRelease` throws, because Poolakey
  would otherwise skip signature verification silently.
- `CompanionApp.EXPECTED_SIGNING_SHA256` empty → every release task throws, because a free tier that
  trusts a package id alone is a paywall bypass.
- The Vosk model missing or incomplete under `src/main/assets/vosk/` → every release task throws; the
  app would install and only fail at the first take.
- A content rule broken → `validateContent` fails `preBuild`, so the bundle cannot ship unvalidated.
- A unit test, `docGuard`, lint above the accepted budget, or `scripts/lint_budget.mjs` → CI is red on
  `verify`, `transactions` or `lint`.

**A person stops the release; no override is needed, and none of these has a build gate**:

- the release APK crashes on launch on either shipped ABI (`arm64-v8a`, `armeabi-v7a`);
- an installed model is played although its size or SHA-256 did not match — the app is supposed to
  refuse that, so one report means the check itself is broken;
- progress is lost across an in-place upgrade, or a restore leaves a lesson locked that was open
  before it;
- a paid entitlement is granted without a store purchase, or a purchase cannot be restored;
- the offline learning path needs a network to open a lesson, review a card, or grade a take;
- a take is graded but no audio is kept, or the played-back WAV is not the take that was judged;
- the app asks for a permission the manifest does not explain, or a new host is reachable and
  `docs/connectivity.md` does not name it.

A release that ships with one of these open is not "known debt": it is a release that broke a promise
the docs make, and the fix belongs in the next build rather than in a note.

## CI

`.github/workflows/ci.yml` runs three jobs on every push and pull request: **`verify`** (content
validation + unit tests + the B-9 `runCatching` grep), **`transactions`** and **`lint`**
(`lintBazaarDebug`). **`transactions`** runs only the atomic-evidence classes —
`AnswerTransactionTest`, `EvidenceTransactionTest`, `LessonCompletionTransactionTest`,
`PlacementSeedTransactionTest`, `TransactionCoverageTest` — so a data-integrity regression is named in
the checks list instead of hiding inside the ~600-case suite. It is a *filtered* run of the same
`testBazaarDebugUnitTest` task, not a second suite: the tests still run in `verify` too (they are part
of the count in AGENTS §8). **`assemble`** (the three flavor APKs) and **`device`** run only on a
schedule, a manual dispatch or a tag, and both list `transactions` under `needs:`, so neither a release
build nor a hardware run happens without the atomicity gate.

**`device`** boots one emulator (API 35, `google_apis`, x86_64) with KVM enabled and runs
`scripts/verify_device.sh bazaar --require-device`: install the bazaar debug APK, clear its data,
turn airplane mode on, cold start (timed, seeding), reach `MainActivity`, assert the seeder's own
completion line, sweep logcat for crashes, then cold start again. The `--require-device` flag is what
keeps it honest — the script's laptop behaviour (no device attached = no-op, exit 0) would make a
dead emulator look green, which is the "suite that proves nothing" this project removed once already.
Two limits are deliberate. It is a **launch smoke**, not an instrumented suite (there is still none —
no `androidTest` source set, so `testDebugUnitTest`-style naming traps do not apply here either), and
it does not cover the recogniser, per-screen behaviour, or an upgrade from an installed older build:
those stay on a real phone. On Linux runners the job adds the `/dev/kvm` udev rule the emulator needs;
the action is pinned to the v2 line that runs on Node 24 (v2.38.0), for the same reason every other
action here carries a major newer than its Node 20 release.

## Toolchain facts (verified Oct 2026 — do not "fix" these casually)

- AGP **9.5.0** + Gradle **9.6.0** (AGP 9.5 refuses anything below Gradle 9.6), `compileSdk 37`,
  `minSdk 24`, JDK toolchain 25. AGP 9.5 still bundles Kotlin **2.2.10**, which is why the KSP
  (`2.2.10-2.0.2`) and Compose-compiler (`2.2.10`) pins did not move with it.
- **`gradlew` and `scripts/*.sh` must stay mode `100755` in the git index.** The dev machine is
  Windows with `core.fileMode=false`, so the executable bit is never detected or committed — which
  made every CI run die with **exit code 126** at the first `./gradlew` step (and at `Lint`), while
  all the setup steps passed. Fix with `git update-index --chmod=+x gradlew scripts/install_debug.sh`,
  then check `git ls-files -s gradlew` prints `100755`.
- **Built-in Kotlin** (AGP 9 default): *never* apply `org.jetbrains.kotlin.android`.
- KSP `2.2.10-2.0.2` must match the built-in KGP (2.2.10). AGP itself floors KSP to this version.
- `android.disallowKotlinSourceSets=false` in `gradle.properties` is **required** for KSP's generated
  sources under built-in Kotlin.
- The Compose compiler plugin version **must equal the built-in Kotlin version**
  (`composeCompiler = "2.2.10"` in `gradle/libs.versions.toml`). If you bump AGP, re-check both KSP
  and composeCompiler refs.
- Room needs KSP; Room errors like `[MissingType] ... not all of its dependencies could be resolved`
  almost always mean a **Kotlin compile error elsewhere** (check the sources first, e.g. a doc
  comment containing `/*` opens a nested comment in Kotlin).
- Kotlin block comments **nest**: never write `path/*.ext` inside `/** ... */`.
- **Native payload is ABI-filtered and 16 KB-aligned** (`arm64-v8a`, `armeabi-v7a`, `x86_64`;
  vosk-android 0.3.75). Both are release requirements, not preferences — the measurement table and
  the three-line re-check are in the readiness section above. Removing the `abiFilters` block puts
  ~10 MB of unloadable 32-bit/mips natives back in the APK.
- CI status on `afaa522` (v9) and every recent commit is **green**; the README carries the badge.
