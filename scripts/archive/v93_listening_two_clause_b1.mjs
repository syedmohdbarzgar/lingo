#!/usr/bin/env node
// Bundle 92 → 93: six B1 listening items that a caught keyword could answer.
//
// The same defect as `v91`/`v92`, at the level where the line is a single plain fact
// ("My battery is almost empty."). Each rewrite adds a second clause the answer hangs on —
// a state that changed (`food used to be … but now rent is`), a split quantity
// (`eight hours … but teenagers nine`), an action that did not solve it (`a full charge …
// still empty`), a contrast (`crime has fallen … but poverty remains`), a plan against
// today (`five points … three of them today`) or a duration that ended in agreement
// (`argued for an hour … compromise in the end`).
//
// Every lesson's own vocabulary word stays in its line (the accepted answer is not always
// that word any more), because `VocabularyContentTest` asks each shipped word back; the
// last batch failed exactly that check when a rewrite dropped `sorry`.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'b1.money.ex.05': {
    text: 'Food used to be our biggest monthly expense, but now rent is.',
    questionFa: 'الان بزرگ‌ترین هزینهٔ ماهانه چیست؟',
    accepted: ['rent'],
    explanationFa:
      'به used to … but now گوش کن: هزینهٔ قبلی food بود و الان rent است. تکیهٔ biggest و expense /ɪkˈspens/ را بشنو.',
    difficulty: 2,
  },
  'b1.health-lifestyle.ex.05': {
    text: 'Most adults need eight hours of sleep, but teenagers need nine.',
    questionFa: 'نوجوانان چند ساعت خواب نیاز دارند؟ عدد را بنویس.',
    accepted: ['nine', '9'],
    explanationFa:
      'به eight hours … but teenagers nine گوش کن: بزرگسال هشت ساعت و نوجوان نه. پیوند eight hours و /ɑː/ در adults را بشنو.',
    difficulty: 2,
  },
  'b1.technology.ex.08': {
    text: 'I gave the phone a full charge, but the battery is almost empty again.',
    questionFa: 'وضعیت باتری الان چطور است؟',
    accepted: ['empty'],
    explanationFa:
      'به a full charge … but again گوش کن: شارژ کافی نبود. battery /ˈbætri/ دو هجا و empty /ˈempti/ با تکیهٔ اول.',
    difficulty: 2,
  },
  'b1.social-issues.ex.08': {
    text: 'Crime has fallen in this area, but poverty is still a serious problem.',
    questionFa: 'کدام مشکل هنوز جدی است؟',
    accepted: ['poverty'],
    explanationFa:
      'به has fallen … but still گوش کن: جرم کم شده و poverty /ˈpɒvəti/ مانده. serious شدت مسئله را می‌گوید.',
    difficulty: 2,
  },
  'b1.presentation.ex.08': {
    text: 'My overview has five points, but I will present three of them today.',
    questionFa: 'امروز دربارهٔ چند نکته صحبت می‌کند؟ عدد را بنویس.',
    accepted: ['three', '3'],
    explanationFa:
      'به five points … but three of them گوش کن: پنج نکته آماده است و امروز سه تا. overview /ˈəʊvəvjuː/ با تکیهٔ اول.',
    difficulty: 2,
  },
  'b1.conflicts.ex.08': {
    text: 'We argued for an hour, but we reached a compromise in the end.',
    questionFa: 'چقدر بحث کردند؟',
    accepted: ['hour', 'an hour'],
    explanationFa:
      'به for an hour … but in the end گوش کن: یک ساعت بحث و در پایان توافق. compromise /ˈkɒmprəmaɪz/ با تکیهٔ اول.',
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
