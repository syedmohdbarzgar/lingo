# Testing — how the suite got here

The root `AGENTS.md` used to carry this: a single running paragraph of every test pass, because
each one fixed something a reader of the suite would otherwise re-break. It is history, not an
instruction, so it moved here whole. **Newest first is not the order**: it reads backwards from
the present, one pass chained to the one before it with "before it". The current inventory is
[`docs/testing.md`](testing.md); the counts the docs quote are the ones `DocCodeConsistencyTest`
checks.

---

The fast gate is `./gradlew :app:testBazaarDebugUnitTest` (1066 tests / 114 classes as of the content-v122 grammar-note pass, where all 100 quick checks with «پاسخ درست نیست» got option-specific wording, the 18 lessons with the false «ساختار درست را نمی‌سازد» line and the 7 modal questions (including the valid-structure `must have been` case) now explain meaning/tense accurately, the `ContentDistributionTest` guard bans those weak phrases, and `AdBanner(Modifier.navigationBarsPadding())` lifts the banner on Settings/Vocabulary detail above the system navigation area; before it the encryption-removal and content-cleanup pass, where `ReleaseCipher`, `SecureAssets`, `SigningCertificates`, `EncryptReleaseAssetsTask` and `ReleaseCipherTest` were deleted and release assets/ad ids returned to plain files, the Iran-domestic ad probe is cached and re-checked every six minutes, with immediate invalidation on every network disconnect/reconnect and resume, so the app no longer calls aparat/digikala every 30 seconds (one new `AdPolicyTest` cache case), and content v121 cleaned all 384 review-explanation tails (no «جمله جمله»), fixed the three present-tense notes mislabelled past, rewrote the 48 role and 92 added/missing-word quick-check lines, corrected the six «close to the» alternatives and pruned 60 target-dropping alternates (guarded by a new `ContentDistributionTest` case); the ad-free offer on Home and Settings was then rebuilt as one shared high-contrast `AdFreeOfferCard` (brand fill, block icon, benefit list, single inverted action) and `ScreenSmokeTest` now pins its badge on the untrusted Home card; before it the ad-banner pass, where every Adivery banner is horizontally centered in a full-width slot and the banner touchpoints increased without touching active learning: the dock banner sits above the bottom bar on Home, Vocabulary and Progress, an inline centered banner follows today's plan on Home, Vocabulary detail and Settings get a bottom dock banner, and Review shows a banner only on its summary/done breaks (one new `AdPolicyTest` case pins the banner-route list, while the existing gate case keeps banners behind the absent-companion + real-internet + Iran-domestic probe); the ad gate is now held as a `State` and read at render/tap time so a stale graph-time Boolean cannot show an ad after the companion appears or the network drops; before it the content-quality pass, where quick-check options shuffle deterministically per lesson id with their explanations (one new `GrammarTipTest` case and a content-wide `ContentDistributionTest` case), grammar checks no longer repeat the rule template and all 92 rewritten checks explain each wrong option, all 384 vocabulary review translations carry a usage/structure note with added accepted variants, the five lesson-talking writing models were rewritten, and a `ContentDistributionTest` guard pins the banned template lines; the ad interstitial now remembers its last show and enforces the five-minute gap (`AdHost`, one new `AdPolicyTest` case), the daily reminder reads `observeStats().first()` and shares Home's 60-second «studied today» bar (one new `DailyReminderTest` case), and the stale `LingoGate` route log was removed — bundle v120; before it the ad-connectivity and release-encryption pass, where the free tier requests Adivery ads only with real internet plus an Iran-domestic reachability probe, the five new Adivery ids are stored only in the untracked ads.properties, release builds encrypt assets and ad ids with the release signing certificate while debug stays plain, and two `AdPolicyTest` cases plus three `ReleaseCipherTest` cases pin the gate and the cipher; before it the grammar-quick-check pass, where every lesson's grammar rule is followed by one short check question with a separate Persian `explanationFa` for each wrong option, stored in the existing `grammarTipFa` string (bundle v119; no schema change) — pinned by two `GrammarTipTest` cases on the parser and the per-option explanations, two `ContentValidationTest` fixtures (a rule without its check; a wrong option without its explanationFa) and one `ScreenSmokeTest` case seeing the check in the grammar stage and its wrong-option note; before it the staged-conversation pass, where a dialogue turn climbs three rungs — repeat the model, choose the right reply from four options, then type a free sentence that uses the turn's required words and word floor (keyboard-only, so the last rung works on a phone with no speech model) — with four new `ConversationPracticeViewModelTest` cases, three new `ConversationScorerTest` cases and one `ScreenSmokeTest` case seeing the three rungs and the typed free-sentence field; before it the content-floor pass, where the Persian UI's numbers became Persian digits (۰–۹) inside the bidi helpers (`BidiText`; one new `DailyGoalCopyTest` case forbids an ASCII digit in every helper), Home's full-width brand banner became one quiet status line and its secondary cards fold behind «بیشتر» (one new `ScreenSmokeTest` case), the practice verdict left the option card with «ادامه» pinned to the bottom, feedback banners announce themselves to TalkBack (`liveRegion`, `heading`, `RadioButton` options) and the correct option lost its blue border, the sound and speech settings moved to their own page reached from Settings with one new `ScreenSmokeTest` case, every tab's top bar carries the settings icon, the unused orange `Xiao*` palette is gone and the host theme is Material3 without a fixed status-bar colour, plan tags are tinted icon chips, and the paywall veil dropped from 62% to 32% — the screen pixels are still a device check, not a JVM one; before it the release-guards pass, where `rules.keep` keeps JNA, Vosk and ONNX Runtime through R8, every store gateway bounds `initialize`/`fetchPlans`/`checkSubscription` with `STORE_CALL_TIMEOUT_MS`, the Myket gateway consumes only an expired receipt and only after a successful purchase, and the daily reminder reschedules only when its own flag or hour changes; pinned by the new `ReleaseKeepRulesTest` (three cases: keep rules, timeout presence per gateway, the Myket consume rule) — the store SDKs are not on the unit-test classpath and a release APK has still not run on a device; before it the navigation pass, where the shell's moves moved into `AppNavigation` — a locked redirect pops the locked screen and Back on a locked paywall is ✕, tabs keep one Home root (`popUpTo(HOME)` with `saveState`/`restoreState`), a locked tab tap goes straight to the paywall — and the offer waits for `accessKnown`, the paywall's free card stands above the plans and closes itself when the companion unlocks the app, a purchase closes only on the store's confirmation, and the `myket` flavor drops the offer (`EXTERNAL_COMPANION_OFFER = false`); pinned by the new `AppNavigationTest` (three cases on a real `NavHostController`), four `ScreenSmokeTest` cases, two `PaywallViewModelTest` cases and one `HomeViewModelTest` case, with `PlayStoreLinkGateTest` holding the new split; before it the dialogue-length pass, where a lesson's dialogue turn count is held to the band the docs state — exactly four at A1, five or six at A2–C2 — by `ContentValidator` and by `DialogueContentTest` instead of the old floor of four, with two `ContentValidationTest` fixtures (an A1 fifth turn; an A2 four and seven beside a passing five); before it the writing-report pass, where a written text's miss names the criterion it left open — a word floor, a sentence floor or an unused structure — through `AnswerChecker.writingReport`, and the prompt lists the same criteria before the learner types, with four new `WritingExerciseTest` cases holding the report to the grader and one `ScreenSmokeTest` case seeing the criteria and the missed floor on the lesson screen; before it the compound-number pass, where `26` stopped being a digit run and reached the authored `twenty-six` — the table ended at 20 and the tens, so a number typed as digits was graded wrong on every item that accepted only the words, and the hyphen in `twenty-six` now folds to the space the table writes while `decision-making` keeps its own; before it the digit-folding pass, where a Persian or Arabic-Indic digit in an answer reaches the same reading as its ASCII form — the comprehension items ask for numbers, and the app's keyboard is Persian; before it the listening-comprehension pass, where a listening item can ask a question about the line instead of asking for the line back, and the gate refuses an item that keeps accepting its transcript (2 comprehension items, 196 dictations, pinned with the bundle); before it the page-load pass, where a download page that cannot load says so instead of showing a blank box, and the first load of that page is held to the same host rule as its navigations (one case pairing the catalog with `KittenDownloadHost`); before it the installed-variant pass, where the download screen stopped reporting a stored model as missing when the chips asked about the other variant: the archive marker names the variant on disk, and an unknown digest is reported as unknown; before it the no-voice pass, where the plan learned to say «this phone has no voice» and «this one needs a download» as two flags instead of three refused rows, with the Huawei on Android 10 pinned as having neither; before it the voice-storage pass, where the download screen started counting what a voice occupies and asking before it deletes one, and stopped reporting a stored model as missing on first open (`KittenVoiceStore.totalBytes()` with one case, the screen half unasserted); before it the force-unwrap pass, where the last two `!!`s in shipped code became bound values — both were guarded, and the guard sat away from the use, which is the shape that rots — and `DocCodeConsistencyTest` gained a case that fails on a new one (comments and strings stripped first); before it the settings-screen pass, where `SettingsScreen` gained the `vm` seam the other screens had, `FakeSettingsRepository` gained a gate that holds its read open, and one `ScreenSmokeTest` case saw both states — the loading row with no level section, then the body; before it the settings-loading pass, where Settings stopped drawing a page of defaults — level A1, 19:00, sound on — before its own record landed: `SettingsUiState.isReady` is the one question the screen asks now, and two cases pin it; before it the greeting pass, where Home's top bar stopped greeting a learner at 12:30 AM with «صبح بخیر» — the night runs across midnight and the old inline `hour < 12` did not know it, so the boundaries moved into `TimeUtil.greetingFa(hour)` with two cases (midnight, and the 5/12/18 edges plus out-of-range hours); before it the gate-waits pass, where the lock gate stopped deciding on a half-answer and then on a stale one — on the Redmi, `LingoGate: exempt` followed by `paywall` 186 ms later on every launch of an install that already had the free grant; `LockGate.locked(accessLevel, companionKnown)` waits for the answer, `describe` now says `paywall (redirected)` when the gate sent the learner there, and that line proved a second fault, a `stateIn(WhileSubscribed)` wrapper still reporting `false` after the lookup had answered — three `LockGateTest` cases pin the decision; before it the suite-inventory pass, where the Android template's last leftover, `ExampleUnitTest` (`assertEquals(4, 2 + 2)`), was deleted — it had counted as a class in every number these docs quote while asserting nothing about this app — and `DocCodeConsistencyTest` gained the case that fails when a `*Test.kt` class is named in neither `docs/testing.md` nor this file, which also named the twelve suites whose reason had lived only inside a group paragraph; before it the backup-contract pass, where `BackupContractTest` (five cases) turned the two XML rule files into a test — the database stays in the backup, `datastore/`, `vosk/` and `voices/` stay out of all three contexts, and both files must be referenced from the manifest; before it the restore-start pass, where the start question stopped being a settings flag and became the data's answer — `LearnerStartTest` (six cases) and `RestoreRecoveryTest` (three, on real Room); before it the splash-entrance pass, where `SplashEntranceTest` (four cases) proved the mark's arrival at all, because `animateFloatAsState(targetValue = 1f)` started **at** its target and the documented fade had never run; before it the
count-integrity pass, where the review session's denominator stopped looking broken: grading a card
«دوباره» appends it to the queue, so `ReviewUiState.total` grows after «شروع مرور» — the phone
showed «۱۱ پرسش» on the list and «مورد ۹ از ۱۵» inside the session, which is the re-asks and not a
miscount. `ReviewUiState.requeuedCount` now carries that number, the summary says an AGAIN card comes
back in the same sitting (at most twice, `MAX_IN_SESSION_REQUEUES`), and the progress line adds «۲
دوباره در راه» so the two figures reconcile. It came before the shape-only-verdict pass, which closed
P1 #5 of the review, the last open item: a written text that
meets its floors and anchors used to be an ordinary `CORRECT` — with a green «درست است», a spent day
claim, a raised WRITING meter and credited nodes — although the grader only ever checked **shape**
(`docs/debt.md` says a nonsense paragraph that uses the anchors passes). `AnswerChecker.writingStructuralOnly`
now separates the one writing answer that does compare against a model (a text typed back as an authored
exemplar) from a shape pass, `ExerciseOutcome.structureOnly` carries it, and `SubmitExerciseUseCase`
returns before any write when it is set: no claim, no meter, no node. The step still advances, because
the shape really was met, and both surfaces (the lesson's step and a review node card) show a neutral
banner — «ساختار درست است — محتوا داوری نشده» — plus the exemplar, instead of a success banner that
would claim the rest. Tests: one `WritingExerciseTest` case (own wording structural, exemplar not, a
miss neither), two `LessonViewModelTest` cases (a shape pass leaves claim/meter/nodes untouched; an
exemplar-typed text is still real evidence) and one `ReviewViewModelTest` case (a writing node card
writes nothing); before it the bounded-block pass, which closed P2 #6 of the review: the review screen's due list is a bound
(`DEFAULT_LIMIT` = 3 rows out of `MAX_PROBES` = 8 probes) that the UI never stated, so three rows read
as the whole backlog. `GetDueKnowledgeReviewsUseCase.queue` now returns a `DueKnowledgeQueue` carrying
`dueTotal` (every node due and unsecured), `drillableTotal` (of the probe window, those the focused
drill can serve), and the limits it was drawn under — `hidden` and `beyondProbe` are what the block
left behind, and `invoke` still returns the rows for callers that ask no more. `ReviewUiState` keeps
those counts plus `dueNodeNodes`/`nodeCardNodes`, so a session's question count (a node whose block
asks two shapes is two questions) is named separately from the node count, and the summary says «N
گره از M گرهٔ سررسید» with the cap spelled out. `ReviewEvent.ShowDue` now re-reads the graph as well
as changing phase, so a finished block reveals the next rows (or a true "nothing is due") instead of
a snapshot from before the session; the done screen names the nodes still owed when the block left
any. Tests: two `FocusPlanTest` cases (five due nodes → 3 shown, 5 drillable, 2 hidden; eleven → the
window is 8, `beyondProbe` 3, and a wider `limit` still returns 8) and two `ReviewViewModelTest`
cases (five nodes × two shapes → 6 questions from 3 nodes with `dueTotal` 5 / `dueHidden` 2, and
`ShowDue` after a finished session re-reading an emptied graph); before it the exemplar-shape pass, which closed P1 #4 of the review: `ContentValidator` checked a `writing`
exemplar's word and sentence floors but never its `mustUse` anchors, so a model could reach every floor
while modelling a structure the item marks wrong (`was … collected` for the anchor `was collected`).
The gate now requires each anchor **contiguously and in authored order** in every accepted text, the
same rule `AnswerChecker.writingMatches` grades with (the app is not a dependency of `buildSrc`, so
the word-sequence check is mirrored there and both are pinned); `AnswerChecker.writingMatches` is
`internal` so `WritingContentTest` can call it **without** the exact-accepted shortcut —
`grade(exemplar)` says CORRECT because the text equals itself, which is what hid the gap. Tests: three
`ContentValidationTest` fixtures (anchor dropped, anchor words separated, a multi-word anchor used in
order passing) and one `WritingContentTest` case over every shipped exemplar; before it the
node-evidence pass, which closed P1 #2 and #3 of the review: a due node's card now credits **the node
it was asked for**. `KnowledgeRepository.recordAttempt` takes a `targetItemId`; a targeted write credits
exactly that node (`items.filter { it.id == target }`, no `KnowledgeEvidence.itemsFor` union), while a
null target keeps the lesson-wide rule that a translation really does test the lesson's grammar. A
target the lesson does not teach writes nothing rather than guessing between siblings.
`SubmitExerciseUseCase` forwards it, `ReviewViewModel.submitNodeCard` passes `card.itemId`, and the
claim + node + meter are wrapped in `progressRepository.inTransaction` (the lesson's own pattern),
so a crash between them leaves neither a spent day-claim nor evidence for an answer the claim would
refuse — the verdict still shows, because it is formed before the write. `GetDueNodeCardsUseCase`
also tracks the exercise ids it has already asked, because two due nodes of one lesson name
overlapping evidence and the day's claim accepts one answer per exercise: a shared question is asked
once instead of appearing as two cards that cannot both count. Tests: one `NodeCardTest` case (two
due nodes never receive the same question), the existing `ReviewViewModelTest` card case now asserts
the target and the single transaction, and four `EvidenceTransactionTest` cases on real Room (a card
credits only its node, a lesson answer still credits every node of its type, a failed meter rolls the
claim and the node back, and a committed card writes all three); before it the
take-cancellation pass, which closed the residual race P0 #1 named: `TakeWindow.mayOpenMic` now
refuses a take whose **screen epoch** changed, not only one the learner ended or a newer take
replaced — `active` survives a `SpeechBus.reset()` (nothing tells the window to end a take the
service has not reached yet), so a reset during the model load used to leave may-open-mic true, the
take opened `AudioRecord` and announced «listening» on a blanked screen. Every pre-capture emission
in `SpeechRecognitionService` now goes through `publishFor(take)` — the `isPreparing` announcement,
the model-load failure, a missing model, a `Recognizer` that could not be constructed, the
permission/mic/min-buffer failures — so a late failure of an abandoned take reaches nobody, and a
last ownership gate sits immediately before `isListening = true` (bailing releases the recorder,
closes the recogniser and discards the empty WAV), and the announcement itself is written through
`publishFor(take)` — the review's remaining P0 item: a gate a few instructions earlier still left a
window in which a reset could blank the screen while the live-mic state was on its way to the bus, so
the decision and the write now happen together. `keepRecording` is only set once that gate passes.
`finishCapture` now tears the service down for the **newest** take even when its screen is gone
(otherwise an abandoned take would leave the microphone foreground type and its notification up),
while a take a newer START replaced still returns first. Four `TakeWindowTest` cases pin the policy
(reset during the load refuses the mic, a late failure of an abandoned take publishes nothing while
a fresh take still reports, and the two pre-existing endings); the service's own threading and the
mic release stay a device check. Before it the
recent-misses pass, where the miss mix stopped being only categories: Progress now lists the
**questions** behind it. `RecentMisses` (pure) folds the same window
(`MissTaxonomy.WINDOW`) into at most `DEFAULT_LIMIT` = 6 rows — one per question, newest first,
carrying the lesson's authored Persian title, the taxonomy's own category
(`categoryOf(skillOf(...))`, never a second mapping), the authored answer
(`AnswerChecker.correctAnswerText`, always the English side so a row renders LTR) and how many
times that question went wrong — and drops what the bundle can no longer name (a question or a
lesson that is gone cannot be shown honestly). `GetRecentMissesUseCase` reads the log once, caches
exercises per lesson like the profile does, and reads a lesson title only for a lesson that holds a
miss. Nothing new is written and no index is added: this is the taxonomy's bounded scan. The UI is
one card on Progress above «گراف دانش», rendered only when the list is non-empty, each row with
«تمرین» opening that lesson (`Routes.lesson`); a failed read is contained exactly like the
profile's, so the counts and tracks still render. Five `RecentMissesTest` cases pin the engine and
two `ProgressViewModelTest` cases the screen (the row reaches the state with the authored answer
and category, and an empty log yields no list rather than a placeholder); before it the
listening-card pass, where a due node's question could finally be **heard**: `listening` joined
`NodeCardPicker.ASKABLE_FORMATS`, the review card draws the lesson's own `ListeningCard` (which
moved from `feature/lesson` to `core/designsystem/component/ExerciseSurface.kt` for exactly the
reason the controls moved in the graph-card pass — `feature/` may not import `feature/`), and
`ReviewEvent.PlayNodeAudio` speaks the item's `audioText` through the `AudioPlayer` the review
screen already holds, so the card answers by typing the transcript instead of being skipped.
`ReviewUiState.isPlayingNodeAudio` stops a second tap restarting the line mid-sentence and is
cleared before the next card (a listening line still playing over the next question is noise), and
`nodeAudioAvailable` mirrors `AudioPlayer.isEnglishAvailable` so a device with no English voice
shows the transcript — the same fallback the lesson's step has — instead of a play button that
cannot speak. A `speaking` item is still unaskable (it needs a microphone and a take), which is the
one format left to the drill. One `NodeCardTest` case pins that listening is picked and speaking is
not, one that a node missing only the listening shape is served it, and one `ReviewViewModelTest`
case the session: nothing plays before the learner asks, the card speaks the item's own line, and
the typed transcript credits `LISTENING`; before it the
block pass, where a due node's card block stopped being a single question: `NodeCardPicker.pickAll`
returns **one exercise per `ExerciseFormat` the node has not been confirmed in** (the gate needs two
shapes — `KnowledgeGates.MIN_FORMATS_TO_SECURE`), capped at
`NodeCardPicker.MAX_CARDS_PER_NODE` = 2, and the authored first for a node whose mask is already
complete — so a node reviewed for a year can finally add the second shape instead of being re-asked
the shape it already has, while a third question stays the drill's job. A node with nothing askable
(the block is all listening/speaking) still contributes no card, and a node whose two cards are the
same node keeps that node's id on both — the session does not treat them as two nodes. Six
`NodeCardTest` cases pin the rule (a missing shape beats the authored first, two missing shapes are
both asked and a third is refused, a fully confirmed node gets one authored question, a
listening/speaking item is never a card, a due node becomes one card per missing shape, a node with
nothing askable yields none) and three `ReviewViewModelTest` cases the session; before it the
speech-pace pass, where the rate the app speaks at stopped being an engine-wide constant and
became a learner setting: `SpeechPace` (آهسته 0.6 · معمولی 0.75 · طبیعی 1.0) is stored as
`speech_pace` in the settings record, `EnglishApp`'s settings collector hands it to
`AppContainer.applySpeechPace`, and `TtsAudioPlayer` re-applies it on **every** utterance — so a
change is heard on the next sentence rather than at the next launch, and an install that upgrades
keeps the 0.75 it already heard (`AppSettings.speechPace` is defaulted, so no migration). The value
is what the tests pin: four `SpeechPaceTest` cases (the default is the shipped rate, the steps
ascend and never fall below the ~0.6 slurring floor, a stored name is read while a missing or
corrupt one falls back to the default, an older settings record parses to 0.75) and one
`SettingsViewModelTest` case (the choice is persisted and rendered). The player applying it to the
engine is a device check — the TTS engine is not reachable from the JVM suite — and the container
never creates the player just to hand it a number (`lazy.isInitialized()`), because binding the
engine at launch is a startup cost for a rate no screen uses until the first lesson. `AudioPlayer`
gained `setSpeechRate`; every English utterance already goes through that one seam (lesson audio, a
word's pronunciation, the dialogue's partner line), which is why one value covers all of them;
before it the
graph-card pass, where the review session stopped ending at the last word: a due curriculum node's
own exercise is now queued as a card (`NodeExerciseCard`) after the word cards and graded through
`SubmitExerciseUseCase` — the lesson's own evidence path — so review practice finally confirms a
*format* (`KnowledgeGates.MIN_FORMATS_TO_SECURE`), which a word card may never do because recall is
not transfer. `NodeCardPicker` decides which exercise: one a card can ask (never a speaking item, which needs the
microphone — and at that point not a listening item either, since the review screen would not play
it; the listening-card pass closed that),
preferring a format the node has not been confirmed in and otherwise keeping the lesson's authored
order; a node with nothing askable is dropped and left to the focused drill.
`GetDueNodeCardsUseCase` builds the card from the drill's own exercise subset
(`DueKnowledgeReview.exerciseIds`), never from a guess. The shared answer controls and the cue moved
out of `feature/lesson` into `core/designsystem/component` (`ExerciseOption`, `AnswerField`,
`ExercisePrompt`) — `feature/review` and `feature/onboarding` were importing them from another
feature, which is the import §3 forbids, and the card must ask its question exactly as the lesson
does. Five `NodeCardTest` cases pin the picker and the card's construction and two
`ReviewViewModelTest` cases the session (the graph's question follows the words and its answer
credits the node's format and claims the day; a wrong answer names the authored answer and still
moves the graph); before it the
word-ownership pass (bundle v82), where a review card stopped crediting every vocabulary node its
lesson owns: three lessons (`c1.phrasal-idioms`, `c2.nuance`, `c2.collocation`) own two each, so
reviewing «subtle» raised `vocab.semantic-precision` *and* `vocab.connotation` — one word, two
claims. A vocabulary node now names the headwords it teaches (`KnowledgeItem.words`, authored in
`knowledge.json`), `KnowledgeRepository.recordRecall` takes the card's id and resolves it to its
word, and `KnowledgeEvidence.itemsForCard` credits the node that names it and nothing else — a word
no node claims credits none, so the graph stays out of a claim it cannot support instead of guessing
between two. The authoring side is a gate, not a convention: `ContentValidator` refuses a node
naming a word its own lessons do not ship, any non-vocabulary node naming a word, and on a two-node
lesson a word claimed by both or by neither, with four `ContentValidationTest` fixtures and one
`ContentDistributionTest` case holding the shipped bundle to it. Storage is schema v10 → v11 (one
additive `wordsJson` column defaulted to `'[]'`, so an upgrading install credits nothing rather than
wrongly until it re-seeds) and `RoomMigrationTest` reads the step off the exported schema as it does
every other. Before it the
writing-coverage pass, where the type stopped being skippable: v79 shipped six texts, one
per level, in the six lessons whose topic was plainly a piece of writing — and nothing stopped a
later pass from dropping one, which would leave that level's writing step only ever asking for a
sentence. Each level got a **second** text in a different lesson asking for a different structure
(a routine at A1, a past event at A2, an experience at B1, a report paragraph at B2, an argument at
C1, a narrative analysis at C2), and `WritingContentTest` now makes that structural: every level
ships **two** `writing` items asking for different structures, no lesson asks for two texts, every exemplar is accepted by its
own item, the floors stay at 8 words and 2 sentences, and two items of one level may not share an
anchor set. Before it the closest-answer pass, where the reply the feedback speaks about stopped being whichever the bundle
listed first: a turn authored with two equivalent answers can give both the same verdict, so
`ConversationScorer.bestTarget` now breaks an equal verdict by **keyword coverage** and then by
**similarity** — the two signals the verdict itself was formed on — and only a genuine tie keeps the
authored order (`minWith`, stable on equal keys). It matters because `SpokenWordFeedback` marks the
take against exactly that sentence: with the old `minByOrNull { assess(...).ordinal }` a take that
had clearly attempted the second reply had its missed words named from the first. Three
`ConversationScorerTest` cases pin it (the closer of two near misses, a retry that names the reply
it was closer to rather than the first listed, and a better verdict never traded for better
coverage). Before it the
independent-day pass, where the difficulty audit stopped counting one learner's taps as separate
observations: an answer is evidence only if it is the **first of its learner-local calendar day**,
so `DifficultyAudit.report` now takes a `dayKey: (Long) -> Int` — required, never defaulted, because
a UTC default is the bug — which `GetDifficultyAuditUseCase` fills with `TimeUtil.dateKey`. Retries
stay in the log as diagnostics (`attempts`, `misses`, `medianGapMs`) while `independent`,
`independentMisses`, `days` and `accuracy` are what a verdict reads; the bar is still eight of them
over two days, which now means eight distinct days, and `docs/debt.md` says so. Four
`DifficultyAuditTest` cases pin it (a same-day retry is not a second observation, 22:00 and 01:00
Tehran are two days although one UTC day, and a 23- or 25-hour Berlin daylight-saving day is one),
and the whole class now runs in Tehran's zone. Before it the
writing-anchor pass (bundle v81), where a `mustUse` anchor stopped being a bag of words: separate
anchors may still sit in any sentence and in any order, but the words *inside* one anchor must be
adjacent in that order, so `was collected` is the passive and «the survey was useful … we collected
the forms» is not. Two anchors were single auxiliaries and are now the phrases they stood in for —
`have` → `have travelled` at `b1.experiences` (its exemplar already wrote it) and `had` →
`had been` at `c2.narrative`, whose exemplar now says it contiguously — because a word that only
*marks* a tense is met by possession or by a plain past. Three `WritingExerciseTest` cases pin the
rule (scattered words, reversed order, an auxiliary alone). Before it the
abandoned-take pass, where a take the learner walked away from stopped being able to report:
one question — "may this take still speak?" — is now `TakeWindow` in `core/audio`, because the
take that ends and the take that is abandoned were the same value before it. `SpeechBus.epoch`
is bumped by every `reset()`, the service's capture loop leaves when its take is abandoned (so
the mic is released, not held until the silence fuse), every emission in that loop goes through
`publishFor(take)` rather than straight to the bus, and `cleanup` **discards** an unowned
recorder instead of `finish()`-ing it — patching the WAV sizes of a take nobody wants is how a
cancelled take used to leave a playable file in the cache. `SpeechRecognitionService.stop()` is a
no-op when `SpeechBus.isLive()` is false, because `startService` on a dead service *creates* it
and flashes a notification just to tear itself down, while `start()` announces `isPreparing`
before queueing the intent so a screen that leaves immediately still finds something to cancel.
`LessonViewModel` keeps its own half: a take is owned by the item it was said for
(`takeExerciseId`), so a late emission cannot hand the next exercise another one's words or
WAV. Eight `TakeWindowTest` cases pin the two endings, the abandoned take's silence, the
newer-take hand-off, a take begun after an abandonment and the epoch bump `reset()` makes; two
`LessonViewModelTest` cases the screen's half (a lesson left mid-take neither grades the late
take nor offers its audio, and accepting an item with `ContinueUnassessed` cancels the open take
and stays unassessed). Before it the
touch-target pass, where the one component every level picker and filter is built from stopped being
too small to hit: `AppChip` is a 6dp-padded `labelMedium` pill, about 32dp tall, and `Modifier.clickable`
— unlike a Material component — does not grow a target, so the chips in Settings' level picker and in
the vocabulary browser's level row sat under the 48dp bar AGENTS §6 sets. The floor now belongs to the
tappable half only (`TouchTargetMin` via `sizeIn`, with the click moved to the wrapper `Box`), which is
what keeps a metadata chip — the part-of-speech and collocation labels, which are not tappable — a chip
instead of a 48dp band in a row of three. `ChipTouchTargetTest` measures both directions on the host
JVM through the merged semantics node: a tappable chip clears 48dp, a label chip stays under it.
Before it the vocabulary-search pass, where the word browser's box stopped treating the bundle's spelling as the
only spelling: `VocabularySearch` folds the two spellings a Persian keyboard produces (the Arabic
ك/ي onto ک/ی), drops the ZWNJ, the harakat, the tatweel and the hamza-bearing alefs, and turns
Persian digits into ASCII — «كتاب», «میروم» and «۹» now find what «کتاب», «می‌روم» and «9» find —
and then ranks what it finds (headword, then a token of it, then anywhere in it, then the Persian
meaning, then an example sentence, the authored order kept inside a tier and a miss dropped), which
is what makes «مهندس» answer «engineer» instead of a sentence ten entries later. The same pass gave
the browser the one other axis a 1154-word list needs: a level filter applied **before** the ranking
(`VocabularySearch.browse`), because a headword outside the chosen level is not a better hit than a
meaning inside it — it is not a hit at all. The chips are read from the words rather than from the
enum (`VocabularyUiState.levels`), so no tap can land on a guaranteed-empty list, and a filtered empty
state names the level and offers «نمایش همهٔ سطح‌ها» back. Eleven `VocabularySearchTest` cases pin
the fold, the tiers and the filter, and five `VocabularyViewModelTest` cases the browser's half (the
Arabic kaf reaches the word, a headword outranks an example, the row lists only the levels that
ship, and the level and the query narrow together). Before it the
writing-coverage pass (bundle v80), where the type stopped being skippable: v79 shipped six texts, one
per level, in the six lessons whose topic was plainly a piece of writing — and nothing stopped a later
pass from dropping one, which would leave that level's writing step only ever asking for a sentence.
Each level got a **second** text in a different lesson asking for a different structure (a routine at
A1, a past event at A2, an experience at B1, a report paragraph at B2, an argument at C1, a narrative
analysis at C2), and the new `WritingContentTest` makes that structural: every level ships at least one
`writing` item, no lesson asks for two texts, every exemplar is accepted by its own item, the floors
stay at 8 words and 2 sentences, and two items of one level may not share an anchor set. Before it
the writing-type pass (bundle v79), where the last format the exercise model had room for shipped with
content that asks for it: `Exercise.Writing` is a short **connected text** (two or three sentences),
and it differs from `sentence_production` in exactly the two ways a text differs from a sentence —
anchors may sit in **any** sentence rather than in order, and the answer must reach a sentence floor
as well as a word floor, so one run-on carrying every anchor fails (`AnswerChecker.writingMatches`).
The validator holds an item to the bar its learner is held to (English anchors, `minWords` ≥ 8,
`minSentences` ≥ 2, an exemplar that passes both floors), the type is its own evidence format
(`WRITING_TEXT`, appended so the persisted format bits keep their meaning) and credits `PRODUCTION`,
and six items ship — one per level — written from their lesson's own words and grammar tip. Twelve
`WritingExerciseTest` cases pin the grading, the parser and the format; three `ContentValidationTest`
fixtures the validator's refusals; two `LessonViewModelTest` cases the wiring (a text that reaches both
floors is a hit and credits WRITING, a single run-on comes back) — and five `WritingContentTest` cases
hold the shipped bundle to the same rules. Before it the
word-level-feedback pass, where the verdict stopped being the last word: the new
`SpokenWordFeedback` marks the take against the model sentence word by word, with the scorer's own
normalisation, contraction expansion, dialect/homophone fold and one-edit tolerance, so feedback can
never disagree with the verdict that produced it. Two rules make it actionable rather than nagging —
**one-to-one consumption** (each heard word satisfies one model word, so a doubled `very` said once
leaves one unheard) and **order-blindness** (the scorer forgives a reordering, so a mark may not
punish one), and only content words are named: a dropped article is marked, never reported.
`ConversationScorer.bestTarget` names the reply the verdict was formed on and `isContentWord`
exposes the stoplist, so the lesson's `speaking` card and every dialogue turn name the same words
under the same banner; a hit and a typed answer both clear the list. Nine `SpokenWordFeedbackTest`
cases pin the marking, three `LessonViewModelTest` cases the wiring (a near take names its missing
word, a retry names every content word, a hit has none and moving on carries none), and two
`ConversationPracticeViewModelTest` cases the dialogue's half. Before it the
spoken-turn-playback pass, which finished the audio seam the take-audio pass opened: the dialogue's
turn also writes the PCM the recogniser hears (`TakeRecorder` is the same class), so
`ConversationPracticeViewModel` mirrors `takePath` into its own state, `LearnerTake` offers
«پخش صدای خودت» under the transcript once the take is over, and `PlayTake`/`StopTakePlayback` go
through the existing `VoiceNote` seam — a typed answer has no audio and offers nothing, and moving
to the next turn silences the previous one. Four `ConversationPracticeViewModelTest` cases pin it
(the file reaches the state and the player is asked for that exact path, a take with no audio hands
the player nothing, a typed answer clears the path, and advancing stops playback). Before it the
take-audio pass, where the graded speaking take got its audio back: `TakeRecorder` writes the
recogniser's own PCM to a mono 16 kHz WAV — the header twice, placeholder sizes first and the real
ones at the end of the take — so one capture is both judged and hearable, instead of the two passes
(record-and-compare, or grade-and-lose-the-voice) the app had before. The service appends the same
buffer it feeds Vosk, closes the file **before** publishing the emission that ends the take, and
hands its path over in that emission; `SpeechBus.reset()` deletes it, because the take belongs to the
item it was said for. Six `TakeAudioTest` cases read the file back rather than trusting a byte count
(a canonical header, sizes patched to what was appended, an empty take leaving no file, discard, a
second take not inheriting the first, a missing directory), and three `LessonViewModelTest` cases
pin the wiring: the file reaches the state and the player is asked for that exact path, a take with
no audio offers no button, and moving on silences it. Before it the
spoken-lesson pass, where the lesson's `speaking` item stopped being self-assessed: it takes the
same offline recogniser the dialogue uses and `ConversationScorer` grades the take — `CORRECT` and
`NEAR` are a hit written as ordinary evidence (the transcript is even the answer `lesson_attempt`
saves, so a reopened step resumes from the words that were actually said), `RETRY` is a miss on the
lesson's own bar that writes nothing at all, a take with no words is `unheard` and a broken one is
an app failure that is never scored, and an install without the model still gets «ادامه بدون سنجش».
The state types and the bus moved from `feature/conversation` to `core/audio`, because two features
now speak through the seam and `feature/` may not import `feature/`; the eleven cases that pin it run
over `FakeSpeech`, which publishes exactly what the service publishes. Before it the
word-practice pass, where a word can no longer be taught and never asked: 133 words across 75
lessons (A1 16, A2 15, B1 28, B2 22, C1 31, C2 21) were met in the word list and then not again
until the review queue, so each got a `word_recall` in its own lesson, built from the entry's own
authored `translation` and `explanationFa` — nothing invented — and one new `VocabularyContentTest`
case makes it structural: every word a lesson ships must appear (inflection-tolerant, with the
existing irregular allowlist) in that lesson's exercise English **or** be one of their accepted
answers (3014 → 3147 exercises, bundle v78). Before it the B1/B2-hard-choice pass, where the last 42 lessons whose choices were glosses got the hard item they
were missing: 20 B1 and 22 B2 lessons shipped three «What does X mean?» choices, every one authored
1, so the selector had nothing to move to. Each got an item at 3 that reads the lesson's
own **grammar** node in its own vocabulary (`A transfer fee of five dollars is charged`, `had
better greet your host`, `must be recycled` against `must recycle`, `has been verified` with
`since`, `Were the subsidy withdrawn`), so **no lesson in the bundle is flat any more** and
`ContentDistributionTest` asserts it lesson by lesson (2972 → 3014 exercises, bundle v77). Before it
the A1/A2-choice pass, where each of 41 such lessons got one item at 2 in which **the
sentence decides the word** — four of the lesson's own words of the same part of speech, one of
which the context picks out (`The ______ says "meow"` → cat, `I am crying because I am cutting an
______` → onion, `Please open the ______; the room is very hot` → window against door, `Could you
______ me your pen for a minute` → lend against borrow, `I ______ tea to coffee` → prefer, `Our
______ trains the team twice a week` → coach), skill staying `VOCABULARY` because the item tests
the word in a sentence rather than glossed. The 854 choice items were rebalanced (425 answers moved)
and **all 37** of A1's and **all 32** of A2's choice lessons now disagree about difficulty, which
`ContentDistributionTest` asserts and proves on `a1.animals` and `a2.work` (2931 → 2972 exercises,
bundle v76). Before it the C2-hard-choice pass, where the last level whose recognition could not rise got the item it was
missing: the v71 read left 21 of C2's 30 lessons with their hard item only in a blank or a
production, and the selector raises the level **within a format**, so those 21 could not raise
recognition however consolidated the meter was. Each got one authored choice item at 3 in the
level's own hard-end shape — four grammatical options where the context decides, never "which
sentence is correct" (that shape is a 2, because three of its four options break the structure
outright): `a number of` against `the number of`, the mixed conditional the word "today" decides,
inversion after `Not until`, `may have been read` against `may have read`, `either … or` agreement,
`used to` for a state against `would` for a habit, `cannot` as deduction against `must not` as
prohibition. 2910 → 2931 exercises and **all 30** of C2's choice lessons now disagree about
difficulty, which `ContentDistributionTest` asserts (bundle v75). Before it the graph-label pass, where the curriculum graph's own promises were counted instead of trusted:
a prerequisite is a claim about order, so `PrerequisiteEngine` turns an unmet one into a
`REMEDIATE` action — and two B2 vocabulary nodes required the two C1 nodes of `c1.phrasal-idioms`,
which sent a learner studying `b2.idioms` or `b2.phrasal-verbs` a whole level up. The honest target
is the node before it in the chain, so `vocab.common-idioms` now follows `vocab.film-reviews` and
`vocab.common-phrasal-verbs` follows `vocab.common-idioms`. The same count found two grammar nodes
levelled B2 while their first lesson was a B1 one (`grammar.passive-with-modals` at
`b1.environment`, `grammar.used-to-and-would` at `b1.eating-habits`), so both are B1; a node's level
says where it is introduced. Two `ContentDistributionTest` cases now fail the build on either slip
(bundle v74). Before it the two-format-reachability pass, where the graph's other half was finally measured instead of
assumed: securing a node needs two exercise formats (`KnowledgeGates.MIN_FORMATS_TO_SECURE`), so
a node its lessons only ever ask one way can never be secured — and seven were in exactly that
state. Five A1 vocabulary nodes were credited only by a listening item, because the lesson's
«What does X mean?» choice was tagged `GRAMMAR` while `AnswerChecker.heuristicMc` reads a
Persian-option question as vocabulary; two B2 discourse nodes were credited only by a spoken
dialogue turn, because their typed translation carried a `VOCABULARY` override and `skillOf`'s own
default for a translation is `WRITING`. Seven tags changed, no item was added, and
`ContentDistributionTest` now fails when a node is reachable in fewer than two formats (bundle
v73). Before it the A1/A2-difficulty pass, where the last two seeded levels were read item by item and **no level is
seeded any more**: their band of 1..2 makes the only question "first encounter, or one step past
it", so the 2 went to a blank that tests a structure (`I play football ______ Friday`), a choice
where two options are grammatical and the context decides (`I bought a book. The book is on the
table`, `a university student`), a choice that reads a sentence or a passage instead of a word, a
listening line with two clauses, and the request whose politeness is the point; a word's meaning, a
spelling, a number and a single-clause line stayed at 1. 97 A1 and 105 A2 items were raised (A1 is
175/324, A2 120/368), 17 of A1's 30 and 11 of A2's 30 choice lessons now disagree about difficulty,
and `ContentDistributionTest` pins all six levels — plus, on `a1.articles` and `a2.city-life`, the
consequence: a consolidated recognition meter meets the article/ comparative choice, a shaky one the
word-meaning item. Before it the mastery-matrix pass, where the selector's two axes were finally pinned cell by cell instead of one
rule at a time: eight `AdaptiveExerciseSelectorTest` cases cover the four cells of weak/consolidated
× easy/hard — a weak meter over an interleaved list leads with the easy end, a consolidated one with
the hard end, and neither end is a filter, so a lesson made only of hard items (or only easy ones)
still runs in its authored order — plus mixed dimensions (a weak band ascends, a consolidated band
descends, neither borrowing the other's order), dimensions with no evidence (they keep authored order
and gain no direction), and the permutation over every meter from 0f to 1f (the boundary values 0.84
and 0.85 included). Before it the difficulty-audit pass, where the authored number finally has a read that checks it instead of a
second guess: the new `DifficultyAudit` engine folds the answer log into per-item accuracy, thinking
time and day span — `lesson_attempt` has stored every answer's exercise, verdict and time since v9,
so **nothing new is recorded** — and proposes nothing below `MIN_ATTEMPTS` (8) answers over
`MIN_DAYS` (2) days, never above the item's level band and never below its floor. Twelve
`DifficultyAuditTest` cases pin the two refusals (one answer; eight answers in one sitting), both
directions (an A1 item authored 1 missed half the time asks for a harder number, a B1 item authored 3
answered always right for an easier one), the quiet middle, `GetDifficultyAuditUseCase` joining the
log to the authored difficulty and the lesson's level, a break dropped from the timing median, an
exercise that left the bundle skipped, and the per-level fold. The audit only reads: content stays
hand-judged, and a suggestion is a candidate for the next authoring pass. Before it the
evidence-boundary pass, where the selector stopped deciding from a number: a dimension's mastery
reads 0f both when it was never assessed and when it was and the answer was wrong, so a lesson with
one shaky recall item had its never-asked sentence-production pushed to the front — material nobody
had looked at outranked the one gap the session had actually observed. `AdaptiveExerciseSelector`
now classifies every item by `MasteryProfile.isEstablished()` first: **weak** (assessed, below the
bar) leads, weakest first and from its easy end; **unseen** is neutral and keeps its authored
position; **consolidated** sinks and is served from its hard end. A proven 0f is therefore weak
*with evidence* — it leads and still starts easy — while an absent dimension is never called weak.
Three `AdaptiveExerciseSelectorTest` cases pin it: an unseen dimension is not promoted over a proven
gap, a proven zero leads from its easy end, and unseen dimensions keep authored order among
themselves while a gap leads. Before it the C2-difficulty pass, where the last level with no hand judgement was read item by item. C2's floor is
2 like C1's, so the hard end is the structure the level is built on — inversion after a negative
adverbial, the mixed and unreal conditional, the quantifier-phrase agreement trap — the reading
questions that ask what a passage implies rather than a fact, and the metalanguage items where a
near-synonym would be wrong; 18 one-clause sentence productions came down to 2. C2 is 411/44
from 430/25 at that point, 9 of its 30 choice lessons disagreed about difficulty, and on
`c2.literature` a consolidated recognition meter is served `ex.08` (the narrator's tone against the
passage's optimism) while a shaky one starts at the vocabulary item — the lesson's only hard choice
item then.
A1 and A2 are now the only levels still entirely seeded. Before it the
hard-end-choice pass, where C1 got the hard item its axis was missing: the v69 read left 22 of the
level's 31 lessons with no multiple-choice item at 3, so the selector could not raise recognition
there however consolidated the meter was. Each of those lessons got one authored choice item of the
shape the level's own hard items already had — four grammatical options where the context decides,
never "which sentence is correct" (that was judged 2, because three of its four options break the
structure outright): `Under no circumstances should…`, `Had we settled in March…`, `Were the
premise false…`, `The editor, who approved the story,…`, `do not have to` against `must not`. The
792 choice items were rebalanced afterwards (352 answers moved) and `ContentDistributionTest` now
asserts that **all 31** C1 lessons disagree about difficulty, not 9. Before it the C1-difficulty
pass, where the third level was read item by item and the case that guards the axis began pinning
three levels — 10 of B1's 30 lessons, 10 of B2's 32 and then 9 of C1's 31 — each disagreeing in a
different place, which is what made them three facts rather than one repeated. C1's floor is 2, so its axis is
*typical C1 against the hard end of C1*: the inversion and mixed-conditional structures the level is
built on (in a choice, a blank, a translation or out loud), the reading questions that ask for the
author's purpose or the consequence instead of a fact, and the metalanguage items that name a
device. On `c1.statistics` a consolidated recall meter is served `Neither of the samples was
significant` — the agreement trap — while a shaky one starts at `The data show that the effect is
small`; the 22 one-structure sentence productions dropped to 2, the rule B1's pass set. Before it
the B2-difficulty pass, where the second level was read item by item and B1 and B2 turned out to
disagree in different places. B1's axis is inside the multiple-choice drills, so on `b1.work` a
consolidated recognition meter is served
`ex.02` (reported speech plus past perfect) while a shaky one starts at the easy end; B2's is inside
the fill-in-the-blank drills, so on `b2.problems` a consolidated recall meter is served `ex.10` (the
passive with `since`) and a shaky one starts at the blank that tests a word — because at B2 a blank
that tests a structure is the hard end and a blank that tests a word is the easy end, which the seed
had called equally easy. All three reorders are permutations, and the seeded levels (A1, A2, C2) still
prove they cannot reorder a format at all. Before it the
difficulty-in-the-bundle pass, where the authored number's effect is measured on the shipped content
rather than on a fixture: one `ContentDistributionTest` case proves that B1 — the first level read item
by item — is the only level whose choice items disagree about difficulty (10 of its 30 lessons), and
that on `b1.work` a consolidated recognition meter is served its hardest choice item (`ex.02`) while a
shaky one starts at the easy end — reordering without dropping or duplicating anything. It also
states where the axis does not exist yet: the seeded levels give every choice item of a level the same
number, so a hand-judged level moves those counts and must update the case. Before it the
shared-steering pass, where the rule that turns the miss mix into an ordering key moved out of the
two comparators that had each grown their own copy: `MissTaxonomy.weakestCategory` / `rank` /
`gapSuffix` is now what both the planner and the review screen's due list call, so one weakness
cannot get two spellings and one rule cannot drift in two directions. One case in `MissTaxonomyTest`
(a clean window steers nothing) and one in `ReviewViewModelTest` for the tab's half of the v65
vocabulary-node promise — a card from `a2.airport`, one of the 35 lessons that used to own only
grammar nodes, sits in the review queue and its grade is credited to that lesson. Before it the
authored-difficulty pass, where the bundle gained the one axis the selector was missing: every
exercise carries a `difficulty` (1..3, **relative to its own lesson's level**), so
`AdaptiveExerciseSelector` can raise or lower the level — the easy end while a dimension is shaky,
the hard end once it is consolidated, and the authored order when there is no evidence at all. Three
cases in `AdaptiveExerciseSelectorTest` pin the two ends and the no-evidence pass-through, two
`ContentValidationTest` fixtures the missing and out-of-range values, and one case checks every
shipped item against its own level's band. Before it the miss-driven drill pass, where the review
screen's due list got the same steering the day's plan already had: among nodes owed since the same midnight — equally urgent, so equally eligible — the one
training the learner's weakest category leads, and one row says why (`… · ضعف اخیر: واژگان`). It never
changes urgency (a node owed longer still comes first: an overdue interval is what retention pays for,
a miss count is one window of evidence), invents nothing and drops nothing. Four cases in
`FocusPlanTest` pin it — the reorder, the label on exactly one row, the older date still winning, and a
profile read that throws leaving the plain overdue list standing. Before it the vocabulary-node pass,
where the 35 lessons that shipped words with no VOCABULARY node got one each —
titled by their own lesson, chained onto the vocabulary node of the lesson before them in their level
(and a level's first lesson onto the level below) — so a card from those lessons finally moves the
node it is evidence about instead of grading into nothing, with `ContentDistributionTest` failing the
build when a lesson ships words and no node. Four cases then closed the attribution block: one in
`KnowledgeEngineTest` for a lesson that owns **two** vocabulary nodes (credited twice — the bounded
over-credit `docs/debt.md` accepts), two in `EvidenceTransactionTest` on real Room for the grades
(GOOD, EASY and HARD are three hits on the node; AGAIN is a miss that still reschedules the card),
and one in `FocusPlanTest` for the review list's shape (three rows drawn from the eight most overdue
nodes, not the probe budget).
Before it the miss-driven-plan pass, where the error
taxonomy stopped being a report and started steering the day:
`GetTodayPlanUseCase` reads the mix through `GetMissProfileUseCase` and `AdaptiveLearningPlanner`
orders the plan *within one priority* by the weakest category and names the gap on the action that
answers it — never inventing, dropping or re-prioritising one, steering nothing when the window holds
no miss, and degrading to the unsteered plan when the profile cannot be read. Four cases in
`AdaptiveLearningPlannerTest` (the reorder, the one named action, the clean window, review still
leading) and three in the new `MissDrivenPlanTest` (the mix reaches the plan, an empty log changes
nothing, a failed read keeps the graph's plan), with the category's Persian name moved to
`MissTaxonomy.labelFa` so Progress and the plan cannot call one gap two things. Before it the
card-attribution pass, where a review card is evidence only for its lesson's node of its **own**
knowledge type (`KnowledgeEvidence.itemsForCard`): no by-skill pass and no whole-lesson fallback,
because the 35 lessons that shipped words with no VOCABULARY node had grammar nodes that *list*
`VOCABULARY` in `skills`, so both broader rules credited exactly the wrong nodes — reviewing «airport»
raised `grammar.future-will` while the recalled word had no node at all. Three cases in
`KnowledgeEngineTest` (type-only, no fallback, the by-skill node refused while the exercise rule still
reaches it), one in `EvidenceTransactionTest` on real Room (the grammar node is untouched, the card
and its meter are not), an assertion in `LearningPathJourneyTest` that the card's recall lands on its
vocabulary node, and one in `FocusPlanTest` for a due node with no exercise about it; the counts
those four documents quote are now guarded by a case that counts the annotations. Before it the
miss-taxonomy card pass, where the taxonomy stopped being lesson-only: a review card is classified by
its item's content type (vocabulary or grammar — the only two things a recall card can train), GOOD
and EASY are the hits via one `ReviewResult.isSuccess`, a grade whose item left the queue is dropped
rather than guessed, and both sources are pooled and trimmed to one window so a review-only week
keeps the mix moving — three cases in `MissTaxonomyTest` and three in `ProgressViewModelTest`
(cards reach the state, cards alone move it, lessons and cards are one window). `TransactionCoverageTest`
also had to learn that a `recent*` repository method is a read, not a write. Before it the
review→graph pass, where a review grade is finally folded into the reviewed word's curriculum node
inside the card's own transaction — with **no** exercise format, because a card is recall and not the
*transfer* claim the format mask means; `EvidenceTransactionTest` proves the rollback of the node write
and `ReviewViewModelTest` the wiring. The same pass closed the other direction: a due node's own
exercises are now served, listed on the review screen through `GetDueKnowledgeReviewsUseCase` and
opened as the focused drill — four cases in `FocusPlanTest` (due middle band drilled, secured node
refused, the list's filters and order, a graph still inside its intervals), one in
`ReviewViewModelTest` (the node sits beside the cards) and one in `ScreenSmokeTest` (the row and its
CTA). The same pass then made that work stay current: the review summary re-reads both queues on
resume (never mid-session — three `ReviewViewModelTest` cases pin the re-read, the untouched session
and `ShowDue` returning the finished screen to the due list) and the finished screen offers that
return only when nodes are actually owed. Before it, the error-taxonomy pass started the roadmap's
next item: the new `MissTaxonomy` engine classifies each recent lesson answer by its exercise's
skill (vocabulary, grammar, comprehension, production) and `GetMissProfileUseCase` folds the window
into a mix Progress renders — six cases in `MissTaxonomyTest` (the skill mapping, the counts, the
miss-count "weakest" rule, absent categories, stale content, the five-answer bar) and one in
`ProgressViewModelTest` (the mix reaches the state). Before it the splash-hand-off pass, whose new class
`SplashHandOffTest` pins the API 34 boundary of the fade — below
34 the finishing splash declares it, from 34 the entered activity does, and declaring both would
fight over one transition; the pixels are still a device check (`docs/debt.md`). Before it the
database-rebuild pass, where a seed failure is classified — `ContentFailure` — and Home offers the
rebuild only for the one case a retry cannot fix: four cases in `HomeViewModelTest` (offered only
for the database, restart after a move, an honest failure when nothing moved, and a relaunch that
cannot be queued leaving a manual-restart message instead of a dead button) and one in
`ScreenSmokeTest` (the action, its confirmation, and the dismiss that does nothing). Before it the
content-recovery pass, where `ContentSeederTest` covers the failures around the bundle write — an
unreadable asset, a malformed one, a crash between the content transaction and its stamp — and
`ContentRecoveryTest` proves that a database file which cannot be opened ends the seed in `FAILED`
rather than a crash or a `LOADING` no screen can leave, that the failure is `DATABASE_UNREADABLE`,
and that the repair moves the file aside so the next container seeds; before it the
conversation-mark pass, where the finished-dialogue set leaves the backup-excluded preferences file
for Room (`conversation_done`, schema v9→v10) and is written inside the final turn's own
transaction — a case in `EvidenceTransactionTest` proves a crash there leaves the dialogue unmarked,
and `DatabaseUpgradeTest`/`RoomMigrationTest` cover the step and its one-time import of the old
key; before it the
content-status pass, where a failed bundle write stops being an endless spinner or a false empty
state on the lesson, the placement test and conversation practice and becomes a named, re-seeding
retry; before it the
atomic-evidence pass: `AnswerTransactionTest` proves on real Room that a crash inside a lesson
answer rolls back the claim, the graph, the meter and the history together, `EvidenceTransactionTest`
does the same for a review grade and a conversation turn, `LessonCompletionTransactionTest` for
finishing a lesson (stamp, queued words, cursor), `PlacementSeedTransactionTest` for the placement
calibration, `TransactionCoverageTest` fails when a use case writes several tables without
`inTransaction`, and two cases in `LessonViewModelTest` pin
the wiring; before it, the Phase-3 content pass had added eight cases to
`ContentValidationTest` — one fixture per new
semantic rule in `ContentValidator`, plus a guard that a hyphen is never a finding; the Phase-2
persistence pass had added — `EvidenceRuleTest` pins that one answer per exercise per day is evidence,
`LessonMasteryTest` that finished steps are not mastery, and `LearningPersistenceTest` that a
reopened step resumes on the first *unanswered* question, that every graded answer is appended with
its step, and that a finished step's completion time is recorded once and survives a restart;
`LoadFailureTest` pins that a failed
local read becomes a state the screen can show and retry rather than a spinner nobody can leave (and
two cases in `LessonViewModelTest` and one in `PlacementViewModelTest` extend that to the lesson
and the placement test, the two screens whose loads had no guard at all, plus a dimension write
that fails without eating the verdict) —
one active stage at a time across the eight-step lesson, no trial on a fresh
install, the per-flavor «ارتباط با ناشر» store page, the
per-lesson dialogue with its scene and roles, the conversation gate that keeps the next lesson shut
until that dialogue is spoken, and the Vosk verdict engine, whose recogniser half is device-only by
nature); the full inventory and ViewModel/fake conventions are in
[`docs/testing.md`](docs/testing.md). Content tests read assets through `File`, so run them with
`--rerun`. There is no instrumented suite (the template was removed, not kept as a false signal).
