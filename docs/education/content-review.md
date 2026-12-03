# Content review — 192 lessons, read from the bundle

> A measured review of the shipped content (bundle v82), not an opinion survey. Every number below comes
> from a script over `app/src/main/assets/content/exercises.json`; the commands are in each section so
> the next bundle can be diffed against them. Items that need a human judgement are marked as such and
> are **not** claimed.

## 1. Real difficulty of the 192 lessons

| Signal | Measured | Reading |
|---|---|---|
| Authored `difficulty` values | 1 → 611 items, 2 → 2289 (72.5 %), 3 → 259 | a three-point scale that compresses almost everything into the middle; it cannot separate a gentle recall from a hard one |
| Lessons whose items all share one difficulty | **0 of 192** | the bundle is not flat by accident or by template — every lesson mixes at least two levels |
| Items per level | 537 / 526 / 516 / 548 / 533 / 499 | even, and per-level share of `difficulty: 3` does not rise with the CEFR label |

The "0 of 192 flat lessons" number is the one that matters for the complaint: the level is *not* a
single repeated template. What is still unproven is whether the label matches a *learner's* judgement —
that is the `DifficultyAudit` job (8 answers over 2 days) and the evaluation protocol, not a content
scan.

## 2. English the learner actually meets

| Signal | Measured | Reading |
|---|---|---|
| English lines in the whole bundle (`text`) | **198** (7.6 words on average) | the app shows very little connected English; lessons are mostly Persian prompts with an English target |
| Lines over 14 words | 0 | nothing is long enough to practise reading a real sentence |
| Contractions in those lines (`it's`, `don't`) | 3 (1.5 %) | textbook register; real speech is mostly contractions |
| English lines per level | A1 43, A2 32, B1 30, B2 32, C1 31, C2 30 | **exposure does not grow with level** — a C2 learner meets the same amount of English as an A1 learner |

That last row is the strongest content finding in this review: the curriculum raises vocabulary and
grammar, but not the *amount* or *naturalness* of English the learner reads or hears.

## 3. Accepted answers (what counts as correct)

| Accepted answers per item | Items |
|---|---|
| 1 | 477 |
| 2 | 463 |
| 3 | 64 |
| 4 | 9 |

Across the 1013 items that accept typed text, **477 accept exactly one string**. A correct but
differently-worded answer therefore fails on nearly half of them. This is a grader-policy number, not a
bug: every accepted answer was authored, and `AnswerChecker`'s normalisation (case, punctuation, digits
≡ words) is the only leniency. The risk is real for `translation` / `sentence_production`, where the
learner composes rather than recalls.

## 4. Listening is dictation, not comprehension (verified)

| Signal | Measured |
|---|---|
| `listening` items | 198 |
| … whose first accepted answer **is the spoken line itself** | **196** |
| … that carry a separate comprehension question field | **0** |

So the listening exercise asks the learner to type what they heard, and the app can compare only that
string. It cannot test whether they understood the line, and the review card's transcript fallback (shown
when no English voice exists) makes the answer visible. This is the concrete reason the brief's «سنجش
فهم شنیداری بدون نمایش متن» cannot be answered by the current design: the item type does not encode a
question. Fixing it is a **content schema** change (a `question` + `answer` on the item, and a card that
plays the line and asks it), not a threshold.

## 5. Production and writing

- `writing`: 12 items, all 12 carry `mustUse` anchors, `minWords` ∈ {8, 10, 14, 16, 18}. Enough to be
  checkable, too few to move a level.
- `sentence_production`: 156 items, all carry `mustUse` (usually 2 words) and a Persian prompt — this is
  the right shape (a cue, not a copy), and it is the format to grow.
- Natural conversation: the dialogue feature exists, but the bundle's authored dialogue turns are the
  only source; there is no graded ladder from 1-line exchanges to multi-turn ones. **Not measured here**
  (needs a read of the dialogue content itself, not the exercise bundle).

## 6. What this review does not claim

- It does not claim any lesson is too hard or too easy: that needs learners (see
  `evaluation-protocol.md`).
- It does not claim the English is unnatural: 7.6-word lines with 1.5 % contractions is a *signal* of
  textbook register, and a human still has to read them.
- It does not reorder or rewrite content. Changing 192 lessons is a curriculum project with its own
  review, not a remediation step.

## Reproduction

```bash
node -e 'const j=require("./app/src/main/assets/content/exercises.json");const i=Array.isArray(j)?j:j.exercises;
const by={};for(const e of i){(by[e.lessonId]=by[e.lessonId]||[]).push(e.difficulty)}
console.log(Object.values(by).filter(a=>new Set(a).size===1).length)'
```

and the same shape for the listening, accepted-answer and line-length counts.
