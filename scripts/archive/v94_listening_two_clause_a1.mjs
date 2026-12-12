#!/usr/bin/env node
// Bundle 93 → 94: six A1 listening items that a caught keyword could answer.
//
// The last three batches did A2 and B1. A1 stays simple on purpose, so the change here is
// the smallest one that still turns the item into a choice: the line now names both sides
// (small garden / big garden, young grandmother / old grandfather, father can cook / mother
// cannot), and the question asks for one of them. Nothing is inferred, nothing is longer
// than thirteen words, and every word the line had before is still in it — the A1 band's
// difficulty ceiling is 2, which is what the contrast now is.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'a1.home-rooms.ex.08': {
    text: 'We have a small garden, but our neighbours have a big one.',
    questionFa: 'باغ ما کوچک است یا بزرگ؟',
    accepted: ['small'],
    explanationFa:
      'به small … but big one گوش کن: باغ ما small است و باغ همسایه‌ها big. garden تکیهٔ هجای اول دارد.',
    difficulty: 2,
  },
  'a1.transport.ex.08': {
    text: 'The bus station is small, but the train station is very big.',
    questionFa: 'ایستگاه قطار بزرگ است یا کوچک؟',
    accepted: ['big'],
    explanationFa:
      'به bus station small … but train station very big گوش کن: ایستگاه قطار big است. train /treɪn/ و station /ˈsteɪʃn/.',
    difficulty: 2,
  },
  'a1.describing-people.ex.08': {
    text: 'My grandmother is young, but my grandfather is old.',
    questionFa: 'پدربزرگ پیر است یا جوان؟',
    accepted: ['old'],
    explanationFa:
      'به grandmother young … but grandfather old گوش کن: مادربزرگ young و پدربزرگ old /oʊld/ است.',
    difficulty: 2,
  },
  'a1.can.ex.07': {
    text: 'My father can cook very well, but my mother cannot.',
    questionFa: 'چه کسی خوب آشپزی می‌کند؟',
    accepted: ['father'],
    explanationFa:
      'به can cook … but cannot گوش کن: پدر می‌تواند و مادر نه. /kən/ ضعیفِ can و تکیهٔ cook را بشنو.',
    difficulty: 2,
  },
  'a1.family.ex.08': {
    text: 'My sister lives with our mother, but our father lives alone.',
    questionFa: 'خواهر با چه کسی زندگی می‌کند؟',
    accepted: ['mother'],
    explanationFa:
      'به lives with our mother … but our father گوش کن: خواهر با mother است. تکیهٔ هجای اول در sister و father.',
    difficulty: 2,
  },
  'a1.belongings.ex.08': {
    text: 'This key opens the front door, but that key opens the back door.',
    questionFa: 'کلید دوم کدام در را باز می‌کند؟',
    accepted: ['back'],
    explanationFa:
      'به this … but that گوش کن: کلید اول front door و کلید دوم back door. opens /ˈəʊpənz/ با /z/ پایانی.',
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
