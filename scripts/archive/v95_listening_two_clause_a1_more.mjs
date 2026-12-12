#!/usr/bin/env node
// Bundle 94 → 95: eight more A1 listening items that a caught keyword could answer.
//
// Same shape as `v94`, one step further into A1's everyday topics: each line now says
// what is *not* the answer as well as what is ("close the door, but leave the window
// open"), or moves the fact with a time word ("usually … but this week"), so the item asks
// the learner to hold both halves of one short sentence. No line passes thirteen words, and
// every word the old line had stays in it (the lessons' own vocabulary is asked back by
// `VocabularyContentTest`).
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'a1.house-objects.ex.08': {
    text: 'Please close the door, but leave the window open.',
    questionFa: 'چه چیزی را باز بگذارد؟',
    accepted: ['window'],
    explanationFa:
      'به close the door … but leave the window open گوش کن: در بسته می‌شود و پنجره باز می‌ماند. close با /z/ خوانده می‌شود نه /s/.',
    difficulty: 2,
  },
  'a1.body.ex.08': {
    text: 'My hand is fine, but my foot hurts.',
    questionFa: 'کدام عضو درد می‌کند؟',
    accepted: ['foot'],
    explanationFa:
      'به hand is fine … but foot hurts گوش کن: دست خوب است و پا درد می‌کند. foot با /ʊ/ کوتاه و hurts با /ɜːr/.',
    difficulty: 2,
  },
  'a1.food-drinks.ex.08': {
    text: 'My son drinks milk at night, but water in the morning.',
    questionFa: 'صبح چه چیزی می‌نوشد؟',
    accepted: ['water'],
    explanationFa:
      'به milk at night … but water in the morning گوش کن: شب شیر و صبح آب. drinks سوم‌شخص با s می‌آید.',
    difficulty: 2,
  },
  'a1.fruits-vegetables.ex.08': {
    text: 'We put tomatoes in the salad, but no onions.',
    questionFa: 'چه چیزی در سالاد نمی‌گذارند؟',
    accepted: ['onions', 'onion'],
    explanationFa:
      'به tomatoes … but no onions گوش کن: گوجه هست و پیاز نه. tomato تکیهٔ هجای دوم را دارد.',
    difficulty: 2,
  },
  'a1.clothes.ex.08': {
    text: 'His trousers are black, but he is wearing a white shirt.',
    questionFa: 'پیراهن چه رنگی است؟',
    accepted: ['white'],
    explanationFa:
      'به trousers are black … but white shirt گوش کن: شلوار سیاه و پیراهن سفید. shirt با /ʃ/ شروع می‌شود.',
    difficulty: 2,
  },
  'a1.animals.ex.08': {
    text: 'The dog is under the table, and the cat is on the chair.',
    questionFa: 'گربه کجاست؟',
    accepted: ['chair'],
    explanationFa:
      'به dog under the table … cat on the chair گوش کن: سگ زیر میز و گربه روی صندلی. cat با /æ/ کوتاه است.',
    difficulty: 2,
  },
  'a1.hobbies.ex.08': {
    text: 'We usually watch a film on Friday, but this week on Saturday.',
    questionFa: 'این هفته چه روزی فیلم می‌بینند؟',
    accepted: ['saturday'],
    explanationFa:
      'به usually … but this week on Saturday گوش کن: معمولاً جمعه و این هفته شنبه. film با /f/ و /lm/ پایانی.',
    difficulty: 2,
  },
  'a1.directions.ex.08': {
    text: 'The bank is near, but the station is far from here.',
    questionFa: 'ایستگاه نزدیک است یا دور؟',
    accepted: ['far'],
    explanationFa:
      'به bank is near … but station is far گوش کن: بانک نزدیک است و ایستگاه دور. far با /ɑːr/ بلند خوانده می‌شود.',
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
