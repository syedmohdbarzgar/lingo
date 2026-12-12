#!/usr/bin/env node
// Bundle 95 → 96: eight more A1 listening items, one side of the fact only.
//
// The same rule as `v94`/`v95` reached the rest of A1's first-lesson items: the line named
// the answer and nothing else, so a learner who caught the one noun passed. Each line now
// puts the answer next to what it is not (evening / morning, mother / father, bank /
// supermarket, her / them, surname / first name, twenty / thirty, nurse / patients, quiet /
// busy), and the question asks for the half the line has to be followed to get.
//
// No line passes thirteen words, every word the old line had stays in it, and all eight move
// to A1's difficulty ceiling of 2.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'a1.daily-routine.ex.05': {
    text: 'We watch TV in the evening, but not in the morning.',
    questionFa: 'چه زمانی تلویزیون تماشا می‌کنند؟',
    accepted: ['evening'],
    explanationFa:
      'به in the evening … but not in the morning گوش کن: شب تلویزیون و صبح نه. /w/ در watch و /iː/ بلند در evening.',
    difficulty: 2,
  },
  'a1.family.ex.05': {
    text: 'My mother works in a school, and my father works at a bank.',
    questionFa: 'پدر گوینده کجا کار می‌کند؟',
    accepted: ['bank'],
    explanationFa:
      'به mother in a school … father at a bank گوش کن: مادر مدرسه و پدر بانک. /ɑː/ در father و /æ/ در bank.',
    difficulty: 2,
  },
  'a1.shopping.ex.06': {
    text: 'The bank closes at five, but the supermarket is open until nine.',
    questionFa: 'فروشگاه تا ساعت چند باز است؟',
    accepted: ['nine', '9'],
    explanationFa:
      'به bank closes at five … but supermarket until nine گوش کن: بانک پنج و فروشگاه نه. تکیهٔ supermarket و پیوند until nine.',
    difficulty: 2,
  },
  'a1.pronouns.ex.07': {
    text: 'We met her at the airport, but we met them at the station.',
    questionFa: 'آن‌ها را کجا دیدند؟',
    accepted: ['station'],
    explanationFa:
      'به her at the airport … but them at the station گوش کن: «آن‌ها» در station بودند. /ðəm/ کوتاه در them.',
    difficulty: 2,
  },
  'a1.spelling.ex.05': {
    text: 'Please spell your surname, not your first name.',
    questionFa: 'چه چیزی را باید هجی کند؟',
    accepted: ['surname'],
    explanationFa:
      'به spell your surname … not your first name گوش کن: نام خانوادگی. حروف هجی‌شده را جدا و روشن می‌شنوی.',
    difficulty: 2,
  },
  'a1.numbers.ex.08': {
    text: "My class has twenty students, but my sister's class has thirty.",
    questionFa: 'کلاس گوینده چند دانش‌آموز دارد؟',
    accepted: ['twenty', '20'],
    explanationFa:
      'به my class twenty … but my sister’s class thirty گوش کن: کلاس خودش بیست است. /tw/ در twenty و با twelve اشتباه نکن.',
    difficulty: 2,
  },
  'a1.jobs.ex.08': {
    text: 'The nurse helps the doctor, and the doctor helps the patients.',
    questionFa: 'پرستار به چه کسی کمک می‌کند؟',
    accepted: ['doctor'],
    explanationFa:
      'به nurse helps the doctor … doctor helps the patients گوش کن: پرستار به پزشک کمک می‌کند. nurse با /nɜːrs/ کشیده.',
    difficulty: 2,
  },
  'a1.where-i-live.ex.08': {
    text: 'The city is quiet at night, but busy in the morning.',
    questionFa: 'شهر صبح‌ها چه حالی دارد؟',
    accepted: ['busy'],
    explanationFa:
      'به quiet at night … but busy in the morning گوش کن: شب آرام و صبح شلوغ. busy با /z/ خوانده می‌شود.',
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
