# AGENTS.md — Lingo English Learning App (org.token.english)

> این سند «حقیقت مرجع» مهندسی و نقطهٔ ورود است. هستهٔ یادگیری **آفلاین-محور** است و باید همیشه بدون
> اینترنت کار کند؛ فقط چیزهایی که به **زیرساخت بک‌اند/سرور** نیاز دارند معلق می‌مانند.
>
> قوانین رفتاری (آموزشی، اعتماد، امنیت، گزارش پایان کار) در
> [`docs/master-rules.md`](docs/master-rules.md) است؛ آن سند و این سند مکمل‌اند و هر تعارضشان
> با سه یادداشتِ بالای همان فایل تصمیم‌گیری شده — نه با نادیده گرفتن یکی از دو سند.

## Where the detail lives

The root file is deliberately short; the deep material is in `docs/`:

- [`docs/master-rules.md`](docs/master-rules.md) — the master rules: mission, the education and
  trust bars, the review protocol, the end-of-task report, and the three notes that reconcile it
  with what this repository actually has (no instrumented suite, one rules document rather than
  `docs/ai/`, offline is the normal state rather than an error state).
- [`docs/learner-model.md`](docs/learner-model.md) — engines, the adaptive layer, the remediation
  bar, the three skill tracks.
- [`docs/content-pipeline.md`](docs/content-pipeline.md) — the JSON bundle, `validateContent`,
  every authoring rule; [`docs/CHANGELOG-content.md`](docs/CHANGELOG-content.md) — version history;
  [`docs/curriculum.md`](docs/curriculum.md) — the 180-topic syllabus (30 per level) and which
  topics ship today.
- [`docs/billing.md`](docs/billing.md) — subscription × 3 marketplaces, the companion grant, storefront
  wording; [`docs/connectivity.md`](docs/connectivity.md) — the offline rule and permission tables.
- [`docs/design-direction.md`](docs/design-direction.md) — the Xiaomi-inspired design system (tokens,
  shapes, the soft shadow, the entrance motion) and the sources behind it.
- [`docs/release.md`](docs/release.md) — release ritual and toolchain facts;
  [`docs/release-readiness.md`](docs/release-readiness.md) — what is proven without a device and what
  still needs one, with the evidence each check must produce;
  [`docs/testing.md`](docs/testing.md) — the test inventory, and
  [`docs/testing-history.md`](docs/testing-history.md) — why each test pass exists, pass by pass;
  [`docs/debt.md`](docs/debt.md) — debt.

## Always / Ask first / Never

- **Always:** run the fast gates before calling work done (below); keep the core working offline;
  route English through `EnglishText`/`AnswerField`; add a test with engine logic changes; bump
  `contentVersion` in all five JSON files together on a content change; answer every task in the
  end-of-task report the master rules require
  ([`docs/master-rules.md`](docs/master-rules.md) §16): **Summary**, **Files Changed**, **Problems
  Fixed**, **New Risks**, **Tests**, **Regression Check**, **Remaining Tasks**, **Verification
  Status** — the last one naming each change Verified, Implemented-Not-Verified or Partially
  Implemented, never a guess. A question or a one-line change skips the sections it has nothing to
  say in (saying why in one line) rather than growing eight empty headings; the
  **Verification Status** never drops.
- **Ask first:** anything on the *suspended* list, a new network feature/permission, a schema
  migration, or a product decision (gating, pricing).
- **Never:** commit secrets (`keystore.properties`, `*.jks`); hardcode design tokens; put raw English
  in the RTL layout; `runCatching { }` around a suspend call; apply `org.jetbrains.kotlin.android`;
  re-run a deleted one-shot content batch; add a backend-dependent feature unconfirmed.

## 1. What this project is

An offline-first Android app for Persian speakers learning English (CEFR A1–C2): daily lessons →
exercises → the lesson’s own conversation (which is what opens the next lesson) → spaced-repetition
review → progress. Specs in `files/` are **design intent, not proof**.

## 2. Build & verify

**The everyday loop is tests, not APKs**, and the learning core must work offline:

```bash
./gradlew :app:testBazaarDebugUnitTest   # unit tests + typechecks main sources (the fast gate)
./gradlew validateContent --rerun        # content gate (also runs in preBuild)
./gradlew :app:lintBazaarDebug           # lint (also a CI job)
node scripts/lint_budget.mjs             # the accepted warnings, after a lint run (also in CI)
scripts/install_debug.sh                 # builds+installs only when a device is attached (else no-op)
```

