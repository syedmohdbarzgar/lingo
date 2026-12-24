# Learning-effectiveness audit

> Does the app teach? This file answers only with things that can be read out of the shipped bundle and
> the engines' own code. It deliberately does **not** claim effectiveness from tests, streaks, exercise
> counts or lesson completion — those are activity, not learning. The study that would settle the
> complaint is in [`evaluation-protocol.md`](evaluation-protocol.md).

## The shipped material (measured from `assets/content`)

3171 exercises across 192 lessons, bundle v112:

| Format | Items | Share | What a learner actually does |
|---|---|---|---|
| `speaking` | 1052 | 33.2 % | Says a sentence out loud; graded from the recogniser's transcript |
| `multiple_choice` | 896 | 28.3 % | Picks one of four; recognition |
| `fill_blank` | 371 | 11.7 % | Types or picks the missing word; recognition with production |
| `word_recall` | 289 | 9.1 % | Recalls the English word from its meaning |
| `listening` | 198 | 6.2 % | Hears a line, answers on it |
| `translation` | 185 | 5.8 % | Produces an English sentence from Persian |
| `sentence_production` | 162 | 5.1 % | Produces a sentence from a cue |
| `writing` | 18 | 0.57 % | Writes 2–3 connected sentences |

Per level (A1 → C2), totals are 544 / 527 / 517 / 549 / 534 / 500 and each level carries exactly
**three** `writing` items. Free production (`translation` + `sentence_production` + `writing`) is 365 items
= **11.5 %**; recognition (`multiple_choice` + `fill_blank`) is **40.0 %**.

### What that mix means for the complaint

- **Recognition does not dominate absolutely, but it dominates the easy path.** A learner can move
  through a lesson answering only choices and blanks; production items exist but are a minority and are
  never the gate: the lesson's stages carry them, and a stage can be skipped when it is optional.
- **Writing is thin.** 18 items in 3171, three per level. Even if graded perfectly it could not
  move a level's outcome; as graded (below) it credits only the shape of the text.
- **Oral production is the biggest category**, which is the right shape — but see the grading limitation.

## How answers are actually judged (read from the engines)

| Format | Grader | What it can and cannot see |
|---|---|---|
| `multiple_choice`, `fill_blank` | `AnswerChecker.grade` on the option/text | Exact/near match, digits ≡ words; no meaning |
| `translation`, `sentence_production`, `word_recall` | `AnswerChecker.grade` + authored accepted answers | One authored phrasing (plus its accepted list); a correct but differently-worded sentence can fail |
| `speaking` | `ConversationScorer` over the Vosk transcript, then `AnswerChecker` | **Transcription accuracy, not pronunciation**: a good sentence in a heavy accent can come back `RETRY`, and a wrong sound the recogniser normalises away can pass |
| `writing` | `AnswerChecker.writingStructuralOnly` + `writingReport` | Floors + anchors **only**; the prompt lists them and a miss names the open criterion; `SubmitExerciseUseCase` returns before any write, so it credits no claim, no meter, no node |
| `listening` | The lesson asks a comprehension question on the played line; the review card offers a transcript when no English voice exists | Whether the learner *understood* vs *remembered the transcript* is not distinguishable in the review card's typing step |

## The five questions the brief asks, answered honestly

1. **Do recognition exercises dominate active recall?** Recognition is 40 % of items and the easiest
   path through a lesson; recall/production (word recall, translation, production, speaking, writing) is
   ~54 %, but production is graded against authored phrasings, so "recall" mostly means "recall one of
   the accepted strings".
2. **Can a learner produce original sentences without examples?** Yes in format — `sentence_production`
   and `writing` ask for text with no options — but 180 items across six levels is thin, and the writing
   grader does not read meaning.
3. **Does writing evaluation measure meaning and relevance?** **No.** Verified: it measures shape (word
   and sentence floors, contiguous anchors) and says so on screen («ساختار درست است — محتوا داوری نشده»).
4. **Does listening measure comprehension without visible transcripts?** In the lesson the line plays and
   the question is separate (`ListeningCard`); in the review card the transcript only appears as a
   *fallback* when no English voice is installed — in that state the card cannot test listening at all,
   because the answer is on screen.
5. **Does speaking feedback distinguish transcription accuracy from pronunciation?** **No.** The app has
   one signal — the transcript — and word-level feedback (`SpokenWordFeedback`) names dropped content
   words from that same transcript.
6. **Does conversation test transfer?** The dialogue's turns are scored against the lesson's authored
   replies with keyword coverage and similarity; a learner can pass by producing the authored sentence,
   which is transfer of the lesson's grammar only if the turn is not read aloud from the screen.
7. **Does mastery reflect repeated independent evidence?** A node needs two *formats*
   (`KnowledgeGates.MIN_FORMATS_TO_SECURE`) and the SRS is SM-2; the daily-claim rule stops one sitting
   from counting twice for the audit, but a node can still be "secured" by two right answers on the same
   day in two formats.
8. **Do intervals improve delayed recall?** Unmeasured. SM-2 with no per-learner calibration is a
   reasonable default, not evidence.
9. **Do CEFR levels match difficulty?** Partly authored, partly audited: the bundle carries a
   `difficulty` per item and `DifficultyAudit` proposes changes from the answer log only after eight
   independent answers over two days — nothing in this audit re-judged the content's level by hand.

## Verdict

The complaint «انگلیسی‌ام بهتر نمی‌شود» is **consistent with the shipped design in three measurable
ways**: writing is 0.57 % of the bundle and ungraded for meaning; production is judged against authored
strings; and the only oral signal is a transcript. None of the three is a bug — they are the honest
limits of an offline app without an LLM in the loop — and none can be repaired by changing thresholds.
What can be repaired is the *balance* (more free production per lesson) and the *honesty* (already done
on the writing surface). Both are content/curriculum work, listed in the checklist.
