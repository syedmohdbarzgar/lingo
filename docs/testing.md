# Testing

> Moved out of the root `AGENTS.md` (checklist v10). The everyday gate commands are also
> repeated in the root file; this is the full inventory and how the suite is meant to grow.

- **The bundle that reached the phone is the one in the repo (device checks, 2026-12-11).** On the
  Redmi Note 7 (Android 10) the bazaar debug APK was installed over the previous build twice, and each
  start was read from the device: bundle 89 (`seeded v89 in 1640 ms`) and then bundle 90 (`seeded v90
  in 1143 ms`), with `mResumedActivity: org.token.english/.MainActivity` and no lines in `logcat -b
  crash` both times. The database was pulled with `adb exec-out run-as org.token.english cat
  databases/english.db` and read on the host: **198 listening rows, 198 with a `questionFa`, 0 with
  only `yes`/`no`**, and the payloads carry the Persian question and the English answer
  (`b2.leadership.ex.08` → «چقدر مطمئن است که او خبر دارد؟» / `unsure`; `c2.pragmatics.ex.08` → «پاسخ
  صریح گفته شده یا ضمنی؟» / `implicit`). That proves the content arrived; it does **not** prove a
  learner can answer the questions.

- **`ContentRecoveryTest` owns its database name (same pass), and that is setup, not the assertion.**
  The test makes a database path a directory to prove the app survives an unopenable database. It used
  `english.db`, so a real database left in the app's data directory by an earlier run could keep the
  path un-deletable on Windows — the class passed alone and the full suite failed on that setup line
  three times, and lengthening the wait (20 tries, then 200) did not help. `AppContainer` now takes
  `databaseName` (defaulted to `DATABASE_NAME`, so the app is unchanged) and the test passes a fresh
  name per run; the assertion and the repair half are untouched. Measured after the change: full
  suite green.

- **Design audit fixes (design-audit pass).** Ten screen faults from a design review, where testable
  pinned by unit and screen cases: (1) Home's free-access banner was a full-width brand-blue card
  above «برنامهٔ امروز» — now one quiet status line with a check mark and no store link, and both
  Home banners sit inside the page's `StaggeredReveal` order; (2) the practice verdict sat inside
  the option card like a fifth choice and «ادامه» floated mid-screen — the verdict is drawn below
  the card under its own heading, «ادامه» is pinned in `StageFooter` like a teaching step, and the
  correct option's border is the success colour, not the accent blue; (3) accessibility —
  `FeedbackSurface` carries `liveRegion = Polite` (+ merged descendants), `SectionHeader` carries
  `heading()`, `ExerciseOption` is a `Role.RadioButton` with `selected` set; (4) all UI numbers now
  render as Persian digits through `BidiText` (`bidiNumber` maps 0–9 to ۰–۹; the practice prompt and
  writing criteria stop interpolating raw `Int`s), pinned by a new `DailyGoalCopyTest` case that
  rejects any ASCII digit from every helper; (5) Home's daily-goal card lost the duplicate
  `AppLinearProgress` (the ring stays) and the conversation, skills and feedback cards fold behind
  «بیشتر: مکالمه، مهارت‌ها و نظر شما» (new `ScreenSmokeTest` case); (6) Review, Vocabulary and
  Progress top bars carry the settings icon, wired through `AppNavGraph`; (7) Settings keeps
  «اشتراک» first and links to a new `SoundScreen` («صدا و گفتار») that owns the pronunciation
  switch, pace and engine list (new `ScreenSmokeTest` case; the old Settings case now also pins
  that «موتور صدا» is absent there); (8) the dead orange `Xiao*` palette is gone from `Color.kt`,
  the theme parent is `Theme.Material3.DayNight.NoActionBar`, and the fixed `statusBarColor` is
  removed from both `themes.xml` files (edge-to-edge already paints the bars); (9) the plan's
  action labels became `TagChip`s — tinted container, content colour and icon per action type;
  (10) the paywall artwork veil dropped from 62% to 32% (the free offer was already above the
  plans). Not covered: no device or screenshot check ran, so contrast, spacing and the collapsed
  Home layout are unverified pixels.

- **Release-only guards and store timeouts (release-guards pass).** Three things no debug build can
  show, pinned by the new `ReleaseKeepRulesTest` (three cases). (1) `src/main/keepRules/rules.keep`
  was still the stock Android Studio template while the release enables R8: Vosk, JNA and ONNX
  Runtime load their classes by name from JNI, so the file now keeps `com.sun.jna.**`,
  `org.vosk.**` and `ai.onnxruntime.**` whole. (2) Every store call except checkout is bounded by
  `STORE_CALL_TIMEOUT_MS` (15 s) in all three flavor gateways — `initialize`, `fetchPlans` and
  `checkSubscription` — because a store service that binds and never answers left the paywall on
  its spinner forever; a timeout reads as unreachable (`initialize` false, `fetchPlans`
  «فروشگاه به موقع پاسخ نداد», `checkSubscription` keeps the local mirror); `purchase()` stays
  unbounded. (3) The Myket gateway no longer consumes owned purchases before checkout — that
  deleted a running period's only reinstall-proof receipt even when checkout was cancelled; now
  only an **expired** receipt is consumed, and only after a successful purchase. Checked against
  the Myket AAR with `javap`: `IabHelper` 1.19 has no `handleActivityResult` (checkout returns
  through the SDK's own `ProxyBillingActivity` / `IABReceiver`), so `MainActivity` gains no
  override. Also `EnglishApp` now reschedules the daily reminder only when its own flag/hour
  change (`distinctUntilChanged`) instead of on every settings write. Not covered here: the
  unsigned release APK is packaged but **not installed or run on a device** (a speaking take and
  one Kitten voice are the checks that prove the keep rules), no real Myket purchase yet,
  rotation during a Bazaar checkout is unproven, and wall-clock tampering is still accepted.

- **The shell's back stack and the offer's states (navigation pass).** Three faults in `AppNavGraph`
  and the paywall, pinned on a real `NavHostController` by the new `AppNavigationTest` (three cases)
  and on the screens by `ScreenSmokeTest` (four new cases) — the shell's moves now live in
  `AppNavigation`, which the graph and the test both call. (1) A locked redirect sat on top of the
  locked screen, so Back closed the paywall onto the screen the gate sent straight back to;
  `redirectToPaywall` pops the locked screen, and a `BackHandler` on a locked paywall is the same
  act as ✕. (2) Tabs pushed with `launchSingleTop` and `restoreState` but no `popUpTo(HOME)` with
  `saveState`, so each tab piled up and Review's «خانه» pushed a second Home; `openTab` keeps one
  Home root, and Home/Settings/Review moves carry `launchSingleTop`. (3) A locked tab tap now goes
  to the paywall before the tab loads. The offer side: `accessKnown` (in `PaywallUiState`,
  `HomeUiState`, `SettingsUiState`) waits for the stored record and the companion lookup — before
  it, the LOCKED/ABSENT defaults made `CompanionOffer.isOffered` true for every learner; the
  paywall's free card stands above the plans, closes itself when the grant unlocks the app, hands
  back to Home only when the store confirms the purchase, and Home's card downloads directly
  («دریافت از کافه بازار») with «مشاهدهٔ اشتراک» as the second choice. `myket` now declares
  `EXTERNAL_COMPANION_OFFER = false` (Zaribar has no verified Myket listing; the link opens
  Bazaar), and `PlayStoreLinkGateTest` holds the split. Pinned by: `AppNavigationTest` (tab stack,
  Back on a locked paywall, no offer for a known subscriber), `ScreenSmokeTest` (the offer waits
  for the record, a subscriber sees no offer on the paywall or Home, the paywall closes itself on
  the companion grant), `PaywallViewModelTest` (access unknown until the record; an unconfirmed
  purchase stays open with a message) and `HomeViewModelTest` (access unknown until the record).
  Not covered: the Myket flavor itself is not built or driven here; whether a device's system
  Back reaches the paywall's `BackHandler` is not observed on a phone.

- **A dialogue's turn count is held to its level's band (dialogue-length pass).** Every lesson's
  conversation already matched the docs — A1 exactly four turns, A2–C2 five or six (1052 turns in
  192 lessons) — but `validateContent` and `DialogueContentTest` only refused a lesson below four,
  so a fifth A1 turn or a seventh A2 turn would have passed. `ContentValidator` now reads the
  lesson's level and fails a count outside its band, and `DialogueContentTest`'s case checks the
  same band against the shipped bundle. Two `ContentValidationTest` fixtures pin the gate: an A1
  lesson with a fifth turn, and an A2 lesson with four or seven turns beside a five-turn bundle
  that passes. Not asserted: the quality of a turn's English, which no gate can read.

- **A Persian keyboard answers a number question (digit-folding pass).** The comprehension items
  (bundle 84–90) often ask for one number, and `AnswerChecker.normalize` only knew ASCII digits — so a
  learner typing «۹» on a Persian keyboard, or «٩» on an Arabic one, was marked wrong for a correct
  answer. Both ranges fold to ASCII before any other rule, so `۹` reaches the existing `9 → nine`
  step. `AnswerCheckerTest` pins `۹ → nine`, `١٢ → twelve`, `۲۶ → twenty six`, a right answer counted
  and a neighbouring wrong digit not. What is not covered: the Persian *word* «نُه» is not an answer —
  the field asks for the number.

- **A compound number reads as its words (compound-number pass).** The digit table stopped at 20 and the
  tens, so `26` stayed a digit run: the alphabet item accepted `twenty-six`, `twenty six` and `26`, but
  every other number item accepted only the words — a learner who typed the number was graded wrong for
  a correct answer. `26` now folds to `twenty six` (0–99 built from the unit and tens lists), and a
  hyphen between a tens word and a unit folds to the space the table writes, so `26` ≡ `twenty-six` ≡
  `twenty six`. Only that compound is folded: `decision-making` keeps its hyphen. The new
  `AnswerCheckerTest` case pins both directions and the Persian `۲۶`; `100` still stays a digit run.

- **A listening question that accepts the transcript is refused (listening-comprehension pass)** is
  pinned in `ContentValidationTest` (three new cases: the gate's two sides, and the bundle's own
  numbers) and in `docs/CHANGELOG-content.md` for the bundle bump. The rule: a listening item with a
  `questionFa` is **comprehension**, and its `accepted` must not contain the spoken line — otherwise a
  learner who understood nothing types the line back and the app records understanding. The other
  side is unchanged: an item with no question is a dictation and must still accept its own text (the
  Phase-3 rule). The same case also refuses a comprehension item that accepts **only** `yes`/`no`,
  because a coin flip passes half of the guesses (the 14 that did this became fact questions in
  bundle 90). It pins what the docs quote — **198 comprehension items, 0 dictations** (A1–B2 in
  bundles 84–87, C1 in 88, C2 in 89) — so a new item in dictation shape fails the same run instead of
  shipping. What is
  **not asserted**: the two screens' wording («گوش کن و پاسخ بده» and the question above the answer
  field), which is Compose text, and the first human pass through the two rewritten items.

- **The download page and the host rule agree (page-load pass)** is pinned in `KittenCatalogTest`
  (one new case). The rule: the screen loads `variant.pageUrl` itself, and `KittenDownloadHost`
  guarded only *navigations* after that load — so a catalog entry on another host would have opened
  in the WebView while every tap inside it was refused. The case asserts every `pageUrl` passes
  `allows`, and that a foreign host still fails, so neither side can drift. The other half of the
  pass — `onReceivedError` giving a failed page one sentence and a reload, and «بستن صفحهٔ دانلود» —
  is **not asserted**: it is WebView state, and forcing the error needs the host taken down.

- **The stored voice can name itself (installed-variant pass)** is pinned in `KittenVoiceStoreTest`
  (one new case) and `KittenCatalogTest` (one new case). The rule: an unpacked model has no file left
  to measure, so `KittenVoiceStore.installedArchive()` reads the archive marker, and
  `KittenCatalog.variantFor(digest)` maps that digest to the entry it belongs to. Before it, the
  screen could say «مدلی هست» but not which: with Pico installed and Nano selected, the status said
  «مدلی روی گوشی نیست» while 15 MB sat in the folder. An unknown digest (an older build, a re-packaged
  drive file) is **null, not a guess**, and both suites pin that. The two sentences the screen draws
  from it — «نسخهٔ دیگری روی گوشی است» and the variant's label — are **not asserted**.

- **A phone with no voice knows it (no-voice pass)** is pinned in `TtsEnginePlanTest` (three new
  cases, one old case extended). The rule: `speaksToday` is true when any engine is playable,
  `speaksAfterDownload` is true when a download would end in speech — **only Kitten**, because Phonon
  is downloadable and still silent — and `hasNoPath` is the phone that has neither. The cases are the
  two devices this exists for: a Huawei on Android 10 (no Google engine, 1.5 GB, no ARMv8.2) has no
  voice today **and** no download that adds one, while the same phone on Android 12 gets a voice from
  one download; a phone that already speaks needs no path out. The Settings banner that reads these
  flags is **not asserted** — Compose text, and the phone cannot take injected taps on this build.