A lint warning is never "just a warning" and never added to `scripts/lint_budget.mjs` to get green:
each accepted one carries its reason there, and the budget fails when a rule appears, grows, or goes
away without the list shrinking (`docs/debt.md` has the decisions).

Release points, the fail-closed gates, the toolchain facts and the CI shape are in
[`docs/release.md`](docs/release.md); the Definition of Done is §9 below. In short, CI runs three
jobs on every push and pull request — **`verify`** (content validation + unit tests + the B-9
`runCatching` grep), **`transactions`** (the atomic-evidence classes, filtered out of the same suite)
and **`lint`** — plus **`assemble`** (the three flavor APKs) and **`device`** (one emulator boot
running `scripts/verify_device.sh bazaar --require-device`: install, airplane mode on, two timed cold
starts, seed line, crash sweep) only on a schedule, a manual dispatch or a tag, after `transactions`.
The `device` job is a launch smoke, not an instrumented suite: it proves the app starts and seeds on
Android, and `--require-device` makes a dead emulator a red job rather than a green no-op.

## 3. Architecture (single module, layered packages)

One Gradle module (`:app`); package boundaries mirror the future multi-module split. Product
flavors (`store` dimension): `bazaar`, `myket`, `googlePlay` — each packages only its own
marketplace billing SDK ([`docs/billing.md`](docs/billing.md)).

```text
org.token.english
├── SplashActivity / MainActivity / EnglishApp   # launch, Compose host, Application
├── navigation/                                  # Routes + NavHost + bottom bar (4 tabs)
├── core/{designsystem,billing,audio,common}     # tokens+components, billing seam, TTS, TimeUtil
├── domain/{model,repository,engine,usecase}/    # PURE KOTLIN — no Android, no Room, no Compose
├── data/{local,content,repository}/             # Room, ContentParser+Seeder, repo impls
├── di/                                          # Manual DI: AppContainer + ViewModelFactories
├── feature/<screen>/                            # Screen + ViewModel (+ UiState/Event) per feature
└── src/{bazaar,myket,googlePlay}/billing/PlatformBillingGateway.kt   # ONE per flavor
```

**Dependency rule (enforced by review, not tooling yet):**

```text
feature → domain (models/usecases) + core/designsystem + core/common + di (factory fn only)
domain  → nothing Android (pure Kotlin only)
data    → domain (implements interfaces) + Room/DataStore
di      → everything (the only place that wires them together)
```

- UI state pattern: `UiState (StateFlow) ← Event ← ViewModel ← UseCase/Repository`. ViewModels never
  touch Room/DataStore directly; composables never contain business logic.
- **DI is manual** (`AppContainer`); Hilt was deliberately skipped under AGP 9 built-in Kotlin.
- **A ViewModel takes only what it uses (B-6), and `feature/` never imports `di/`.** Its constructor
  lists exactly the repositories, use cases, seams and ticks it needs — no `AppContainer`, no service
  locator; `di/ViewModelFactories.kt` is the only `di/` symbol `feature/` may import (`grep
  AppContainer …/feature/` must stay empty); non-zero defaults exist only for ticks.
- Engines are pure and swappable and the adaptive layer is wired to the UI — the full model
  (planner budget, focused sessions, the unified remediation bar, the three skill tracks, the
eight-step guided lesson) is in
  [`docs/learner-model.md`](docs/learner-model.md). The UI never learns how mastery is computed.

## 4. Connectivity — offline-first

The learning core runs from local data and **must keep working with no network**; online features are
allowed, only backend-dependent ones are held back. The offline rule, per-flavor permissions and the
**active / suspended / unblocked** lists are in [`docs/connectivity.md`](docs/connectivity.md). Do
**not** implement anything suspended (AI conversation, sync/auth/backup, content packages, analytics
upload) without confirming first. Billing, and the optional one-time Kitten voice download the learner
starts from Settings, are the only online surfaces ([`docs/billing.md`](docs/billing.md),
[`docs/connectivity.md`](docs/connectivity.md)); the learning path still works with no network at all.

## 5. Content pipeline

Content is **JSON only** under `app/src/main/assets/content/` — new lessons/words/exercises need no
Kotlin; `validateContent` is the gate. Rules live in [`docs/content-pipeline.md`](docs/content-pipeline.md),
version history in [`docs/CHANGELOG-content.md`](docs/CHANGELOG-content.md). After a content edit:
`node scripts/balance_answer_positions.mjs`, then `validateContent` + content tests with `--rerun`.

## 6. Design system rules (from design.md)

