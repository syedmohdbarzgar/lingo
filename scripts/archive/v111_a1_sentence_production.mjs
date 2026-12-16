#!/usr/bin/env node
// Bundle 110 → 111: the six A1 lessons that had no Translation, Sentence Production or Writing
// item now each get one sentence_production item.
//
// articles, plurals, pronouns, can, imperatives and question-words taught a structure but never
// asked the learner to produce a sentence with it. Each new item carries a Persian cue, anchors
// that name the target structure, a word floor above the anchors, and an exemplar that the
// production grader credits through those anchors alone.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const items = [
  {
    id: 'a1.articles.ex.10',
    lessonId: 'a1.articles.lesson-01',
    order: 16,
    prompt: 'یک سیب روی میز است.',
    mustUse: ['an', 'apple'],
    minWords: 5,
    accepted: ['there is an apple on the table', 'an apple is on the table'],
    hintFa: 'پیش از واژه‌ای که با صدای مصوت شروع می‌شود a به an تبدیل می‌شود.',
    explanationFa: 'apple با صدای مصوت شروع می‌شود، پس an apple درست است، نه a apple.',
  },
  {
    id: 'a1.plurals.ex.10',
    lessonId: 'a1.plurals.lesson-01',
    order: 14,
    prompt: 'دو کودک در پارک هستند.',
    mustUse: ['children'],
    minWords: 5,
    accepted: ['there are two children in the park', 'two children are in the park'],
    hintFa: 'جمع بی‌قاعدهٔ child را به یاد بیاور.',
    explanationFa: 'جمع child می‌شود children، نه childs.',
  },
  {
    id: 'a1.pronouns.ex.12',
    lessonId: 'a1.pronouns.lesson-01',
    order: 16,
    prompt: 'او معلم من است.',
    mustUse: ['she', 'my'],
    minWords: 4,
    accepted: ['she is my teacher', 'she is my teacher at school'],
    hintFa: 'برای زن از she و برای مالکیت از my استفاده کن.',
    explanationFa: 'she ضمیر فاعلی و my ضمیر ملکی پیش از اسم است.',
  },
  {
    id: 'a1.can.ex.10',
    lessonId: 'a1.can.lesson-01',
    order: 14,
    prompt: 'من می‌توانم شنا کنم.',
    mustUse: ['can', 'swim'],
    minWords: 3,
    accepted: ['i can swim', 'i can swim well'],
    hintFa: 'can پیش از فعل ساده می‌آید و -s نمی‌گیرد.',
    explanationFa: 'can + فعل ساده: I can swim، نه I can swims.',
  },
  {
    id: 'a1.imperatives.ex.09',
    lessonId: 'a1.imperatives.lesson-01',
    order: 13,
    prompt: 'لطفاً در را باز کن.',
    mustUse: ['open', 'door'],
    minWords: 4,
    accepted: ['open the door please', 'please open the door'],
    hintFa: 'دستور مثبت با شکل سادهٔ فعل شروع می‌شود.',
    explanationFa: 'در امر مثبت فاعل حذف می‌شود: Open the door.',
  },
  {
    id: 'a1.question-words.ex.09',
    lessonId: 'a1.question-words.lesson-01',
    order: 13,
    prompt: 'اسم تو چیست؟',
    mustUse: ['what', 'your'],
    minWords: 4,
    accepted: ['what is your name', "what's your name"],
    hintFa: 'برای پرسیدن اسم از what و برای مالکیت از your استفاده کن.',
    explanationFa: 'پرسش درست با کلمهٔ پرسشی what شروع می‌شود: What is your name?',
  },
];

const bundle = JSON.parse(readFileSync(EXERCISES, 'utf8'));
const ids = new Set(bundle.exercises.map((e) => e.id));

const added = [];
for (const item of items) {
  if (ids.has(item.id)) {
    console.log(`${item.id} already exists — skipped`);
    continue;
  }
  bundle.exercises.push({
    id: item.id,
    lessonId: item.lessonId,
    type: 'sentence_production',
    order: item.order,
    difficulty: 1,
    prompt: item.prompt,
    mustUse: item.mustUse,
    minWords: item.minWords,
    accepted: item.accepted,
    hintFa: item.hintFa,
    skill: 'GRAMMAR',
    explanationFa: item.explanationFa,
  });
  added.push(item.id);
}

if (added.length === 0) {
  console.error('nothing to do — this batch has already been applied. Do not re-run it.');
  process.exit(1);
}

writeFileSync(EXERCISES, `${JSON.stringify(bundle, null, 2)}\n`);
console.log(`added ${added.length} sentence_production item(s): ${added.join(', ')}`);