- **A voice's storage is counted from the files (voice-storage pass)** is pinned in
  `KittenVoiceStoreTest` (one new case). The rule: `totalBytes()` sums what is on disk — an installed
  model, a leftover `.part`, a stale identity — because the learner compares that number against free
  space, and a manifest's total would report 0 bytes while 30 MB sat in the folder. The case covers
  the three states: nothing stored (0), a model on disk (its size), a leftover temporary file (size +
  16), and a delete (back to 0). The screen half of the same pass — a confirm before «حذف مدل», the
  storage line, and a read on open — is **not asserted**: it is Compose state, and the phone cannot
  take injected taps on this build.

- **The swallowed plan refresh is policy, not oversight (plan-failure audit) — no test, no change.**
  `refreshAdaptivePlan()` swallows a failing `getTodayPlan` (`getOrNull() ?: return@launch`), which
  reads like the fault every other Home read avoids. It is not one: the base plan is built in
  `rebuild()` from reads that Home already guards with `catchLoadFailure`, so a failing read still
  reaches the error card from the path that matters, and what the failed call costs is the planner's
  ordering and its reasons. `GetTodayPlanUseCase` takes the same stance for the miss mix in as many
  words («a hint must not turn Home into an error screen»). A fix that routed this into
  `onLoadFailure` was written, tested and **reverted**: Home always holds a plan by then, the branch
  was dead, and the `HomeViewModelTest` case written for it could not make it fail. Recorded so the
  next reader does not re-open it — an audit can be the thing that is wrong.

- **Shipped code holds no force-unwrap (force-unwrap pass)** is pinned in `DocCodeConsistencyTest`
  (one new case). The rule: `app/src/main` contains no `!!`. Both that existed were *guarded* — one in
  a `when` condition three lines above the tap handler that used it (`HomeScreen`'s retest button),
  one behind a `filter { it.level != null }` (`DifficultyAudit`'s per-band report) — and that is the
  shape that rots: the guard and the use are edited on different lines, and the compiler stops helping
  at the lambda boundary. Each is now a bound local, so the value cannot go null between the check and
  the use. The gate strips comments and string literals before matching, so a `!!` in prose is not a
  finding, and it reads the shipped tree only — test code may keep one where a fake asserts a shape.
  What is not covered: a nullable value read without an assertion is still a `?.`/`?:` decision each
  author makes; this gate forbids the crash, not every questionable default.

- **Settings waits for its own record (settings-loading pass)** is pinned in `SettingsViewModelTest`
  (two new cases) and one `ScreenSmokeTest` case. The rule: `SettingsUiState.isReady` is true only once the record has arrived and
  the read did not fail, and the screen draws nothing before that. It used to guard `loadFailed`
  alone, so a cold open drew a full page of *defaults* — level A1, reminder 19:00, sound on, the
  default pace — and replaced them when the read landed: the same fault the failure branch exists to
  avoid, one step earlier. The two cases pin the state the screen may draw (loading and a null record
  is not ready; a failed read is not ready and says why) and   the ViewModel's own transitions. The screen half followed in the next pass: `SettingsScreen` gained
  the `vm` seam Home, Lesson and Review already had, and one `ScreenSmokeTest` case holds the read
  with `FakeSettingsRepository.settingsGate` to see both states — «در حال خواندن تنظیمات…» on screen
  and «سطح یادگیری» absent, then the body after the gate opens. What is still not covered: the flash
  itself is too short to photograph, so the proof is the guard and these two states, not a recording
  of the transition between them.

- **The greeting knows where night starts (greeting pass)** is pinned in `TimeUtilTest` (two new
  cases). The rule: `TimeUtil.greetingFa(hourOfDay)` answers «صبح بخیر» from 05:00, «عصر بخیر» from
  12:00 and «شب بخیر» from 18:00 *and* for 00:00–04:59. Reported from the phone at 12:30 AM: the top
  bar said «صبح بخیر» while the status bar beside it said ۱۲:۳۰, because the old inline `hour < 12`
  read "before noon is morning" and midnight is before noon. The function is pure and takes the hour
  as an argument, which is the point: the greeting had no test at all when it could only read the
  clock itself. Hours outside `0..23` are folded (`Math.floorMod`) rather than trusted. What is not
  covered: the string on the rendered top bar — the JVM proves the choice, not the pixels; and the
  text is recomputed when Home rebuilds, so an app left open across midnight keeps the old greeting
  until the next rebuild (the 60-second ticks that rebuild Home make that a minute, not a session).

- **The gate decides only on both current answers (gate-waits pass)** is pinned in `LockGateTest`
  (four cases, three of them new). The rule: `LockGate.locked(accessLevel, companionKnown)` is true
  only once the companion lookup has answered, and the answer it uses must be the current one. Found
  on the Redmi (2026-12-09) from the gate's own line: every launch of an install whose paywall said
  «اشتراک رایگان زریبار» logged `exempt` and then `paywall` 186 ms later. Two causes, both fixed and
  both needed — a pending answer (its flow starts `false`, which reads as «no companion»;
  `AppContainer.companionResolved` is set at the end of `refreshCompanionInstalled` on the success
  *and* the failure path, so a throwing lookup locks the app as before instead of holding it open),
  and a *stale* answer (`container.companionInstalled` is a `stateIn(WhileSubscribed)` wrapper whose
  mapper only runs once a collector arrives, so it still said `false` after the lookup had answered;
  the graph reads `container.companionStatus` now). The proof that the first half alone was not
  enough is the device's own next line: `paywall (redirected)` — which is why `LockGate.describe`
  now names the redirect instead of saying `paywall` for both a redirect and a deliberate visit. The
  accepted cost: a genuinely locked install reaches its paywall a few tens of milliseconds later.
  What is not covered: the JVM proves the decision, not the timing — `PackageManagerCompanionDetector`
  needs a device, and the fix was read there: after both halves the phone logs `exempt` then
  `content`, and Home shows the «اشتراک رایگان فعال است» banner with no paywall over it.

- **Every suite is named, and nothing is a placeholder (suite-inventory pass)** is pinned in
  `DocCodeConsistencyTest` (one new case). The rule: a `*Test.kt` class that no doc names is a suite
  whose reason was never written down. The one that made it visible was the Android template's own
  leftover — `ExampleUnitTest`, `assertEquals(4, 2 + 2)` — which counted as a class in every number
  these docs quote while asserting nothing about this app; it is **deleted** (the same stance that
  removed the template's instrumented suite rather than keep a false signal), and the twelve real
  suites whose reason lived only inside a group paragraph are now named here, one line each:
  `AnswerCheckerTest` (the near-miss hint is a *spelling* signal, so a plain blank never reaches
  ALMOST), `CaptureTeardownTest` (the `onDestroy` × capture-thread race over the model's last
  session), `EndOfTakePolicyTest` (the end-of-take numbers a learner feels — too early clips, too late
  hangs), `ExplanationCoverageTest` (grammar and blank items must explain a miss), `KittenDownloadHostTest`
  (what the third-party download page may navigate to), `LearningStagePlanTest` (the guided lesson's
  eight stages, completion that opening a screen cannot fake), `ListeningCardTest` (the listening
  card's three obligations on the rendered surface), `ModelOwnershipTest` (the ordering rules behind
  the recogniser model's memory), `ScorePlacementTest` (the placement walk: the six-of-six climb, the
  band that stops it, the early stop that never inflates the level), `TtsVoiceFaultTest` (a voice
  that says «آماده» and then says nothing), `VoiceRequestTest` (newest sentence wins, a stop cancels a
  synthesis in flight) and `VoskLifecycleTest` (when the ~105 MB model is freed). The gate reads the
  file names: a class in neither this file nor `docs/testing-history.md` fails the fast gate and the
  fix is one line here, and the scan fails loudly when it finds implausibly few classes, so a broken
  reader cannot pass by finding nothing. What is not covered: *naming* is what is checked — a line
  that names a class without saying why still passes, so the reasons stay a review obligation.

- **A session's question count is live, and says why (count-integrity pass)** is pinned in
  `ReviewViewModelTest` (three cases). The rule: grading a card «دوباره» appends it to the queue
  (`MAX_IN_SESSION_REQUEUES` = 2 per card), so `ReviewUiState.total` grows after `Start` — on the
  phone the list promised «۱۱ پرسش» and the ninth card read «مورد ۹ از ۱۵». `requeuedCount` is how
  many of those extra questions exist: the summary says an AGAIN card comes back in the same
  sitting, and the progress line names them («۲ دوباره در راه»). Tests: a re-asked card grows the
  total by exactly the re-asks, a card is re-asked at most twice however often it is graded
  again, and the list's count already includes the **second** shape a due node's block asks
  (`MAX_CARDS_PER_NODE`) — three due nodes at two shapes each plus the word card is the same
  seven questions before and after `Start`, so the list cannot under-promise. What is not covered: the screen's two strings themselves (the JVM suite has no Compose
  assertion here), so the wording is held by review, the arithmetic by the tests.
- **A written text's miss names the criterion it left open (writing-report pass)** is pinned in
  `WritingExerciseTest` (four cases) and `ScreenSmokeTest` (one case: the prompt lists the criteria,
  and a short text without its structures shows the word floor and the unused-structure lines while
  the sentence floor it met stays out). The rule: `AnswerChecker.writingReport` returns the same check
  as `writingMatches`, criterion by criterion — word count against `minWords`, sentence count against
  `minSentences`, and the anchors that do not appear — and `ExercisePrompt` now lists the word floor
  and the required structures before the learner types. After a miss, `WritingCriteria` names each
  open criterion (a word floor, a sentence floor, an unused structure) beside the exemplar, on the
  lesson step and on a review node card. What is not covered: it is still a shape report — it does
  not judge meaning, and the Persian strings it renders are held by review, not by a Compose test.
- **A written text's pass is a shape claim, not a judged answer (shape-only-verdict pass)** is pinned
  in `WritingExerciseTest` (one case), `LessonViewModelTest` (two) and `ReviewViewModelTest` (one).
  The rule: `AnswerChecker.writingStructuralOnly` is true when the text meets its floors and anchors
  but is not an authored exemplar, `ExerciseOutcome.structureOnly` carries it, and
  `SubmitExerciseUseCase` returns before the day's claim, the skill meter and the node write — the step
  still advances and both surfaces show a neutral «ساختار درست است — محتوا داوری نشده» banner with the
  exemplar. What is not covered: nothing compares the prose to the prompt, so the verdict is honest
  about *not* checking content rather than checking it; a writing answer now writes no evidence at all,
  so `WRITING_TEXT` can never be confirmed through a lesson step or a review card in this build — the
  format stays credited only by the lesson attempt log and the authored content tests.

- **The review due list says how bounded it is (bounded-block pass)** is pinned in `FocusPlanTest`
  (two cases) and `ReviewViewModelTest` (two cases). The rule: the screen shows `DEFAULT_LIMIT` = 3
  nodes drawn from at most `MAX_PROBES` = 8 probes, so the queue carries `dueTotal` (all due and
  unsecured nodes), `drillableTotal` (probes the focused drill can serve), `hidden` and `beyondProbe`
  — the numbers the summary prints as «N گره از M گرهٔ سررسید» and the done screen uses to name the
  work a finished block left. Question counts are separate from node counts (`nodeCardNodes`), because
  one node's block can ask two shapes. `ReviewEvent.ShowDue` re-reads the graph, so "nothing is due"
  after a session is a fresh answer, not the load-time snapshot. What is not covered: the strings are
  rendered, not read — no compose test asserts the Persian copy of the cap or of the remaining-work
  line, only the state the copy is built from; and `beyondProbe` counts due nodes the window never
  probed, so it can include one whose drill would be refused (the next read resolves that).

- **A writing exemplar must be shaped like the answer it grades (exemplar-shape pass)** is pinned in
  `ContentValidationTest` (three fixtures) and `WritingContentTest` (one case over the shipped
  bundle). The rule: every accepted text of a `writing` item must contain each `mustUse` anchor
  contiguously and in authored order — the grader compares adjacency, so `was … collected` is a miss
  for the anchor `was collected`, and a model that separates them teaches the mistake. The check sits
  in `ContentValidator` next to the existing word/sentence floors, because a model under the bar it is
  shown against is feedback that contradicts the grade. `WritingContentTest` calls
  `AnswerChecker.writingMatches` directly (now `internal`) instead of `grade`, since the exact-accepted
  shortcut makes any exemplar pass by equalling itself. What is not covered: contractions written two
  ways across anchor and exemplar (`didn't` vs `did not`) — the gate compares one normalised spelling
  and will ask the author to align them, while the grader would accept either; and the `buildSrc`
  mirror of the word-sequence rule is only held equal by these two tests, not by a shared import.

- **A node card's evidence names its node (node-evidence pass)** is pinned in `EvidenceTransactionTest`
  (four cases on real Room), `NodeCardTest` (one) and `ReviewViewModelTest` (assertions inside the
  existing session case). The rules: a targeted write credits `targetItemId` and nothing else (two
  vocabulary nodes in one lesson, only the asked-for one moves); a null target keeps the lesson-wide
  credit (both nodes move), which is right for a lesson step and wrong for a card; a failing meter
  rolls back the day's claim and the node together, proven by re-claiming the same exercise
  afterwards; and a committed card spends the claim, moves the node and writes the meter. The
  ViewModel half: the card passes `card.itemId` as the target and opens exactly one transaction
  beyond the word card's own. `NodeCardTest` also pins that two due nodes of one lesson never
  receive the same question — the claim accepts one answer per exercise, so a duplicate card could
  not count. What is not covered: `RemediationEngine.evidenceCovers()`'s own use of the broad
  `KnowledgeEvidence.itemsFor` mapping (unchanged; it decides which lessons a remediation offers, not
  which node one answer credits).

- **A reset take cannot open the microphone (take-cancellation pass)** is pinned in
  `TakeWindowTest` (ten cases, two of them new). The rule: `TakeWindow.mayOpenMic` answers from
  *three* facts — the take is still active, it is the one this window tracks, and the screen epoch it
  began under is unchanged — because `active` survives `SpeechBus.reset()` and the old two-part rule
  let a take whose screen had left open `AudioRecord` and publish «listening» over the blanked state.
  The new cases: a reset while the model is loading refuses the mic *without* a stop having arrived,
  and a late failure of an abandoned take publishes nothing while a take begun on the live screen
  still does. The service half — every pre-capture emission through `publishFor(take)`, a final gate
  before `isListening = true`, and teardown for the newest take even when its screen is gone — is read
  in code and exercised on a device: `SpeechRecognitionService` is a Service, and the JVM cannot open
  `AudioRecord`.

- **The questions behind the miss mix (recent-misses pass)** is pinned in `RecentMissesTest` (five
  cases) and `ProgressViewModelTest` (two). The engine: only misses reach the list (a later correct
  answer does not erase the row), a question missed three times is **one** row carrying `misses = 3`
  at its newest time, the list stops at its limit with the newest kept, a question or a lesson the
  bundle no longer ships is dropped rather than shown as an id nobody can recognise, and the row
  takes the taxonomy's category and the authored answer (`live` for a blank, the spoken line for a
  listening item). The screen: the row reaches the state with its lesson's Persian title, and an
  empty log yields an empty list — never a placeholder row — because the card is hidden when it is
  empty. What is not covered: the row's «تمرین» navigation (a `NavHost` callback, like every other
  screen's) and the card's look.

- **A due node's listening question (listening-card pass)** is pinned in `NodeCardTest` (two of its
  cases) and `ReviewViewModelTest` (one). The picker: a `listening` item is askable — the review card
  plays its audio — and a node whose mask already holds choice and blank but not the sound is served
  **that** item, which is the shape it could not add by review before; a `speaking` item is still
  refused, because a take needs a microphone the review screen does not open. The session's half:
  nothing is spoken before the learner taps, the tap asks the `AudioPlayer` for the item's own line
  (`FakeAudioPlayer.spoken`), a finished line does not leave the card stuck in `isPlayingNodeAudio`,
  and the typed transcript is graded and credits `LISTENING`. What is **not** covered here is the
  sound itself: `TtsAudioPlayer` and the engine's availability are device checks, and the card's
  fallback (`nodeAudioAvailable == false` → the transcript, no play button) is read in code and on a
  device, never in the JVM suite.

