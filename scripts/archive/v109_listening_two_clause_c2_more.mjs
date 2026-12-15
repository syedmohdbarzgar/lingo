#!/usr/bin/env node
// Bundle 108 → 109: ten more C2 listening items that stated one fact and stopped.
//
// A caught noun answered every one of them ("His inflection turned a statement into a
// warning."). Each line now holds the second half — neutral words made a warning by inflection,
// pathos at the start and logos in the second half, a report that can summarise while a thesis
// must be arguable, editing that fixes structure and proofreading that catches errors, a summary
// that repeats sources against a synthesis that answers a new question, a valid inference with a
// false premise, an isogloss that follows the river and runs north of it, an unspoken no with a
// clear implicature, a short proverb whose force dies in word-for-word translation, a pastiche
// that flatters the style it copies — and the question asks for that half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all ten move 2 → 3.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'c2.speeches.ex.08': {
    text: 'The words were neutral, but his inflection turned them into a warning.',
    questionFa: 'لحن، جمله را به چه چیزی تبدیل کرد؟ یک کلمه.',
    accepted: ['warning'],
    explanationFa:
      'به words were neutral … but his inflection گوش کن: واژه‌ها خنثی بودند، لحن هشدار ساخت. warning /ˈwɔːnɪŋ/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.advanced-persuasion.ex.08': {
    text: 'The opening relied on pathos, but logos carried the second half.',
    questionFa: 'نیمهٔ دوم سخنرانی بر چه چیزی تکیه داشت؟ یک کلمه.',
    accepted: ['logos'],
    explanationFa:
      'به relied on pathos … but logos carried the second half گوش کن: آغاز احساسی بود، نیمهٔ دوم استدلالی. logos /ˈləʊɡɒs/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.academic-writing.ex.08': {
    text: 'A report can summarise, but a thesis has to be arguable.',
    questionFa: 'تز باید چه ویژگی داشته باشد؟ یک کلمه.',
    accepted: ['arguable'],
    explanationFa:
      'به a report can summarise … but a thesis has to be arguable گوش کن: گزارش خلاصه می‌شود، تز باید قابل بحث باشد. arguable /ˈɑːɡjuəbl/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.editing.ex.08': {
    text: 'Editing fixes the structure, but proofreading catches the errors.',
    questionFa: 'نمونه‌خوانی چه چیزی را می‌گیرد؟ یک کلمه.',
    accepted: ['errors'],
    explanationFa:
      'به editing fixes the structure … but proofreading catches the errors گوش کن: ویرایش ساختار را، نمونه‌خوانی خطاها را. errors /ˈerəz/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.synthesis.ex.08': {
    text: 'A summary repeats the sources, but a synthesis answers a new question.',
    questionFa: 'ترکیب چه پرسشی را پاسخ می‌دهد؟ تازه یا همان؟ یک کلمه.',
    accepted: ['new'],
    explanationFa:
      'به a summary repeats the sources … but a synthesis answers a new question گوش کن: خلاصه تکرار است، ترکیب پرسش تازه. new /njuː/ یک هجا.',
    difficulty: 3,
  },
  'c2.argument-analysis.ex.08': {
    text: 'The inference is valid, but the premise is false.',
    questionFa: 'مقدمه درست است یا نادرست؟ یک کلمه.',
    accepted: ['false'],
    explanationFa:
      'به the inference is valid … but the premise is false گوش کن: استدلال معتبر است، مقدمه نادرست. false /fɔːls/ یک هجا.',
    difficulty: 3,
  },
  'c2.dialects.ex.08': {
    text: 'The isogloss follows the river, but it runs just north of it.',
    questionFa: 'مرز زبانی کجای رودخانه است؟ شمال یا جنوب؟ یک کلمه.',
    accepted: ['north'],
    explanationFa:
      'به follows the river … but it runs just north of it گوش کن: مرز گویشی شمال رودخانه است. north /nɔːθ/ یک هجا.',
    difficulty: 3,
  },
  'c2.pragmatics.ex.08': {
    text: 'She never said no, but the implicature was clear.',
    questionFa: 'پاسخ صریح گفته شد یا ضمنی؟ یک کلمه.',
    accepted: ['implicit', 'implied', 'implicature'],
    explanationFa:
      'به never said no … but the implicature was clear گوش کن: «نه» گفته نشد، ولی ضمنی بود. implicature /ˈɪmplɪkətʃə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.culture-expressions.ex.08': {
    text: 'The proverb is short, but word for word translation loses its force.',
    questionFa: 'ترجمهٔ کلمه‌به‌کلمه چه چیزی را از دست می‌دهد؟ یک کلمه.',
    accepted: ['force'],
    explanationFa:
      'به the proverb is short … but word for word translation loses its force گوش کن: ضرب‌المثل کوتاه است و ترجمهٔ لفظی زورش را می‌برد. force /fɔːs/ یک هجا.',
    difficulty: 3,
  },
  'c2.allusions.ex.08': {
    text: 'The pastiche is not mockery, because it flatters the style it copies.',
    questionFa: 'پاستیش با سبک اصلی چه می‌کند؟ یک کلمه.',
    accepted: ['flatters', 'flatter'],
    explanationFa:
      'به is not mockery … because it flatters the style گوش کن: پاستیش تمسخر نیست، ستایش است. flatters /ˈflætəz/ تکیهٔ اول.',
    difficulty: 3,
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
