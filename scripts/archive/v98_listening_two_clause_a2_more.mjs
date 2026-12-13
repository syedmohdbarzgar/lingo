#!/usr/bin/env node
// Bundle 97 → 98: six more A2 listening items, one side of the fact only.
//
// Travel, city life, returns, celebrations and house problems each still had an item whose
// line stated the answer and stopped ("There is a leak under the kitchen sink."). Each line
// now holds the second half — one-way and not a return, closed Monday so Tuesday, heavy in
// the morning but quiet at night, forty invited and thirty came, the wrong size as well as
// the receipt, the tap broken as well as the leak — and the question asks for that half.
//
// No line passes thirteen words, every word the old line had stays in it (the lessons' own
// vocabulary is asked back by `VocabularyContentTest`), and all six move 1 → 2.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'a2.plane-ticket.ex.08': {
    text: 'A one-way ticket to Rome, please — not a return.',
    questionFa: 'بلیت یک‌طرفه است یا رفت‌وبرگشت؟',
    accepted: ['one-way', 'one way'],
    explanationFa:
      'به one-way … not a return گوش کن: بلیت یک‌طرفه است. one-way /ˌwʌnˈweɪ/ تکیه‌اش روی way و ticket /ˈtɪkɪt/ روی هجای اول.',
    difficulty: 2,
  },
  'a2.travel-info.ex.08': {
    text: 'The museum is closed on Monday, so I need information about Tuesday.',
    questionFa: 'موزه چه روزی تعطیل است؟',
    accepted: ['monday'],
    explanationFa:
      'به closed on Monday … information about Tuesday گوش کن: دوشنبه تعطیل است. information /ˌɪnfərˈmeɪʃn/ تکیه روی meɪ.',
    difficulty: 2,
  },
  'a2.city-life.ex.05': {
    text: 'There is heavy traffic in the morning, but quiet streets at night.',
    questionFa: 'ترافیک صبح‌ها سنگین است یا سبک؟',
    accepted: ['heavy'],
    explanationFa:
      'به heavy traffic … but quiet at night گوش کن: صبح ترافیک سنگین است و شب خیابان‌ها آرام. traffic /ˈtræfɪk/ تکیهٔ اول.',
    difficulty: 2,
  },
  'a2.returns.ex.08': {
    text: 'Do you have the receipt? This jacket is the wrong size.',
    questionFa: 'چرا کاپشن را برمی‌گرداند؟',
    accepted: ['wrong size', 'size'],
    explanationFa:
      'به the receipt … wrong size گوش کن: اندازه اشتباه است. receipt /rɪˈsiːt/ با p بی‌صدا و jacket /ˈdʒækɪt/.',
    difficulty: 2,
  },
  'a2.celebrations.ex.08': {
    text: 'We invited forty guests, but thirty came to the wedding.',
    questionFa: 'چند مهمان به عروسی آمدند؟',
    accepted: ['thirty', '30'],
    explanationFa:
      'به invited forty … but thirty came گوش کن: چهل نفر دعوت شدند و سی نفر آمدند. thirty /ˈθɜːti/ با /θ/ آغاز می‌شود.',
    difficulty: 2,
  },
  'a2.house-problems.ex.08': {
    text: 'There is a leak under the kitchen sink, and the tap is broken too.',
    questionFa: 'علاوه بر نشتی، چه چیز دیگری خراب است؟',
    accepted: ['tap'],
    explanationFa:
      'به leak under the kitchen sink … tap is broken گوش کن: نشتی زیر سینک و شیر آب خراب است. kitchen /ˈkɪtʃɪn/ با /tʃ/.',
    difficulty: 2,
  },
};

const bundle = JSON.parse(readFileSync(EXERCISES, 'utf8'));
const byId = new Map(bundle.exercises.map((e) => [e.id, e]));

let applied = 0;
let already = 0;
for (const [id, change] of Object.entries(changes)) {
  const item = byId.get(id);
  if (!item) throw new Error(`${id} is not in the bundle`);
  if (item.type !== 'listening') throw new Error(`${id} is a ${item.type}, not a listening item`);
  if (item.text === change.text) {
    already += 1;
    continue;
  }
  item.text = change.text;
  item.questionFa = change.questionFa;
  item.accepted = change.accepted;
  item.explanationFa = change.explanationFa;
  if (change.difficulty) item.difficulty = change.difficulty;
  applied += 1;
}

if (applied === 0) {
  console.error('nothing to do — this batch has already been applied. Do not re-run it.');
  process.exit(1);
}
if (already > 0) {
  console.error(`${already} item(s) already carried the new line; applied ${applied}. Check the bundle.`);
}

writeFileSync(EXERCISES, `${JSON.stringify(bundle, null, 2)}\n`);
console.log(`applied ${applied} listening rewrite(s)`);