- **The speaking pace is a setting (speech-pace pass)** is pinned in `SpeechPaceTest` (four
  cases) and `SettingsViewModelTest` (one). The value: `SpeechPace.DEFAULT` is 0.75 — the rate the
  app shipped at, so an upgrade sounds exactly as it did — the three steps ascend and the slowest
  never falls below ~0.6, where most engines start slurring, and the fast end is the engine's own
  1.0. Reading it: a stored name is honoured while a missing value (a fresh install) and an unknown
  one (a bad record) both fall back to the default, and a settings record written before the
  setting existed parses to 0.75 without a migration. The ViewModel's half is the wiring — the
  choice is persisted and rendered — while the player applying it to the engine is a device check,
  because `TtsAudioPlayer` talks to Android's TTS from `Script::verify_device.sh`'s manual list, not
  from the JVM.

- **The graph's own questions in the review session (graph-card pass, block pass)** is pinned in
  `NodeCardTest` (seven cases) and `ReviewViewModelTest` (three more). The picker: one question per
  exercise shape the node has **not** been confirmed in (a node proven only in a choice is asked its
  blank), two missing shapes are both asked and a third is left to the drill
  (`NodeCardPicker.MAX_CARDS_PER_NODE`), a fully confirmed node is asked one authored question
  instead of none, a listening or speaking item is never a card (the review surface has neither
  audio nor a microphone, so such a card could not be answered), and a due node with nothing
  askable yields no card at all rather than a dead one. The block's construction is tested too — one
  card per missing shape, all belonging to the node whose schedule is due and to the lesson that
  teaches it, in the order the lesson authored them. The session's half: the node card
  is asked **after** the word cards (finishing the queue no longer ends the session), a correct
  answer credits the node through `SubmitExerciseUseCase` with the format it was asked in and takes
  the day's claim (so a repeat is not new evidence), a wrong answer names the authored answer and
  still moves the graph, and a node missing two shapes is asked both before the session ends — the
  second card is the same node, not a second one.

- **The evidence rule (Phase 1)** is pinned in two new classes. `EvidenceRuleTest`: one answer per
  exercise per day moves the model — a repeat writes nothing (neither the skill meter nor the
  graph), a *different* exercise in the same shape still counts (a remediation block's questions are
  not taps), the same exercise the next day counts again, a corrected miss counts while a miss after
  a hit does not punish twice, a fresh use case over the same stored claim writes nothing (so a
  restart cannot re-earn it), and a `sentence_production` credits `WRITING` alongside its own skill
  while a multiple choice never does. `LessonMasteryTest`: finished steps are not mastery —
  not-started versus in-progress, completed versus mastered, one weak node holding a lesson back, a
  lesson the graph does not know that can never be mastered, and a mastered count that can never
  exceed the completed one. `ProgressViewModelTest` adds the same distinction through the real
  ViewModel, `ConversationPracticeViewModelTest` adds the spoken-versus-typed routing plus the
  retry/unheard cases, and `DatabaseUpgradeTest` expects `question_attempt` and `lesson_attempt`
  among the tables a v1 install gains (empty) and `lesson_state.stageCompletedAt` to arrive as `''`
  for a lesson finished before the column existed, so the `8->9` step is executed against real
  SQLite like every other.

- **Learning persistence (Phase 2)** is pinned in `LearningPersistenceTest`: the pure rule first
  (`StageResume` resumes on the first question with no recorded answer, a fully answered step stays
  on its last question instead of running past the end, an empty step has nowhere to resume), then
  the wiring — a half-done step reopens on the unanswered question even when the saved cursor points
  at the first one, a lesson with no recorded answers keeps its saved cursor, an answer recorded
  under another step cannot move this step's cursor, every graded answer is appended with its step,
  answer text and verdict (a miss stays a miss), finishing a step stamps the time and the stamp
  survives a restart, and revisiting a finished step does not rewrite when it was finished.
