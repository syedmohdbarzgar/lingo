# Learning-effectiveness evaluation protocol

> A study design, not a result. Its purpose is that the next claim about effectiveness — in a store
> listing, a release note or a commit message — can be checked. Nothing here has been run.

## Who and how many

- ≥ 24 learners who are Persian speakers at A1–A2, none of whom have opened the app before.
- Two arms, assigned by install order so the app cannot pick: **Lingo** (8-step lesson + SRS review) and
  **control** (the same lessons' text and word list, read in a plain PDF, no exercises, no scheduling).
  The control is not "nothing"; it is "the same input, without the app's machinery", which is what makes
  the app, rather than the content, the variable.
- Exclusion: fewer than 6 sessions in 7 days, or any session longer than 60 minutes (cramming).

## What is measured, and when

| Timepoint | Instrument | What it scores |
|---|---|---|
| Day 0, before install | CEFR placement test (30 items) + a 20-item recall set from the learner's target level | baseline |
| Day 0, immediately after lesson 1 | Immediate post-test: the lesson's own items, re-ordered | encoding |
| Day 1 | Delayed recall of lesson 1's words and structures | first forgetting curve |
| Day 3 | Delayed recall of lessons 1–3 | consolidation |
| Day 7 | Delayed recall + **new-sentence production**: four prompts, one per target structure, no examples shown | transfer |
| Day 7 | Listening comprehension: four played lines with **no transcript**, questions on meaning | comprehension |
| Day 7 | Independent conversation: a 6-turn task with a speaker (human or recorded), not the app's authored replies | transfer of the lesson's grammar |

Scores are marked blind: the rater does not know the arm, and the app's own verdicts are not used as
labels (they are an input, never the ground truth).

## Primary endpoints

1. **Day-7 free production**: number of target structures used correctly in four original sentences,
   counted by a rater. This is the endpoint the complaint is really about.
2. **Day-7 listening without transcript**: correct-meaning answers out of four.
3. **Retention**: words recalled at day 7 that were learned at day 1 (per-learner proportion).

Secondary: day-1 and day-3 recall, error recurrence (the same mistake in two later sessions), sessions
completed, and time-to-first-correct-production.

## What would count as "the app works"

A pre-registered effect: day-7 free production improves by ≥ 1 structure over the control with a
paired comparison and a 95 % interval that excludes zero. Anything smaller is noise the app should not
put on a store page. If the effect is absent, the honest conclusion is that this bundle, at this size,
does not move transfer — and the fix is content and task design, not a new threshold.

## What the app must record (and does not yet)

The app logs `lesson_attempt` (exercise, verdict, timestamp) and the SRS log. It does **not** store any
of the protocol's outcomes, and this program does not add such storage: a study is run with external
sheets, and adding research telemetry to a learner's device is a privacy and connectivity decision
(AGENTS §4), not a code detail.

## Sample-size reality

With 24 learners split in two, only large effects are detectable. That is deliberate: the aim is to
avoid shipping a false claim, not to detect a 3 % difference. If a small effect matters, the study has
to be bigger and longer (weeks), and that is a research budget, not an audit.