- **Never hardcode colors/spacings/radii** — use `MaterialTheme.*`, `LocalAppExtendedColors`,
  `AppSpacing`, `MaterialTheme.shapes`. Root layout is **forced RTL**: all English goes through
  `EnglishText`/`AnswerField` (which re-assert LTR), and feedback is never color-only — always
  icon + text (`CorrectBanner`/`IncorrectBanner`).
- Touch targets ≥ 48dp, primary buttons 48dp high, cards **22dp** radius with the soft shadow and
  pill buttons (see [`docs/design-direction.md`](docs/design-direction.md)), and **cards always span the
  available width** (`AppCard` fills it itself). Streak must never outweigh learning progress.
- **Motion comes from `AppMotion`** (`core/designsystem/Motion.kt`) — a route change, an in-screen step
  and the page reveal read their durations there, never a literal in a feature. The graph declares
  its transitions once on the `NavHost`, so both ends of a move are known: a push/pop slides in the
  direction of travel, a move between two bottom-bar tabs only cross-fades. Inside a screen the next
  step uses `stepChange`/`StepChange` keyed on what changed, and a page's cards share one
  `rememberPageReveal()` clock (`component/Reveal.kt`).
- Every feature screen needs empty/loading/error states; a local failure must never be blamed on the
  network — only a genuinely online action may show a connectivity error.

## 7. Security posture

- `INTERNET` is billing-only today; a new online feature may add permissions, but each must be
documented in [`docs/connectivity.md`](docs/connectivity.md). No secrets in the repo — signing
config and store keys live in untracked `keystore.properties`. Data is non-sensitive learning
progress, unencrypted in app-private storage. If sync ever ships: Network Security Config, a
pinning decision and an ADR first.

## 8. Testing

The fast gate is `./gradlew :app:testBazaarDebugUnitTest` (1093 tests / 116 classes when this was
written; the live numbers are the ones `DocCodeConsistencyTest` enforces). It covers the pure
engines, Room on a real SQLite, every ViewModel and the main screens under Robolectric; the class
inventory and the device passes are in [`docs/testing.md`](docs/testing.md).

**How the suite got here** — every pass that added or repaired a case, and why — is in
[`docs/testing-history.md`](docs/testing-history.md). An engine change still adds a case and
updates the counts the docs quote; that rule did not move.

`DocCodeConsistencyTest` also reads files: it fails when a `ci.yml` job is not named in this file,
`README.md` and `docs/release.md`, and when a job name those docs bold has already been deleted from
`jobs:` — a CI change cannot ship undocumented in either direction. Those docs and `ci.yml` are
inputs of `:app:docGuard`, a filtered run of that one class on the unit-test classpath: a docs edit
re-runs seconds instead of the whole suite, and `check` plus every `test*UnitTest` run the guard, so
no `--rerun` is needed for a doc change. Three cases in that same class pin the guard's own wiring —
the class it filters on, the files it watches, the loud failure when no `test*UnitTest` exists,
and the variant-agnostic attachment — so a guard that would run nothing fails instead of reporting
green. The content assets are not declared inputs and
keep their `--rerun` rule.

## 9. Conventions & Definition of Done

1. Persian UI strings live inline in composables (single-locale MVP; extract to `strings.xml` when
   a second locale lands).
2. Epoch millis (`Long`) for time — `java.time` needs desugaring at minSdk 24.
3. A feature is done when: unit tests pass, `validateContent` passes if content changed, empty/
   loading/error states exist, RTL/LTR verified, no hardcoded tokens, no undocumented permissions,
   the core still works offline, and docs are updated if the architecture changed. Flavor builds are
   checked at release points / `scripts/install_debug.sh` — **not** after every change.
4. **Never `runCatching { }` around a suspend call** (B-9): it swallows `CancellationException`. Use
   `runCatchingCancellable` (`core/common/SafeCatching.kt`). CI greps `feature/` and `domain/` for a
   bare `runCatching {`; a genuinely non-suspend use must say so on the same line with
   `runCatching-ok: <reason>`.
5. **Build-script task actions must not read script-level `val`s** — a top-level `val` in
   `*.gradle.kts` is a script-class member and cannot be serialized by the configuration cache. Copy
   it into a local inside `configureEach { }` first (see the release gates in `app/build.gradle.kts`).

## 10. Known design debt

Accepted trade-offs (session-scoped mastery, the companion key pinned from a sideloaded build, the
removed trial's legacy preference keys, Room migration rules, and more) live in
[`docs/debt.md`](docs/debt.md). Read it first.