- **One graded result is one transaction (checklist 0.1)** is pinned on real Room, not on a fake:
  `AnswerTransactionTest` (Robolectric, in-memory database) writes the production shape of an answer —
  the graded exercise plus its history row — inside `ProgressRepository.inTransaction`, throws at the
  worst moment (both writes done, nothing committed) and asserts that all four tables are back to
  empty: no `lesson_attempt`, no `knowledge_state`, no `skill_mastery`, and the day's claim still
  unspent, so the question is unanswered rather than half-recorded. Two more cases keep the happy
  path honest (everything lands together, and a repeated answer adds history while crediting the
  model once). The test was checked against its own regression: dropping the transaction makes the
  rollback case fail. `LessonViewModelTest` adds the wiring — the session submits an answer inside
  exactly one transaction, and a transaction that cannot open still produces a verdict with nothing
  written, instead of swallowing the tap.
  `EvidenceTransactionTest` covers the other two graded results the same way: a **review grade**
  (schedule, attempt log, skill meter) and a **conversation turn** (day's claim, graph, track) each
  roll back whole — the card keeps its old due date and repetition count, the turn stays unclaimed so
  the learner can answer it again, and neither meter moved — with the committed counterparts pinning
  that all three rows do land together. A third case covers the dialogue's **finished mark** (Room
  v10): when the *final* turn's last write dies, `conversation_done` stays empty, so the gate cannot
  ask the learner to sit through an exchange every turn of which was already credited; the committed
  turn writes the mark in that same transaction.
  `LessonCompletionTransactionTest` does the same for **finishing a lesson** (completion stamp,
  the lesson's words entering the review queue, cursor reset): a failing last write leaves the
  lesson unfinished at its old cursor with no card queued, and `PlacementSeedTransactionTest` for
  the **placement test**, whose answers fold into the skill meters — a crash on the third answer
  leaves no meter seeded at all, where a partial seed used to describe a learner the test never
  measured. Both newer classes inject the crash as a
  failing *last* write inside the use case's own transaction (a decorated repository), so what rolls
  the earlier rows back is the production code, not a transaction opened by the test. Neutering
  `inTransaction` fails all four rollback cases (lesson answer, review, turn, completion), so they
  cannot pass by accident. `TransactionCoverageTest` keeps the rule from decaying: it reads the
  repository interfaces for every non-read `suspend fun`, scans `domain/usecase/` for classes that
  call two or more of them, and fails unless each one either wraps the writes in `inTransaction` or
  is registered as caller-wrapped with a reason (`SubmitExerciseUseCase`, whose transaction the
  lesson session opens around the answer's history). A rename of a registered use case fails too, so
  coverage cannot vanish silently, and the behaviour check invokes each owner through a
  transaction-counting repository to prove it really opens exactly one. Both halves were checked
  against a real regression: removing `inTransaction` from a registered use case and adding an
  unregistered multi-write class each fail the class.
- **Content recovery paths (checklist P1).** The seeding path is covered from both ends.
  `ContentSeederTest` holds the failure modes that happen *around* the bundle write: an asset that
  cannot be read writes nothing and stamps no version; a malformed asset (`[]` where the parser wants
  the bundle object) reaches the caller instead of becoming a silent empty bundle; and a crash
  **between** the committed content transaction and its stamp leaves a complete bundle with the old
  version, so the next run finishes the job by replacing, never by appending. The partial-write case
  belongs to the `@Transaction` on `ContentDao.replaceContent`, which Room enforces, not to a fake.
  The outermost failure — **the database file itself cannot be opened** — is `ContentRecoveryTest`
  (Robolectric): the path is made unusable, `AppContainer.seedContent()` returns `false`, and
  `contentStatus` ends at `FAILED` rather than in `LOADING`, so no screen can wait forever on a
  bundle that will never arrive. The test asserts the bundled assets *are* readable first, so it
  cannot pass because of an asset read instead. The failure is classified
  (`ContentFailure.DATABASE_UNREADABLE`) and a retry is pinned to fail the same way — the app never
  replaces a learner's file by itself. Then the repair is proven end to end: the file is moved into
  `noBackupFilesDir/corrupt-database/` (kept, not deleted), the database path is free, and a *second*
  `AppContainer` — the one the restart builds — seeds to `READY`, which is what makes the rebuild a
  way out rather than a second dead end. Robolectric cannot reproduce a genuinely corrupt SQLite
  *file* — a garbage `english.db` was opened as a fresh database there — so the test uses a path
  SQLite cannot open at all; both end at the same `FAILED`, but only a device can produce the real
  corruption.
  Home's half is `HomeViewModelTest` (three cases): the rebuild is offered only when the reason is
  the database and Home has no lessons to show, a successful move restarts the process, and a move
  that moved nothing leaves the button offered, the app running and `repairFailed` set. One
  `ScreenSmokeTest` case pins the copy and the confirmation: the action appears for
  `DATABASE_UNREADABLE`, tapping it opens «پایگاه داده از نو ساخته شود؟», and «انصراف» restarts nothing.
- Unit tests (JUnit, run with `./gradlew :app:testBazaarDebugUnitTest`, 1066 tests / 115 classes as of
  the force-unwrap, settings-loading, greeting, gate-waits and suite-inventory passes named in the
  first five bullets — before them the backup-contract pass,
  whose new class `BackupContractTest` (five cases) reads the two backup
  rule files and the manifest as text and pins what a restore is allowed to carry: the database is
  **not** excluded, `datastore/` is excluded in all three contexts (API ≤ 30 rules, API 31+ cloud
  backup, device-to-device transfer), `vosk/` and `voices/` are excluded everywhere so a model can
  never cancel the 25 MB backup it sits inside, both rule files are actually referenced from the
  application element with `allowBackup="true"`, and the excluded set is **exactly** those three
  folders — a new exclusion fails the build until someone updates the list and says why. No defect
  was found when it was written; it exists because neither file had a single test, and both have
  already cost a learner their progress once; before it the restore-start pass, whose new classes are `LearnerStartTest` (six cases: the intro is asked only
  for an install that has learned nothing and never skipped for one that has, the resume band is the
  furthest finished level, nothing finished infers no band, and the CEFR order of the level enum —
  what "furthest" relies on — is pinned) and `RestoreRecoveryTest` (three cases on real Room: seeded
  content is not learner evidence, one answer makes the install restored rather than new, and the
  band comes from finished lessons only — a lesson merely opened does not count); before it
  the splash-entrance pass, whose new class `SplashEntranceTest` (four cases) pins the mark's arrival —
  invisible at progress 0 and clamped below it, opaque at full size when settled, monotonic in between,
  and a duration that is the design token inside the 350 ms single-move promise. It exists because the
  entrance it replaced could not be seen not to run: `animateFloatAsState(targetValue = 1f)` starts **at**
  its target, so the documented 450 ms fade was a constant 1f on every device, and `AppMotionTest`'s
  single-move list gained `SPLASH_ENTRY_MS` so that promise now covers the splash too; before it
  the shape-only-verdict pass (the first bullet above); before it the bounded-block pass, the
  exemplar-shape pass, the node-evidence pass, then the take-cancellation pass, where a reset
  take stopped being able to open the microphone; before it the recent-misses pass, where Progress
  began listing the questions behind the mix; before it the listening-card pass, where a due node's
  listening question could be heard in the session; before it the block pass, where a node's card block
  became up to two questions; before it the speech-pace pass, where the rate the app speaks
  at became a setting; before it the graph-card pass, where a due node's own exercise became a card
  of the session; before it the word-ownership pass (bundle v82), where a
  review card stopped crediting every vocabulary node of
  its lesson: three lessons own two each, so one word moved two nodes. Three `KnowledgeEngineTest`
  cases pin the pick — a claimed word credits exactly the node that names it, a word no node names
  credits neither rather than both (the card is still graded), and a lesson with one vocabulary node
  needs no list at all — and one `EvidenceTransactionTest` case proves it on real Room: the card
  moves its own word's node while the sibling node of the same lesson is untouched. The shipped
  content is held to the authoring rule too — one `ContentDistributionTest` case fails when a word of
  a two-node lesson is claimed by both nodes or by neither, or when a node claims a word its own
  lessons do not ship — and four `ContentValidationTest` fixtures pin the gate's refusals (claimed
  twice, claimed by nobody, a foreign word, `words` on a grammar node). Before it
  the writing-coverage pass, where `WritingContentTest` stopped accepting one text per level: every
  level must ship **two** `writing` items, in different lessons, with different anchor sets — one
  text is the state v79 shipped and a single authoring edit away from a level whose writing step
  only ever asks for a sentence. Before it the closest-answer pass, where the dialogue stopped judging a take against the first accepted
  answer that happened to tie: `ConversationScorer.bestTarget` orders equal verdicts by keyword
  coverage and then by similarity, so the reply word-level feedback names is the one the learner
  actually attempted. Three `ConversationScorerTest` cases pin it. Before it the independent-day
  pass, where the difficulty audit started counting learner-local days: an
  answer is evidence only when it is the first of its calendar day, so `DifficultyAudit.report`
  takes the `dayKey` seam the use case fills from `TimeUtil.dateKey`, same-day retries stay in the
  log as diagnostics only, and `DifficultyAuditTest` runs in Tehran's zone with cases for a local
  midnight (22:00 and 01:00 are two days although one UTC day) and for the 23- and 25-hour
  daylight-saving days in Berlin. Before it the writing-anchor pass (bundle v81), where a `writing` anchor became a phrase instead of a set of
  words: separate anchors may sit in any sentence and in any order, but `was collected` now needs
  its two words adjacent, so «the survey was useful … we collected the forms» no longer passes the
  passive item, and `not` + `only` in the other order is not the inversion. The two items that test
  a perfect tense stopped anchoring an auxiliary (`have` was met by possession, `had` by a plain
  past) and anchor the phrase itself. Three `WritingExerciseTest` cases pin it, and
  `WritingContentTest` keeps refusing an exemplar its own item would not accept. Before it the
  abandoned-take pass, where the take and the take nobody wants stopped being one value:
  `core/audio/TakeWindow` answers "may this take still speak?" with `mayOpenMic`, `isAbandoned`
  and `mayPublish`, `SpeechBus.reset()` bumps `SpeechBus.epoch` so a take begun under an older
  screen publishes nothing (no partial, no transcript, no audio path, no error) and its
  half-written WAV is discarded rather than finished, and the service's capture loop leaves on
  the abandonment instead of recording until the silence fuse. `SpeechRecognitionService.stop()`
  is a no-op while nothing is live, so a step change no longer starts a foreground service to
  tear it down. Eight `TakeWindowTest` cases pin the rule on its own; two `LessonViewModelTest`
  cases pin the lesson's half (a lesson left mid-take neither grades the late take nor offers its
  `takePath`, and accepting an item without a verdict cancels the open take and stays unassessed) — `ConversationPracticeViewModel` needs no
  guard of its own because the service refuses to publish at all. Before it the touch-target
  pass, where the chip every level picker and filter is built from stopped being too
  small to hit: `AppChip` was a ~32dp pill with the click on the label, and `Modifier.clickable` does
  not grow a target, so the 48dp bar only held by accident. The floor is now on the tappable half
  (`TouchTargetMin`), leaving a metadata chip its own height, and `ChipTouchTargetTest` measures both
  on the host JVM. Before it the vocabulary-search pass, where the word browser's box stopped reading the bundle's spelling as
  the only spelling: `VocabularySearch` folds the Arabic ك/ي a Persian keyboard produces onto ک/ی,
  removes the ZWNJ, the harakat, the tatweel and the hamza-bearing alefs, and maps Persian digits to
  ASCII, then ranks the hits (headword, a token of it, anywhere in it, the Persian meaning, an
  example sentence) so the word comes before a sentence that mentions it. The level filter is applied
  **before** the ranking, so a headword outside the chosen level is not a hit at all, and the chips
  are derived from the words rather than from the enum. Eleven `VocabularySearchTest` cases pin the
  fold, the tiers, the filter and the authored order; five in `VocabularyViewModelTest` pin the
  browser's half (the Arabic kaf reaches the word, a headword outranks an example, the row lists only
  the levels that ship, and the level and the query narrow together). Before it the writing-coverage
  pass (bundle v80),
  where the type stopped being skippable: a second text per
  level, in a different lesson and asking for a different structure, and the new `WritingContentTest`
  to hold it — every level ships one, no lesson asks for two, every exemplar passes its own item, the
  floors stay where the validator puts them, and two items of a level cannot share an anchor set.
  Before it the writing-type pass (bundle v79), where the last format the exercise model had room for shipped
  with content that asks for it: `Exercise.Writing` is a short connected text, graded offline on its
  anchors **anywhere**, a word floor and a sentence floor — so a single run-on carrying every anchor
  is not the two sentences that were asked for, which is the difference from a produced sentence.
  Twelve `WritingExerciseTest` cases pin the grading, the JSON parse and the format/dimension;
  three `ContentValidationTest` fixtures pin the validator's refusals (no anchors, a one-sentence
  floor, an exemplar under the item's own bar) and two `LessonViewModelTest` cases the wiring. Before
  it the word-level-feedback pass, where the verdict stopped being the last word on a take: the new
  `SpokenWordFeedback` marks the take against the model sentence word by word, on the scorer's own
  rules, and the content words it did not hear are named under the banner — for the lesson's
  `speaking` card and for every dialogue turn, whose gap the scriptless version left unexplained.
  Nine `SpokenWordFeedbackTest` cases pin the marking (a full take, the dropped content word, a
  dropped article, a reordering, a contraction, a homophone and a dialect spelling, one utterance
  satisfying one repeated word, an empty take, and the target the verdict was formed on), three
  `LessonViewModelTest` cases pin the lesson's wiring and two `ConversationPracticeViewModelTest`
  cases the dialogue's. Before it the spoken-turn-playback pass, where the dialogue's turn got the playback the lesson's card already
  had: the recogniser writes the same WAV for a turn (`TakeRecorder`), `ConversationPracticeViewModel`
  mirrors `takePath` into its state and offers `PlayTake` through the `VoiceNote` seam, and four cases
  pin it (the path reaches the state and the player, a take with no audio hands the player nothing, a
  typed answer clears the path because it is not your voice, and advancing stops playback). Before it
  the word-practice pass, where a word can no longer be taught and never asked: 133 words across 75
  lessons appeared in the word list and then not again until the review queue, so each got a
  `word_recall` in its own lesson (cue from the entry's authored `translation`, explanation from its
  authored `explanationFa` — nothing invented), and one new `VocabularyContentTest` case makes the
  rule structural: every word a lesson ships must appear (inflection-tolerant, with the existing
  irregular allowlist) in that lesson's exercise English **or** be one of their accepted answers
  (3014 → 3147 exercises, bundle v78). Before it the B1/B2-hard-choice pass, where the last 42 flat lessons got the item they were missing: v76's own
  measurement left 20 B1 and 22 B2 lessons whose whole choice population was a gloss at 1, with the
  hard item in a blank, a translation or a production — so recognition could not be steered there.
  Each got one item at 3 that reads the lesson's own **grammar** node in the lesson's own vocabulary,
  four grammatical options where the context decides (`A transfer fee is charged`, `had better greet
  your host`, `must be recycled` against `must recycle`, `has been verified` with `since`, `Were the
  subsidy withdrawn`), and `ContentDistributionTest` now asserts **lesson by lesson** that no choice
  lesson is flat — all 192 of them move — and proves the consequence on `b1.banking` and `b2.privacy`
  (2972 → 3014 exercises, bundle v77); no lesson, word or node moved. Before it the A1/A2-choice pass,
  where the bottom of the scale got the axis v72 left half-built: 41 lessons
  (20 A1, 21 A2) shipped only «What does X mean?» choices at 1, so `AdaptiveExerciseSelector` had no
  direction to move in at the two levels a beginner most needs both. Each got one item at 2 in which
  **the sentence decides the word** — four of the lesson's own words of the same part of speech
  (`The ______ says "meow"`, `I am crying because I am cutting an ______`, `Our ______ trains the team
  twice a week`) — and `ContentDistributionTest` now pins **all 37** of A1's and **all 32** of A2's
  choice lessons and proves the consequence on `a1.animals` (a consolidated meter is served the item
  that says meow, a shaky one the gloss) and `a2.work` (the meeting at ten against the gloss)
  (2931 → 2972 exercises, bundle v76); no lesson, word or node moved. Before it the C2-hard-choice pass,
  where the last level whose recognition could not rise got the item it was missing: v71 left 21 of
  C2's 30 lessons with a hard item only in a blank or a production, and
  `AdaptiveExerciseSelector` raises the level **within a format**, so those 21 could not raise
  recognition however consolidated the meter was. Each got one authored choice item at 3, written in
  the level's own hard-end shape — four grammatical options where the context decides, never "which
  sentence is correct" — and `ContentDistributionTest` now pins **all 30** of C2's choice lessons
  (2910 → 2931 exercises, bundle v75); nothing else about the level moved. The judgement of each new
  item is its explanation: `a number of` against `the number of`, the mixed conditional chosen by
  "today", inversion after `Not until`, `may have been read` against `may have read`, `either … or`
  agreement, `used to` for a state against `would` for a habit, `cannot` as deduction against `must
  not` as prohibition. Before it the graph-label pass, where two `ContentDistributionTest` cases count the curriculum graph's own
  claims. One says a prerequisite has to be introduced **at or before** the node that needs it (both
  in the same lesson is the normal case — C1's idiom node chains onto the phrasal-verb node taught
  beside it — so the check is "not later", never "strictly earlier"; position in
  the level-then-order path, plus the level check a reader looks for): `PrerequisiteEngine` answers
  an unmet prerequisite with a `REMEDIATE` action, so a forward one sends the learner to material a
  level up — exactly what `vocab.common-idioms` and `vocab.common-phrasal-verbs` did by requiring
  the two C1 nodes of `c1.phrasal-idioms`, a whole level after their own B2 lessons. They now follow
  `vocab.film-reviews` and each other, which is the chain the rest of the level uses. The other case
  says a node's `level` is the level of the lesson that introduces it, which caught
  `grammar.passive-with-modals` and `grammar.used-to-and-would` calling themselves B2 while their
  first lesson (`b1.environment`, `b1.eating-habits`) was B1. Before it the two-format-reachability pass, where a content case measures the graph's other half:
  `ContentDistributionTest` now runs every shipped exercise through `KnowledgeEvidence.itemsFor` and
  `AnswerChecker.skillOf`/`formatOf` and fails when a knowledge node can be confirmed in fewer than
  `KnowledgeGates.MIN_FORMATS_TO_SECURE` (2) formats — the bar `isSecured` asks for, so a node under
  it can never leave the plan however well it is known. Seven nodes were under it: five A1
  vocabulary nodes whose only credit was a listening item (the lesson's «What does X mean?» choice
  was tagged `GRAMMAR`, though a Persian-option question is vocabulary by the code's own heuristic)
  and two B2 discourse nodes credited only by a spoken turn (their typed translation carried a
  `VOCABULARY` override while `skillOf` defaults a translation to `WRITING`). Seven tags fixed the
  graph; no exercise, lesson, word or node was added, and `GrammarCoverageTest`'s six-exercise bar
  still holds. Before it the mastery-matrix pass, where the selector's two axes are pinned cell by cell: eight
  `AdaptiveExerciseSelectorTest` cases for weak/consolidated × easy/hard (each end decides the level
  inside its band, and neither end filters the lesson — an all-hard or all-easy lesson keeps its
  authored order), mixed dimensions (the weak band ascends, the consolidated one descends), dimensions
  with no evidence (authored order, no invented direction), and the permutation across every meter
  including the 0.84/0.85 boundary. Before it the difficulty-audit pass, where the authored number got a reading that checks it: twelve
  `DifficultyAuditTest` cases cover the engine and its use case — no verdict from one answer, none
  from eight answers in one sitting (`MIN_ATTEMPTS` 8 over `MIN_DAYS` 2), a harder number suggested
  for an A1 item authored 1 and missed half the time, an easier one for a B1 item authored 3 and
  answered always right, nothing suggested below a C1 floor or for a middling 7-of-10 accuracy, the
  thinking-time median dropping a session break, an exercise that left the bundle skipped rather than
  invented, the per-level fold, and the use case joining `lesson_attempt` to the authored difficulty
  and the lesson level. Nothing is written and nothing is recorded for it — the log already held the
  answer, the verdict and the time. Before it the evidence-boundary pass, where the selector learned the difference between "never assessed" and
  "assessed wrong". Three `AdaptiveExerciseSelectorTest` cases: a never-assessed dimension is not
  promoted over a proven gap (reading mastery alone made production at 0f outrank an observed 0.4f
  recall item), a proven 0f is weak *with evidence* and leads from its easy end, and unseen
  dimensions keep authored order among themselves while a gap leads — with a permutation check
  beside them. Before it the A1/A2-difficulty pass, where the last two levels were read item by item
  and their band of 1..2 made the only question "first encounter or one step past it". One
  `ContentDistributionTest` case measures the within-format axis and names where it exists: every
  level's multiple-choice items disagree about difficulty, and since v77 that is asserted **lesson by
  lesson** — all 37 A1, 32 A2, 30 B1, 32 B2, 31 C1 and 30 C2 choice lessons, so the case fails when any
  single lesson ships its choices at one number, because that is what a seeded lesson looks like and it
  cannot reorder its own format. The same case
  proves the consequence on each, and that they sit in different places: on `b1.work` a consolidated
  recognition meter is served its hardest choice item (`ex.02`, reported speech plus past perfect)
  while a shaky one starts at the easy end; on `b2.problems` a consolidated recall meter is served
  `ex.10` (the passive with `since`) while a shaky one starts at the blank that tests a word — at B2
  the structure blank is the hard end and the word blank the easy end, where the seed had called every
  blank easy — and on `c1.statistics`, whose floor is 2, a consolidated recall meter is served
  `ex.05` (`Neither of the samples was significant`, the agreement trap) while a shaky one starts at
  `ex.04` (the plain plural); and on `c2.literature` a consolidated recognition meter is served
  `ex.08` (the narrator's tone read against the passage's optimism) while a shaky one starts at the
  vocabulary item; on `a1.articles` a consolidated recognition meter is served `ex.01` (`She is a
  university student`, the vowel letter that is not a vowel sound) while a shaky one starts at the
  word-meaning item; and on `a2.city-life` the comparative (`Tehran is bigger than Shiraz`) against
  `ex.02` (`What does "crowded" mean?`). All six reorders are permutations. Before it the hard-end-choice pass, where the
  22 C1 lessons whose hardest item was a blank or a reading question got one authored choice item
  each, so recognition can rise in every one of them. Before it the B2-difficulty pass, where the second level was read item by item
  and its axis turned out to sit in the blanks rather than the choices. Before it the difficulty-in-the-bundle pass, where the authored difficulty is checked against the real content
  instead of a fixture. Before it the
  shared-steering pass, where the "which gap is mine" rule left the two comparators that had
  grown their own copy and became `MissTaxonomy.weakestCategory` / `rank` / `gapSuffix` — called by
  both the planner and the review screen's due list. One case pins that a clean window steers nothing
  (five right answers are not a weakness), and one `ReviewViewModelTest` case closes the tab's half of
  the v65 vocabulary-node promise: a card from `a2.airport` (a lesson that used to own only grammar
  nodes) is in the queue the learner sees, and its grade is credited to the word's own lesson, where
  that node lives. Before it the authored-difficulty pass, where the bundle gained what selection was missing — every exercise
  carries a `difficulty` 1..3, relative to its own lesson's level (A1/A2 ≤ 2, C1/C2 ≥ 2). Three
  `AdaptiveExerciseSelectorTest` cases pin the behaviour: a shaky dimension is served from its easy
  end, a consolidated one from its hard end, and a learner with no evidence keeps the authored order
  whatever the numbers say ("no evidence" is not "weak"). Two `ContentValidationTest` fixtures pin
  the gate — a missing value and one outside 1..3 — and a third case reads the shipped bundle and
  refuses any item whose difficulty its own level forbids. Before it the miss-driven drill pass,
  where that steering reached the review screen's due list: four
  `FocusPlanTest` cases — equally overdue nodes reorder toward the weakest category, the gap is named
  on exactly one row, a node owed longer still comes first, and a profile read that throws leaves the
  plain overdue list standing (no row invented, none dropped). Before it the miss-driven-plan pass,
  where the error taxonomy's report finally steers work: the new
  `MissDrivenPlanTest` carries three cases at the use-case level — a vocabulary gap reaches
  `GetTodayPlanUseCase` through `GetMissProfileUseCase` and puts the vocabulary node first with
  «ضعف اخیر: واژگان» on it, an empty log leaves the graph's plan exactly as written, and a profile
  read that throws leaves that same plan standing instead of blanking Home — while
  `AdaptiveLearningPlannerTest` gained four: the reorder among equal priorities, the gap named on
  exactly one action, a clean window (five right answers) steering nothing, and a due review block
  still leading. Before it the motion pass, where the transitions stopped being ten per-route copies of one lambda and the page
  reveal stopped being one timer per card: `isSiblingMove` (the four bottom-bar tabs cross-fade
  instead of sliding) and `PageReveal`'s window arithmetic are pure, and the new `AppMotionTest`
  carries eight cases. Four for the moves: two tabs are siblings, leaving a tab for anything deeper
  is not, coming back from a detail to a tab keeps its direction, and the first screen has no previous
  route so it is never a sibling. Four for the reveal: a settled page is opaque and in place, the
  first frame is invisible, a later slot never overtakes an earlier one mid-clock (the ordering the
  timer-per-card version could lose when a card appeared above another), and a page with more cards
  than slots still settles inside `REVEAL_TOTAL_MS`; the tab rule reaches `AppNavGraph` through
  the `NavHost`'s own transitions, which no unit test can run — only the decision is tested, the
  pixels are a device check. Before it the card-attribution pass, where a review card stopped being credited to its lesson's unrelated
  nodes: `KnowledgeEvidence.itemsForCard` is type-only — no by-skill pass, no whole-lesson fallback —
  which is what the 35 lessons shipping words without a VOCABULARY node needed, since their grammar
  nodes list `VOCABULARY` in `skills` — until v65 shipped those nodes, and `ContentDistributionTest`
  now fails when a lesson ships words and no node. Four cases then closed the attribution
  block: one in `KnowledgeEngineTest` pins that a lesson owing **two** vocabulary nodes is
  credited twice (the documented over-credit in `c1.phrasal-idioms`, `c2.nuance` and
  `c2.collocation`), two in `EvidenceTransactionTest` on real Room pin the grades —
  GOOD, EASY and HARD are three hits on the node, AGAIN is a miss that still reschedules
  the card — and one in `FocusPlanTest` pins the review list's own shape: the row count is
  the screen's three, drawn from the eight most overdue nodes, not the probe budget.
  Three `KnowledgeEngineTest` cases pin the rule (only same-type nodes, never the fallback, the
  by-skill node refused while `itemsFor` still reaches it), one
  `EvidenceTransactionTest` case proves it on real Room (the grammar node stays unwritten while the
  card, the log and the meter still land), `LearningPathJourneyTest` asserts the recall landed on the
  lesson's vocabulary node, and `FocusPlanTest` gained the missing due-node case — a due node with no
  exercise about it is skipped rather than offered as a row that opens a whole lesson — after (the
  miss-taxonomy card pass: three `MissTaxonomyTest` cases for the card labels, hits and the
  dropped grade, plus three `ProgressViewModelTest` cases for the pooled window), after
  the review→graph pass, which added three cases to `EvidenceTransactionTest` — a committed review
  writes the reviewed word's node inside the card's transaction, the node records no exercise format
  (a card is recall, not transfer), and a crash *after* the node write rolls the node back together
  with the card, the log and the meter; a fourth pins the null-lesson path as "graded, nothing to
  attribute". `ReviewViewModelTest` proves the wiring: the grade carries the word's own lesson, and
  `TransactionCoverageTest`'s invocation now passes the graph through the same use case. The same
  pass then closed the other direction, the due node: `FocusPlanTest` gained four cases — a due node in
  the middle band is drilled instead of refused, a secured node is refused even with a past date, the
  due list keeps only nodes whose drill really exists (most overdue first), and a graph inside its
  intervals yields no rows — while `ReviewViewModelTest` pins that a due node is offered *beside* the
  cards (the queue is untouched and the row carries the drill's lesson) and one `ScreenSmokeTest` case
  renders the "مرور هدفمند" row and proves its CTA opens `(lessonId, itemId)`. Three more then pin the
  freshness around it: a resumed summary re-reads both queues, a resume mid-session never resets the
  card the learner is on or grafts the graph half onto a running queue, and the finished session
  returns to the due list (`ShowDue`) instead of stranding it. The next pass then started the
  roadmap's error taxonomy: `MissTaxonomyTest` (new class, nine cases) pins every skill's category
  (writing/speaking are production, not grammar), the per-category counts and the miss-count rule
  for "weakest", a category with no answers staying absent, content the bundle no longer ships being
  skipped, and the five-answer evidence bar. The card half then closed the gap the first pass left:
  a card speaks only for vocabulary or grammar, GOOD/EASY are hits while HARD/AGAIN are not, and a
  card whose item left the queue is dropped instead of guessed — plus three `ProgressViewModelTest`
  cases proving the mix reaches the screen state, that cards alone move it, and that lessons and
  cards are one pooled window (a review-only week no longer freezes the profile). Before it
  the splash-hand-off pass, whose new class `SplashHandOffTest` pins the API 34 boundary of the
  splash → Home fade: below 34 the finishing splash declares it with the deprecated call, from 34 the
  entered activity declares it with `overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, …)`, and no
  screen test can see which side wins — only the decision, which is pure; a third case pins the
  guard against the constant itself (`NEW_API_LEVEL - 1` vs `NEW_API_LEVEL`), so moving the boundary
  cannot leave the two in disagreement. The transition's pixels stay a device check. Before it the database-rebuild pass — five cases, in the classes that already owned the paths: four in
  `HomeViewModelTest` (offered only for the database failure, restart on success, honest failure when
  nothing moved, and a relaunch that cannot be queued leaving a manual-restart message rather than a
  dead button) and one in `ScreenSmokeTest` (the action, its confirmation and the dismiss that does
  nothing); `ContentRecoveryTest`'s existing case grew the classification, the working repair and
  a retry pressed four times that never leaves the failure state.
  Before it the content-recovery pass, where `ContentRecoveryTest` was the new class and
  `ContentSeederTest` gained three failure cases; before that the conversation-mark pass added one case to
  `EvidenceTransactionTest` (on real Room: a crash on a dialogue's final turn leaves the finished
  mark unwritten with the claim, while the committed turn writes both) and taught
  `DatabaseUpgradeTest` to expect the v10 table to arrive empty on an upgraded install —
  before it the content-status pass, whose cases pin that a failed bundle write ends the lesson's, the placement
  test's and the conversation's wait in `contentFailed`, that each retry re-runs the seed, and that a
  dialogue read which throws becomes `loadFailed` with a retry (no new class) —
  then the B-4 reminder pass, whose new class is `DailyReminderTest` (the alarm lands on the chosen hour
  and at the top of it, never in the past and never more than a day out; 19 stays the default; an
  out-of-range hour is clamped instead of being rolled into another day by `Calendar`; and the
  notification's copy follows the data it can see — the real due count through the app's bidi number
  rule, «امروز مروری نداری» at zero, and a claim-free generic line when the count cannot be read)
  plus one case
  in `SettingsViewModelTest` (the reminder hour is persisted and rendered, 19 until changed) — and
  before it the P1-4 fairness pass (US/UK spellings graded equal on both typed and spoken answers),
  then the atomic-evidence pass (above), after the Phase-3 content pass, whose eight new cases live in
  `ContentValidationTest` (no new class: one
  fixture per new semantic rule plus a guard that a hyphenated answer is never a finding); the
  load-failure pass's new class is `LoadFailureTest` (a throwing repository leaves a screen
  `failed`, never spinning, and retry re-runs the load), and on the content side the v63 batch
  reversed one assertion in `RemediationJourneyTest`: the listening item it pinned as wildcard
  evidence now authors `LISTENING`, so it stays out of a grammar block. The v61 C2 review pass added
  two cases: a hyphenated answer (`twenty-five`,
  `decision-making`) and a quoted word (`'May'`), both of which used to leave the recogniser's
  grammar, so no amount of correct speech could be graded `CORRECT`) — the v60 guided-lesson pass
  carrying the eight-step lesson (`GuidedLessonTest`: a lesson opens on its
  context step with no exercise yet, Continue walks the teaching steps and records each one,
  practice does not advance until its exercise is answered, Previous reopens a done step without
  erasing progress, an optional step can be skipped and is never counted as mastery, a required
  step offers no skip, a restart resumes on the saved step with its bookkeeping, a Continue queued
  against a step the session already left is ignored so a double tap cannot skip a card, and the
  review step is the summary that completes the lesson) — the v54 B2 batch — the secured/retest gate (the recognition-endpointing pass's early-end and
  take-ownership rules are pinned in `ConversationPracticeViewModelTest`, which also walks the round
  trip a phone makes — a take, the learner leaving the screen, coming back and opening a second take
  — because each half was proven and the pair was not; `KnowledgeEngineTest` holds
  `KnowledgeGates.isSecured` to its four edges and `AdaptiveLearningPlannerTest` walks the
  same-day → next-day-retest → secured story) — a fresh install is locked with no trial (`TrialClockTest` went
  with the clock; `StorePageTest` guards the per-flavor «ارتباط با ناشر» store link;
  `ConversationScorerTest` pins the «درست / نزدیک / تلاش دوباره» verdicts;
  `DialogueContentTest` holds the authored dialogue turns to their authoring rules): `ReviewSchedulerTest`,
  `DomainEngineTest` (mastery/answer checking/planner), `TimeUtilTest` (streaks),
  `StudyTimePolicyTest` (study time is interaction-based: a tick inside the idle cap credits, past
  it — and on a backwards clock — credits nothing),
  `TtsEnginePlanTest` (the hardware check the three engines are offered from: a current 64-bit Android
  12 phone gets Google as READY and the other two as downloads, a phone with Google disabled or missing
  falls back to Phonon, a 32-bit phone fails Google on ABI, Phonon fails at the 2048 MB boundary and a
  phone too old for anything is recommended nothing — each with the reasons, never just the first) +
  `KittenModelLibraryTest` (six cases over the archive's **own** `config.json`/`vocab.json`, kept as
  fixtures: the graph name, 24 kHz, the four voices, the 119-symbol alphabet with its ids, the style
  row a token count selects and its clamp, a completeness answer that needs graph+alphabet+pack, and
  an unreadable config left unreadable), `NpyTest` (the `.npy`/`.npz` reader: round trip, float64/
  vector/Fortran/truncated all refused, a zip read member by member, a broken archive yielding no
  voices), `KittenTokensTest` (the training recipe `[0] + phonemes + [10, 0]`, brackets folded to a
  comma, the style-index clamp), `KittenAudioTest` (the trim/keep-start recipe against the graph's own
  durations, the fades, clipping, and a mono 16-bit 24 kHz WAV byte for byte), `KittenLexiconTest`
  (exact, possessive endings, a compound, an unknown word null), `KittenPhonemizerTest` (dictionary
  values joined by a space with the mark attached, digits read as words, an unsaid word reported
  instead of spelled out, accented and typographic input folded, a mark with no alphabet row dropped
  and reported, a long sentence cut to the training limit, and the same one pass naming what was
  left out both before and after chunking) +
  `TtsEnginePlanTest`'s engine-readiness cases (a downloaded model is `DOWNLOADABLE` until it is on
  disk and `READY` after — the line that used to leave a learner with a "installed" model and nothing
  to pick; an installed model on an Android 10 phone still reads `INCOMPATIBLE`) and
  `TtsEngineSelectionTest` (the downloaded voice is never reported as a missing engine, because it is
  not a package) +
  `KittenCatalogTest` (the build's own download wiring: the page is https and counts as configured
  with a pinned identity, the pinned name/bytes/digest are the archive that was built, that identity
  survives `KittenManifest.parse` — so a typo fails here and not after a 15 MB download — and wiring   a page still does not flip `ENGINE_AVAILABLE`, and **a release build is not offered the entry** while
  a model cannot speak — the row the owner downloaded a voice for, and then could not pick) +
  `KittenArchiveTest` (one verified `.zip` per model: flat entries unpack, a `../` entry, a
  subdirectory entry, a bomb and an empty archive are all refused with what was written removed, a
  substituted archive installs nothing, and a newer model **replaces** the old one completely — a file
  only the previous version had does not survive, and the marker follows the new digest so the old
  archive cannot read as installed) +
  `TtsEngineSelectionTest` (the engine picker's rule: `null` is the device's own default and never
  "the first engine listed", a stored engine that is installed is the selection, and an engine the
  learner uninstalled — or a phone with none at all — degrades back to the default instead of handing
  `TextToSpeech` a package that cannot bind) + `SettingsViewModelTest`'s engine case (the choice is
  persisted and a fresh install stores nothing) +
  `KittenManifestTest` + `KittenVoiceStoreTest` + `KittenFetcherTest` (the optional Kitten voice's
  download half, whose entry is hidden in Settings until a datacenter URL **and** an inference engine
  exist: `KittenFetcherTest` pins the rules above the transport over a fake source, including the
  archive path (a manifest naming a `.zip` is verified and **unpacked**, with neither the zip nor a
  `.part` left in the voice directory, and a mismatched digest is neither unpacked nor kept) — a
  plain-http URL
  is refused before any connection is opened, a server that sends more than the manifest promised is
  stopped, a transport failure leaves no file, a page that is not JSON is not a download plan, and a
  file already on the phone installs through the same checks — while the manifest rules: the
  redirect rule of the transport is pinned by `HttpKittenSourceTest` instead (a relative, absolute or
  scheme-relative hop on an https base is followed, and a redirect to http, `file:`, ftp or to nothing
  is refused), because the class used to claim the *platform* refused a downgrade — an implementation
  detail that stops at the `3xx` and says nothing about the destination, so it now follows each hop
  itself with automatic redirects off; the
  datacenter's manifest may not name a file outside the voice directory, may not list one twice, may
  not promise an unusable digest or a phone-sized-plus file, and a download is installed only when
  its size **and** digest match — a truncated file, a same-size substituted file and half a voice
  are all refused, every path stays inside `filesDir/voices/kitten`, and `clear()` leaves the
  learner's database alone) +
  `EntitlementPolicyTest` (companion/ads gating; a fresh install is free tier with ads = LOCKED) +
  `AdPolicyTest` (ads show only on the free tier once the companion lookup has answered: hidden
  for PREMIUM, hidden before the answer, the five-minute interstitial gap, and the ad gate that
  also requires real internet plus a reachable Iran-domestic host) + `ReleaseCipherTest`
  (the release-only AES-GCM round-trip for encrypted ad ids and `LNG1` asset files, rejecting a
  wrong signing key, truncated files and tampered payloads, while plain assets stay undetected) +
  `CompanionAppTest`
  (companion package id + Bazaar links + digest shape) + `CompanionOfferTest`
  (one case per state of the ads-off offer: hidden on a device that already holds the
  grant, hidden for a premium device, shown to a learner without the companion, and — N-3 —
  still shown as an *update* for a device holding an untrusted build) +
  `CompanionSignatureTest`
  (certificate normalization/matching, and the release gate's own view of the constant:
  `declaredValue`/`declarationIsConfigured` are asserted against the real source so a
  valid digest can never silently start failing the release build) + `PlayStoreLinkGateTest`
  (v15 N-4: the `EXTERNAL_COMPANION_OFFER` flag is declared by all three flavors, `googlePlay`
  and `myket` declare it `false` while `bazaar` keeps `true`, every offer surface and
  `CompanionApp.openDownloadPage` read it, and `docs/release.md` names it — so the Play build
  cannot link to Bazaar even if a surface forgets the flag, and the split cannot drift) +
  `ReleaseKeepRulesTest` (three cases: the R8 keep rules name JNA/Vosk/ONNX and the template is
  gone, every flavor gateway bounds its store calls with `STORE_CALL_TIMEOUT_MS`, and the Myket
  gateway has no pre-checkout consume) + `DocCodeConsistencyTest`
  (v15 B-12: `docs/debt.md` states the production overlap floor the code actually grades with;
  the doc had drifted to "60%" while the constant said 0.5 — plus, since v65, the Room schema
  number quoted in README and the bundle counts quoted in README *and* both listing languages,
  all computed from the shipped files, because those three facts had drifted to v8 and 2,828;
  and, since the `transactions` job landed, the job list is checked in both directions: every id
  under `jobs:` in `.github/workflows/ci.yml` must appear backticked in AGENTS.md, README and
  `docs/release.md`, and every job name those docs bold must still exist there — so neither a new
  job nor a deleted one can ship while three documents describe a different pipeline; those docs and
  `ci.yml` are inputs of `:app:docGuard`, the filtered run of this one class) +
  `SubscriptionRecoveryTest` (renewal
  boundaries, reinstall restore, store-truth reconciliation, and Myket's fixed-length
  `flatPeriodExpiry` reinstall restore — 30/365 flat days from the owned purchase time), `KnowledgeGraphTest` (curriculum
  graph), `ContentSeederTest` / `ContentDistributionTest` (content pipeline) /
  `VocabularyContentTest` (example-contains-word, every shipped word asked in its own lesson,
  same-lesson distractors), `ContentValidationTest`
  (the content gate itself: the shared buildSrc `ContentValidator` on the real bundle, plus
  mutation fixtures proving each rule fails — and, since v64, one fixture per semantic rule: an item
  whose stem spells its own answer, an `accepted` model under the item's own `minWords`, a listening
  item that accepts something other than what it says, the same item and the same recall question
  shipped twice, an entry repeating its own example, and the same word showing the same example at
  two levels — each beside a negative case that a hyphen (`twenty-six` / `twenty six`) must never be
  a finding), `DialogueContentTest` (the dialogue turns the practice
  screen consumes: every `speaking` item still parses, a `question` is English and always carries a
  Persian `questionFa`, a question is never its own answer, **every lesson's dialogue sits in its level's turn band (A1 = 4, A2–C2 = 5 or 6)**,
  every turn names its `sceneFa` and the partner's `partnerFa`, and the authored spread still reaches
  A1, A2, B1 and B2), `DailyGoalCopyTest` (the Home ring's «از ۱۵ دقیقه»: the number is direction-
  isolated, its space before «دقیقه» is non-breaking so the device cannot split the pair across a
  line or reorder it, and the phrase stays an RTL paragraph), `SpeechVocabularyTest` (every spoken
  answer stays inside what the bundled
  recogniser can hear: no proper noun outside the reviewed allowlist, no digit, no non-ASCII),
  `ReadingContentTest`
  (A-5 passages + meaning items + placement reading), `KnowledgeEngineTest`
  (evidence attribution), `GrammarTipTest` (multi-section lesson tips), `PhonologyCoverageTest`
  (A1 pronunciation coverage), `GrammarCoverageTest` (six exercises per grammar topic),
  `RoomMigrationTest` (migration ↔ exported schema, no gaps, plus — v60 — that
  `AppContainer` registers `ALL_MIGRATIONS` wholesale instead of a hand-picked list that once omitted
  a step and crashed every upgrading install) + `DatabaseUpgradeTest` (the same
  chain *executed* on a learner-filled v1 database: every value survives, added columns take their
  documented defaults, the graph tables arrive empty — needs the test-only `org.xerial:sqlite-jdbc`,
  because it upgrades with a real SQLite engine rather than inspecting the schemas),
  `BidiTextTest` (BiDi direction rule + no Persian in English exercise fields), `PlacementAssessmentTest` (per-skill read from the
  placement answers) + `PlacementTypedItemTest` (the typed placement item: parses as the 36th
  question, sits in the A1 band, grades through AnswerChecker, and the screen records it), `LearningPathJourneyTest` (install → placement →
  lesson → miss/retry → complete → review → progress, on the real bundle, incl. placement
  calibrating mastery), plus the
  adaptive layer —
  `PrerequisiteEngineTest`, `AdaptiveLearningPlannerTest` (never exceeds the daily target; a met
  goal collapses the plan to the review block and invents no work when nothing is due),
  `MasteryProfileEngineTest`, `AdaptiveExerciseSelectorTest`, `RemediationEngineTest`
  (incl. the evidence filter, "an unassessed dimension must not reorder a lesson", and "a first
  correct answer does not fix a weak node"),
  `FocusPlanTest` (the weak-spot decision: one node, its evidence subset, its blocked dependents —
  and, v15 B-1, that a node with a single matching exercise still yields a short honest block:
  exactly that exercise, a real reassess bar, stated attempts; review→graph, that an explicitly
  named due node is drilled even in the middle band while a secured one is refused, and that
  `GetDueKnowledgeReviewsUseCase` keeps only due, unsecured, drillable nodes in due order),
  `SkillProfileEngineTest` (P2: the three tracks fold curriculum + review evidence, mastery is read
  rather than recomputed, the status is evidence-gated so a single correct answer cannot read as
  consolidated, and — on the **real bundle** — all three tracks are funded while the four nodes two
  tracks claim are asserted exhaustively), `ProductionRecallTest` (P2 + v9 B-10: the two new shapes evidence RECALL and PRODUCTION, recall keeps the
  one-edit spelling hint, production credits an original sentence but not one whose anchors are out
  of order, below the word floor, or a filler that merely carries the anchors without reusing the
  target sentence) + `ProductionRecallContentTest` (P2 on the real bundle: every
  authored item parses, the cue is Persian and the answers English, both shapes exist at all six
  levels, and each item's own anchors credit its own exemplar through the structural branch),
  `RemediationJourneyTest` (that same decision evaluated on the **real bundle**: a learner who misses
  a lesson's grammar drills gets a block for exactly that node, error isolation leaves the lesson's
  PHONOLOGY node untouched, a foundational node reports its real dependent count, correct practice
  closes the block, and the plan's bar is asserted **equal** to the engine's reassess bar — the two
  were unified at 0.5 in v9 B-1, and `RemediationEngineTest` proves a first correct answer no longer
  fixes a weak node),
  `ConversationScorerTest` (conversation practice grading: an identical sentence and one with added
  filler are CORRECT, dropping an article stays CORRECT while dropping or swapping a content word is
  NEAR, a reorder is NEAR not CORRECT, an unrelated sentence and a silent take are RETRY, the
  substring trap — "the" inside "other" — never counts as a keyword hit, a contraction is compared
  against its expanded form so "I'm going" matches an authored "I am going", and a false start that
  repeats a word ("go straight … go straight and turn left") is still the target said back; plus the
  recognition-fairness rules of the audit: the **best of the authored answers** decides (a reply the
  bundle lists is never a miss), `please` / `thank you` is stripped so "just water" answers "Just
  water, thank you", recogniser homophones (to/too/two, four/for) are folded on both sides, a single
  edit on a long word is forgiven while short words must match exactly, a take that repeats the
  partner's question is not an answer, and the speech grammar lists every accepted phrase plus
  `[unk]` — plus P1-4: a take in the other spelling of English (`my favorite color is gray` for an
  authored `My favourite colour is grey.`) is still CORRECT, while the grammar keeps the authored
  spelling so what the learner is asked to say does not change),
  `ReviewLifecycleTest` (pinned SRS lifecycle numbers), `LearningSimulationTest`.
- **The guided lesson (v60)** splits `LessonViewModelTest`'s territory in two: `GuidedLessonTest`
  drives the eight-step walk itself (see above), while `LessonViewModelTest` keeps the exercise
  rules — the requeue-once-on-a-miss, the TTS-unavailable fallback, the authored order, a focused
  session's evidence subset and the P7 study ticks. Eleven of its cases are the speaking step's own
  (v79), driven through `FakeSpeech` — the recogniser seam, faked: a take is published exactly as the
  service publishes it, and the mic commands are counted. Three more (v80) pin the take's audio:
  the file reaches the state and `VoiceNote.playFile` is asked for that exact path, a take with no
  audio offers no button, and moving to the next item silences the player. `TakeAudioTest` is the
  container's own check — six JVM cases that write a WAV and read it back (canonical header, sizes
  patched to what was appended, an empty take leaving no file, discard, a second take not inheriting
  the first, a directory that does not exist yet). They pin that a said-back take is one
  transaction of evidence with its transcript as the saved answer, that `NEAR` is a hit and
  `RETRY` a miss that writes nothing, that a silent take is `unheard` and a broken one is never
  scored, that the no-recogniser install can still leave the step without a claim, that a retry
  reopens the mic without becoming a first try, that moving on closes the take, and that the model
  never plays into an open mic. `ScreenSmokeTest` renders the Lesson screen
  through the same fakes, so the stage header, rail and Previous/Continue controls are exercised on
  the host JVM (Robolectric) rather than only on a device.
- **ViewModel tests (B-6)** sit on top of `FakeRepositories.kt` (in-memory repositories, a
  `RecordingSpeaker` and `FakeSpeech` for the recogniser seam), so a screen's ViewModel is exercised
  with no Android, no Room and no device:
  `HomeViewModelTest` (installing/removing the companion app flips access to COMPANION_APP / LOCKED;
  the engine's weak spot reaches the state),  `LessonViewModelTest` (a miss is re-asked exactly once
  and the session still ends; a device without an English voice reports `audioUnavailable`; a fresh
  lesson keeps the authored order while an untested dimension is front-loaded; a focused session
  drills only the node's evidence; cancelling the scope mid-`getFocusPlan` loads nothing — B-9;
  study time follows interactions, so an idle lesson stops crediting — P7; a lesson read that
  throws ends in the screen's own error state with a retry that really loads it, a failed
  dimension fold still renders the learner's verdict — P1-7, and a bundle write that failed ends
  the wait in `contentFailed` — not the spinner under `activeStage == null` — with a retry that
  re-runs the seed and then loads),
  `MissTaxonomyTest` (the classification: one category per authored skill, the mix folded from the
  pooled lesson answers and review cards, GOOD/EASY the only hits, a card limited to vocabulary or
  grammar, a grade whose item left the queue dropped, stale content skipped, and the weakest category
  chosen by miss count) and three `ProgressViewModelTest` cases that carry the mix into the screen
  state, move it with cards alone, and prove the two sources share one window,
  `ReviewViewModelTest` (GOOD records the schedule and finishes; AGAIN re-queues the item in the
  same session; a due curriculum node appears beside the cards and carries its drill's lesson;
  a resumed summary re-reads both queues while a resume mid-session leaves the session and its
  revealed card alone; the finished session returns to the due list; study ticks credit only while
  the learner is recently active and never while the app is backgrounded), `PaywallViewModelTest` (priced/unpriced plans, unreachable store, purchase
  cancelled/failed/succeeded, a checkout that throws, restore active/none/store-failure, the
  companion grant, and the storefront reaching the state so the wording can match the market),
  `ConversationGateTest` (the lesson gate: a lesson still in progress owes nothing; the first
  completed lesson without its dialogue blocks the next one; finishing the conversation opens it;
  the oldest owed conversation wins; a lesson with no authored dialogue never gates),
  `ConversationPracticeViewModelTest` (turns wait for the bundle write instead of reading an empty
  table, a failed write is `contentFailed` rather than the empty state and its retry re-seeds, and a
  read that throws lands in `loadFailed` with a retry that loads; a session runs ONE lesson's dialogue rather than a pool of every lesson, the requested
  lesson wins, the scene and the partner's role come from the authored turn; finishing every turn
  records the conversation while a skipped turn leaves it unrecorded; an
  authored `question` becomes the partner's line with its Persian gloss while an echo item has none;
  the partner opens the conversation and can repeat itself on request; a partial is shown live and
  never graded mid-take; **a sentence paused mid-way is graded as the whole sentence** (the sequence
  that used to wipe the first half); a finished take is graded exactly once; a take with no
  recognised words is `unheard`, not a wrong answer; a take broken by the recogniser is not graded
  at all; retry wipes the previous feedback and restarts the mic; next records the exchange, speaks
  the following question, and a NEAR answer can still move on so one hard sentence is never a dead
  end; an authored alternative reply grades CORRECT rather than NEAR; the recogniser's grammar holds
  the current turn's own sentences and `[unk]`; a repeated question is REJECTED as an answer; leaving
  stops the microphone; **the keyboard route is the same gate** — a typed answer is graded
  CORRECT/NEAR/RETRY by the same scorer and becomes the recorded transcript, a blank field grades
  nothing, a late recogniser emission cannot overwrite or out-grade a typed answer, typed answers
  alone finish and record the conversation, and retry by voice clears the typed verdict), `SettingsViewModelTest` (each switch persists, reset clears progress *and* knowledge state *and*
  the finished dialogues the preferences file holds *and* the recorded take — the two halves a Room
  wipe could not reach —, a settings write never wipes the access status), `ProgressViewModelTest` (the three tracks reach the
  state and an empty bundle yields no tracks rather than empty bars), `PlacementViewModelTest` (adaptive stop after
  an unwinnable band, the band-based level, C2 on a perfect run, mastery calibration, the
  onboarding write, a read that throws landing in the empty state with a retry that loads it, and
  a failed bundle write becoming `contentFailed` instead of an empty state that blames a read it
  never ran, with a retry that re-runs the seed), `VocabularyViewModelTest` (all words load; the query matches the English word
  case-insensitively and the Persian meaning; a blank query clears the filter; no matches is an
  empty list, not an error) and  `OnboardingViewModelTest` (skipping the test pins A1 and finishes
  onboarding), `LoadFailureTest` (v63's failure surfaces: the `catchLoadFailure` operator reports a
  throwing flow and still lets a `CancellationException` through, and a repository that throws on
  read leaves Progress, Vocabulary, Review and Settings in `failed` — not `loading`, and not an
  empty collection the screen would present as "nothing here yet" — with `retry()` re-running the
  same read and clearing it; Settings also asserts it has no `settings` to show, because default
  switches rendered as stored values is a wrong answer stated as fact. Home's own case, the failed
  bundle write and its re-seed, is in `HomeViewModelTest` because it needs the container's seed
  hook; the lesson and the placement test do the same through an injected status and seed hook,
  because those two used to wait on a boolean a failed write never flipped) — the billing double is `FakeBillingGateway` in the same file. They need
  `testOptions { unitTests.isReturnDefaultValues = true }` (the ViewModels read `android.os.SystemClock`)
  and `Dispatchers.setMain(UnconfinedTestDispatcher())`. Future ViewModel tests: keep the fake layer
  growing rather than mocking, and derive display-shuffled indices from the VM state — never assume an
  option index is wrong.
- **Screen smoke tests (v15 B-6)** — `ScreenSmokeTest`, one Compose assertion per main screen
  (Home, Lesson, Review, Paywall), running on the **host JVM through Robolectric 4.18.1** (no emulator
  exists in this environment). Each screen takes its ViewModel through the `vm` parameter seam added
  in v15 (production omits it and gets the container-wired one, exactly as before), built from the
  same `FakeRepositories.kt` layer, so the tests reach what the ViewModel tests cannot: the screen
  renders its state, Home shows the N-3 "update from Bazaar" copy for an untrusted companion, and
  the paywall really renders the free-route card next to the price. The review screen's due block is
  the copy half of P2 #6: five due nodes render as three rows **with** the eight-node probe cap and
  «۲ گره دیگر هم سررسید است», so the caption is asserted and not only the state behind it. They need
  `unitTests.isIncludeAndroidResources = true`, `ui-test-junit4` (v2 rule) + `ui-test-manifest`
  (debugImplementation) and `@Config(sdk = [35])`.
- `.github/workflows/ci.yml` runs three jobs on every push and pull request — `verify` (content
  validation + unit tests + the B-9 grep), `transactions` (the atomic-evidence classes:
  `AnswerTransactionTest`, `EvidenceTransactionTest`, `LessonCompletionTransactionTest`,
  `PlacementSeedTransactionTest`, `TransactionCoverageTest`) and `lint` — plus `assemble` (the three
  flavor APKs) only on a schedule, a manual dispatch or a tag, and only after `transactions`.
- Content tests read the assets through `File`, so Gradle cannot see them as inputs — after a
  content edit run them with `--rerun` or they silently report UP-TO-DATE. The file-reading doc
  guard does not share that rule: `./gradlew :app:docGuard` runs only `DocCodeConsistencyTest`
  (seconds) with `AGENTS.md`, `README.md`, `docs/` and `.github/workflows/ci.yml` as its inputs, and
  `check` depends on it while every `test*UnitTest` run finalizes with it — the wiring is
  discovered, not named, so a new flavor is covered without touching the build script. Three cases in
  the same class read `app/build.gradle.kts` and pin that wiring — the filter names this class, the
  four inputs are declared, an empty classpath throws instead of running nothing, and no variant is
  hard-coded — so the fast path cannot report green after it stopped checking anything.
- There is **no instrumented suite**: the Android Studio template was removed rather than kept
  as a false signal (it asserted nothing and ran in no CI). UI changes get their baseline from the
  Robolectric screen smoke tests above; beyond that, rely on manual device verification, as below.
- **The launch path does run on Android automatically — the `device` CI job** (schedule, manual
  dispatch or tag; see [`release.md`](release.md)). It boots one emulator and runs
  `scripts/verify_device.sh bazaar --require-device`, so what is checked on a real Android runtime is:
  the APK installs, the app starts with airplane mode on, the splash hands off to `MainActivity`, the
  seeder logs its completion line, nothing crashes, and a second cold start does not regress. That is
  a smoke, not coverage: no screen is asserted, and the recogniser, the upgrade path from an installed
  older build and the splash transition still need the manual passes in this file. `--require-device`
  matters — without it the script's no-op-on-a-laptop rule would turn a dead emulator into a green
  job, which is the kind of false signal the instrumented template was deleted for.
- **Conversation practice is engine-tested, transport-untested.** `ConversationScorer` (the verdict),
  `ConversationPracticeViewModel` (the turns, when a take is graded, what an unheard take means, the
  grammar it hands the recogniser) and `DialogueContentTest` (the authored turns) run as normal unit
  tests with a fake `SpeechState` flow. The grammar string is asserted here; whether Vosk *honours*
  it, and how much it actually improves recognition, is device-only.
  Everything below the ViewModel — `AudioRecord`, `Recognizer`, the per-take segment accumulation
  that makes a pause survivable, the `microphone` foreground service, and whether a given phone
  actually ships the model — is verified **only on a real device**, because none of it exists on the
  host JVM. Do not read a green suite as "recognition works".
- When you change engine logic, extend these tests first; UI changes rely on manual verification
  (no emulator CI in this environment).

## Driving the app on a device from a shell

The Poco X3 (`b2fa55ca`) accepts injected input, so a device check can be driven without a person:
`adb shell input tap <x> <y>`, `adb shell input text`, `adb shell input keyevent`, and
`adb shell uiautomator dump /sdcard/ui.xml` + `adb pull` to read the hierarchy (Compose exposes text
and `content-desc`, so «پخش تلفظ», «انتخاب‌شده» and the lesson step header are all readable).
Two traps: in Git Bash on Windows wrap the device path in `MSYS2_ARG_CONV_EXCL='*'`, or
`/sdcard/ui.xml` is rewritten into a Windows path and the pull fails; and a Compose button can report
`bounds="[0,0][0,0]"` while being visible — tap a neighbouring label's real bounds instead of
assuming the bottom of the screen.

This is how the Kitten runtime was confirmed on a phone (§ Phase 5 in
`docs/audits/remediation-checklist.md`): a tap on «پخش تلفظ» produced a 24 kHz `MediaPlayer` track
(27,000 frames ≈ 1.1 s) inside the app process. The device's own engine speaks through
`android.speech.tts.TextToSpeech`, so a `MediaPlayer` track is the downloaded voice's WAV and nothing
else. It proves the graph ran and the sound started; it cannot say the sentence was intelligible.

## Measuring motion from a recording

Animations are the one thing neither the JVM suite nor injected input can see, and a phone can record
them without any tap:

```bash
adb shell 'nohup screenrecord --time-limit 5 --bit-rate 12000000 /sdcard/splash.mp4 >/dev/null 2>&1 &'
sleep 1 && adb shell am force-stop org.token.english && adb shell am start -n org.token.english/.SplashActivity
MSYS2_ARG_CONV_EXCL='*' adb pull /sdcard/splash.mp4 "$(cygpath -m /tmp)/splash.mp4"
ffmpeg -v info -i /tmp/splash.mp4 -vf "crop=320:320:380:1010,signalstats,metadata=print" -f null - 2>&1 \
  | grep -oE "frame:[0-9]+|pts_time:[0-9.]+|lavfi.signalstats.YAVG=[0-9.]+" | paste - - -
```

The crop is a 320×320 box at the splash mark's centre; `YAVG` is brightness, so a mark fading in shows
as a ramp and a mark that was already opaque shows as a single-frame jump. That is how the splash's
entrance was measured on 2026-12-08 (98 ms and 99 ms to settle at the phone's 0.5 animation scale —
numbers in `docs/animation/animation-audit.md`). Two traps: `settings put global
animator_duration_scale 0` is refused on MIUI (`WRITE_SECURE_SETTINGS`), so the 0-scale comparison
needs a person toggling *Remove animations*; and adb.exe cannot write to a Git Bash `/tmp`, hence
`cygpath -m`.

## Manual device pass — the downloaded voice (Kitten)

The JVM suite covers the front end, the archive and the report of words the dictionary cannot say;
four things stay on a phone:

1. **Install.** Settings → «موتور صدا» → the Kitten row offers «دانلود» on a fresh install and, after
   the share page's download, flips to «آماده — قابل انتخاب». The model is under
   `adb shell run-as org.token.english ls files/voices/kitten`; nothing is written to `cache/` beyond
   the per-sentence WAVs.
2. **Selection.** Tapping «انتخاب» on the Kitten row makes it «انتخاب‌شده», and the choice survives a
   force-stop (it is a stored engine package, not a session flag).
3. **Sound.** Tap a speaker (a vocabulary row's «پخش تلفظ» is the shortest path): sound starts from
   the downloaded voice without a network, and `adb logcat` shows a `MediaPlayer` track for this app.
4. **A skipped word is visible.** Play a sentence containing a name the dictionary lacks: Settings
   shows «در آخرین جمله N کلمه خوانده نشد: …» under the selected voice, and the sentence still plays
   the rest. (No shipped line is known to be outside the dictionary yet, so this is the one step that
   needs a temporary asset.)

## Manual device pass — conversation practice

Everything here needs a phone, a voice and a microphone; none of it is reachable from the JVM. Run it
before calling a conversation-practice change done:

1. **Model install.** Fresh install (`adb uninstall org.token.english` first), open the practice
   screen, tap the mic. First take shows the preparing spinner, not an error; the model appears under
   `/data/data/org.token.english/files/vosk/<model>/` with a `uuid` file
   (`adb shell run-as org.token.english ls files/vosk`). A second take does **not** re-copy or
   re-load it (watch logcat for a second `Model(...)` construction — there must not be one).
2. **Permission.** Deny `RECORD_AUDIO` at the prompt → the screen says the mic is blocked and offers
   the settings route; nothing crashes. Grant it from Settings and the take works without a restart.
3. **Live text.** Answer at normal speed: partial text appears while speaking (not only at the end)
   and each partial replaces the previous *partial*.
4. **Pauses keep the sentence.** Say the first half of a long turn (use a B2 interview turn), pause
   three seconds, then say the second half. The take keeps both halves — the transcript grows instead
   of restarting — and the whole sentence is graded. This is the fix for the reported «اگر مکث کنم
   جمله پاک می‌شود»; if the first half disappears, `SpeechRecognitionService` is publishing one
   segment instead of the accumulated take.
5. **Verdicts.** Answer exactly the model (CORRECT / «درست»), answer with one content word missing or
   wrong (NEAR / «نزدیک»), answer something unrelated (RETRY / «تلاش دوباره»). Each verdict shows icon **and**
   text, «تلاش دوباره» clears the previous verdict before the next take, and «ادامهٔ گفتگو» is
   available even after a NEAR so one hard sentence is never a dead end.
6. **Silence is not a wrong answer.** Start a take and say nothing, then stop: the copy must be
   «چیزی نشنیدم», never «درست نبود», and no verdict is recorded. The mic stays open while nothing has
   been recognised (an untouched take is never auto-ended); once something is recognised, ~4 s of
   quiet ends the take and grades it without a tap — the verdict must appear on its own.
7. **Dialogue.** The partner's line is spoken when a turn starts, shows its Persian gloss under the
   English, and «شنیدن دوباره» replays it. A correct reply advances to the next turn, and the
   transcript above the live turn lists what was said before.
8. **Speech rate.** Listen to a partner line: English is spoken at a learner's pace (TTS
   `LEARNER_SPEECH_RATE`, 0.75×), not native speed — the reported «نمی‌فهمم» was a rate set too high.
9. **Screen-off take.** Start a take, turn the screen off, say the answer, turn it back on: the
   notification is present while recording, the take is graded, and stopping from the notification
   ends it without leaving the mic open (the status-bar mic indicator must disappear).
10. **Backgrounding.** Leave the app mid-take (Home button): recording continues only while the
    foreground notification is up; swiping the task away or leaving the screen stops it.
11. **Missing model.** Temporarily remove the assets directory, rebuild, tap the mic: the screen
    reports the model is missing («مدل گفتار پیدا نشد») and stays usable — the rest of the app is
    unaffected.
12. **No network.** Airplane mode on: 1–11 behave identically. If anything differs, an online call
    crept into the feature and the offline rule is broken.

## Manual device pass — schema v10, restore and the dialogue mark

This is the half of the P0 task that a JVM test cannot reach: `DatabaseUpgradeTest` runs the chain on
real SQLite and `RoomMigrationTest` checks it against the exported schemas, but only an install that
already holds data exercises Room's own open path, and only a real backup round-trip proves what
travels between devices.

1. **Upgrade with real data.** Install the previous build (schema v9), finish a lesson and speak its
   dialogue through to the recap, then install the new build over it (same signing key — `adb install
   -r`, never `adb uninstall`). Home must not offer «گفتگوی این درس را تمرین کن» for that dialogue and
   the next lesson must already be open: the old preference set was imported into the
   `conversation_done` table on the first read. Then confirm the old key is gone rather than merely
   copied — `adb shell run-as org.token.english strings
   files/datastore/app_settings.preferences_pb | grep conversations_done` prints nothing.
2. **A wipe cannot be undone by the import.** Settings → «پاک‌سازی پیشرفت» on a *fresh* install that
   has not opened a lesson yet (so the legacy key was never imported), then open the lesson screen:
   nothing is owed and no old dialogue comes back. `reset()` clears the legacy key with the table.
3. **Backup and restore.** With Auto Backup enabled, `adb shell bmgr backupnow org.token.english`
   (or use device-to-device transfer to a second phone), then restore on the clean device. The
   finished dialogue must stay finished and the completed lesson must still be completed — that is
   the whole point of the move. The subscription must **not** travel: the paywall shows the same
   state as before the restore and no entitlement is granted. If a restored install reads as pro,
   the `datastore/` exclusion (`data_extraction_rules.xml`, `backup_rules.xml`) has been loosened and
   a restore has become a free subscription.
4. **The intro and the band (v15 §I-9, restore-start pass).** On the restored device the app must
   open on **Home**, never on the onboarding intro, and Home must sit at the band of the furthest
   lesson that survived the restore (`LearnerStart.needsIntro` over
   `ProgressRepository.hasLearnerData`, band from `LessonRepository.completedLevels`). Force-stop and
   reopen: still Home, and still straight away — the decision was written down, so the second launch
   must not re-read the database to take it. A restore that opens the intro means the restored
   database answered "nothing here" (`hasLearnerData()`), and a Home in the wrong band means the
   finished lessons did not come back with their levels.

## Manual device pass — rebuilding an unreadable database

The JVM suite skips the one thing that cannot be faked: a genuinely corrupt SQLite **file** (Robolectric
opens garbage as a fresh database). Reproduce it on a debug install and check the whole offer:

1. `adb shell run-as org.token.english rm -f databases/english.db databases/english.db-wal
   databases/english.db-shm`, then create a *directory* where the file should be
   (`mkdir databases/english.db`), and force-stop and reopen the app. Home must show «محتوای درس‌ها
   آماده نشد» with «تلاش دوباره», **«ساخت دوبارهٔ پایگاه داده»** and «ارتباط با پشتیبانی» — the third
   action appears for no other failure, so a bundle-only error must not show it.
2. Tap «ساخت دوبارهٔ پایگاه داده»: a confirmation names what is lost (completed lessons, reviews,
   streak) and says the broken file is kept. «انصراف» leaves the app running and repairs nothing.
3. Confirm: the app should return by itself (launcher intent, then its own process exits) and land on
   a working Home with the bundle re-seeded. Then `adb shell run-as org.token.english ls
   noBackupFilesDir/corrupt-database` still holds the old `english.db.<stamp>` — and
   `adb shell bmgr backupnow org.token.english` must not fail its 25 MB quota because of it.
