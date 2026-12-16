#!/usr/bin/env node
// Bundle 111 → 112: a third `writing` item at every CEFR level.
//
// Each level shipped two written texts, in two lessons, asking for two different structures.
// A third joins each level in a lesson that had no `writing` item, with an anchor set no other
// text of that level uses: an introduction, holiday plans, a formal email, an interview answer,
// a negotiation proposal and a paragraph on uncertainty. Every exemplar reaches its own word
// and sentence floors and carries its anchors as written.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const items = [
  {
    id: 'a1.introductions.ex.14',
    lessonId: 'a1.introductions.lesson-01',
    order: 18,
    difficulty: 2,
    prompt: 'خودت را در دو جمله معرفی کن: نامت چیست و اهل کجایی؟',
    hintFa: 'با My name is شروع کن و بگو از کجایی.',
    mustUse: ['my name is'],
    minWords: 8,
    minSentences: 2,
    accepted: ['My name is Sara, and I am from Iran. I live in a small city.'],
    explanationFa: 'برای معرفی نام از My name is و برای شهر از I am from استفاده می‌شود.',
  },
  {
    id: 'a2.holiday-plans.ex.11',
    lessonId: 'a2.holiday-plans.lesson-01',
    order: 16,
    difficulty: 2,
    prompt: 'برنامهٔ تعطیلاتت را در دو جمله بنویس: کجا می‌روی و چند روز می‌مانی؟',
    hintFa: 'برای برنامهٔ آینده از be going to استفاده کن.',
    mustUse: ['going to'],
    minWords: 10,
    minSentences: 2,
    accepted: [
      'I am going to visit my cousin in Shiraz. We are going to stay for four days.',
    ],
    explanationFa: 'برنامهٔ قطعی آینده با be going to + فعل ساده ساخته می‌شود.',
  },
  {
    id: 'b1.formal-emails.ex.13',
    lessonId: 'b1.formal-emails.lesson-01',
    order: 19,
    difficulty: 2,
    prompt: 'یک ایمیل رسمی کوتاه بنویس: چرا می‌نویسی و چه می‌خواهی؟',
    hintFa: 'ایمیل رسمی را با I am writing to شروع کن و در جملهٔ دوم درخواستت را بگو.',
    mustUse: ['i am writing to'],
    minWords: 16,
    minSentences: 2,
    accepted: [
      'I am writing to ask about the invoice you sent. Could you check the total and reply by Friday?',
    ],
    explanationFa: 'در ایمیل رسمی، I am writing to + فعل هدف نامه را روشن می‌کند.',
  },
  {
    id: 'b2.interview.ex.16',
    lessonId: 'b2.interview.lesson-01',
    order: 24,
    difficulty: 3,
    prompt: 'پاسخ کوتاه مصاحبه‌ای بنویس: نقطه قوتت چیست و یک مثال بزن.',
    hintFa: 'با I would say نظرت را نرم شروع کن و بعد مثال بیاور.',
    mustUse: ['i would say'],
    minWords: 14,
    minSentences: 2,
    accepted: [
      'I would say my main strength is patience. In my last job, I trained two new colleagues.',
    ],
    explanationFa: 'I would say در مصاحبه پاسخ را مؤدبانه و غیرمطلق می‌کند.',
  },
  {
    id: 'c1.negotiation.ex.11',
    lessonId: 'c1.negotiation.lesson-01',
    order: 17,
    difficulty: 3,
    prompt: 'یک پیشنهاد مذاکره‌ای کوتاه بنویس: چه پیشنهادی داری و چه شرطی برایش می‌گذاری؟',
    hintFa: 'با We propose شروع کن و در جملهٔ دوم شرط را بگو.',
    mustUse: ['we propose'],
    minWords: 16,
    minSentences: 2,
    accepted: [
      'We propose a two-week trial before any long-term contract. If the trial succeeds, we can agree on the price.',
    ],
    explanationFa: 'در مذاکرهٔ رسمی، We propose + نام پیشنهاد لحن قاطع و مؤدبانه دارد.',
  },
  {
    id: 'c2.uncertainty.ex.11',
    lessonId: 'c2.uncertainty.lesson-01',
    order: 17,
    difficulty: 3,
    prompt: 'یک بند کوتاه دربارهٔ عدم قطعیت یک برآورد بنویس: برآورد چه می‌گوید و چه چیزی آن را تکان می‌دهد؟',
    hintFa: 'با The estimate is شروع کن و در جملهٔ دوم فرضی را که نتیجه را عوض می‌کند بگو.',
    mustUse: ['the estimate is'],
    minWords: 16,
    minSentences: 2,
    accepted: [
      'The estimate is robust to small changes in the sample. However, one assumption would move the result sharply.',
    ],
    explanationFa: 'برآورد مقاوم با تغییرهای کوچک نمی‌جنبد، ولی یک فرض بزرگ آن را جابه‌جا می‌کند.',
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
    type: 'writing',
    order: item.order,
    difficulty: item.difficulty,
    prompt: item.prompt,
    hintFa: item.hintFa,
    mustUse: item.mustUse,
    minWords: item.minWords,
    minSentences: item.minSentences,
    accepted: item.accepted,
    skill: 'WRITING',
    explanationFa: item.explanationFa,
  });
  added.push(item.id);
}

if (added.length === 0) {
  console.error('nothing to do — this batch has already been applied. Do not re-run it.');
  process.exit(1);
}

writeFileSync(EXERCISES, `${JSON.stringify(bundle, null, 2)}\n`);
console.log(`added ${added.length} writing item(s): ${added.join(', ')}`);
