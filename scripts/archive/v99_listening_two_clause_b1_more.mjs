#!/usr/bin/env node
// Bundle 98 → 99: six B1 listening items that a caught word could answer.
//
// Work, university, travel problems, cultural differences, storytelling and charts each still
// had an item whose line named one thing. Each now holds the second half — over ten years and
// not five, the lecture at nine with the workshop at ten, luggage missing while the passport
// is safe, a handshake here but a bow there, a mistake before the lesson, the lowest point in
// March against the highest in June — and the question asks for the half that needs the line.
//
// No line passes thirteen words, every lesson's own vocabulary word stays in its line, and all
// six move 1 → 2.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'b1.work.ex.06': {
    text: 'I have worked in this field for over ten years, not five.',
    questionFa: 'چند سال در این زمینه کار کرده است؟ عدد را بنویس.',
    accepted: ['ten', '10'],
    explanationFa:
      'به over ten years … not five گوش کن: بیشتر از ده سال است. در گفتار سریع have به /əv/ ضعیف تبدیل می‌شود.',
    difficulty: 2,
  },
  'b1.university.ex.08': {
    text: 'The lecture starts at nine, but the workshop starts at ten.',
    questionFa: 'سخنرانی ساعت چند شروع می‌شود؟',
    accepted: ['nine', '9'],
    explanationFa:
      'به lecture at nine … workshop at ten گوش کن: سخنرانی ساعت نه است. /tʃ/ در lecture /ˈlektʃə/ را بشنو.',
    difficulty: 2,
  },
  'b1.travel-problems.ex.08': {
    text: 'My luggage did not arrive, but my passport is safe.',
    questionFa: 'چه چیزی سالم رسید؟',
    accepted: ['passport'],
    explanationFa:
      'به luggage did not arrive … but passport is safe گوش کن: چمدان نرسید و پاسپورت سالم است. luggage /ˈlʌɡɪdʒ/ با /dʒ/ پایانی.',
    difficulty: 2,
  },
  'b1.cultural-differences.ex.08': {
    text: 'A handshake is common here, but a bow is polite there.',
    questionFa: 'آن‌جا چه کاری مؤدبانه است؟',
    accepted: ['bow'],
    explanationFa:
      'به handshake common here … but bow polite there گوش کن: این‌جا دست‌دادن و آن‌جا تعظیم. handshake /ˈhændʃeɪk/ با تکیهٔ بخش اول.',
    difficulty: 2,
  },
  'b1.storytelling.ex.08': {
    text: 'The main character makes a mistake, and then learns an important lesson.',
    questionFa: 'شخصیت اصلی چه چیزی یاد می‌گیرد؟',
    accepted: ['lesson'],
    explanationFa:
      'به makes a mistake … then learns a lesson گوش کن: اول اشتباه و بعد درس. character /ˈkærəktə/ با تکیهٔ بخش اول.',
    difficulty: 2,
  },
  'b1.charts.ex.08': {
    text: 'The chart shows the lowest point in March and the highest in June.',
    questionFa: 'بالاترین نقطه در کدام ماه است؟',
    accepted: ['june'],
    explanationFa:
      'به lowest in March … highest in June گوش کن: پایین‌ترین در مارس و بالاترین در ژوئن. highest با the و est ساخته می‌شود.',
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
