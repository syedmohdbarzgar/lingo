#!/usr/bin/env node
// Bundle 99 → 100: six B1 listening items, one fact each, and the hundredth bundle.
//
// The remaining B1 first-encounter items in news, plans, background, job hunting, new skills
// and social media each stated one thing ("My background is in engineering."). Each line now
// carries what changed or what did not happen — the old airport closes in June and the new one
// opens next year, the move planned for June did not happen, engineering is the background but
// sales is the job, marketing was applied for and sales was offered, reading helps but practice
// is what improves, three apps were tried and this one is used since last year.
//
// No line passes thirteen words, every lesson's own vocabulary word stays in its line, and all
// six move 1 → 2.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'b1.news.ex.06': {
    text: 'The old airport closes in June, and the new airport opens next year.',
    questionFa: 'فرودگاه قدیمی چه زمانی بسته می‌شود؟',
    accepted: ['june'],
    explanationFa:
      'به old airport closes in June … new airport next year گوش کن: قدیمی در ژوئن بسته می‌شود. will be opened مجهول آینده با تکیه روی opened.',
    difficulty: 2,
  },
  'b1.plans.ex.06': {
    text: 'We planned to move in June, but the new flat was not ready.',
    questionFa: 'قرار بود چه ماهی اسباب‌کشی کنند؟',
    accepted: ['june'],
    explanationFa:
      'به planned to move in June … but not ready گوش کن: قرار بود ژوئن باشد. going to در گفتار سریع /ɡənə/ شنیده می‌شود.',
    difficulty: 2,
  },
  'b1.personal-background.ex.08': {
    text: 'My background is in engineering, but I work in sales now.',
    questionFa: 'الان در چه کاری کار می‌کند؟',
    accepted: ['sales'],
    explanationFa:
      'به background engineering … but work in sales now گوش کن: تحصیلات مهندسی و کار فروش. background /ˈbækɡraʊnd/ تکیهٔ بخش اول.',
    difficulty: 2,
  },
  'b1.job-hunting.ex.08': {
    text: 'I applied for a position in marketing, but they offered me sales.',
    questionFa: 'چه سمتی پیشنهاد شد؟',
    accepted: ['sales'],
    explanationFa:
      'به applied for marketing … but offered sales گوش کن: درخواست بازاریابی بود و پیشنهاد فروش. applied /əˈplaɪd/ و position /pəˈzɪʃn/.',
    difficulty: 2,
  },
  'b1.new-skills.ex.08': {
    text: 'Reading helps, but practice will improve your speaking.',
    questionFa: 'چه چیزی speaking را بهتر می‌کند؟',
    accepted: ['practice'],
    explanationFa:
      'به reading helps … but practice گوش کن: خواندن کمک می‌کند و تمرین بهتر می‌کند. improve /ɪmˈpruːv/ تکیهٔ بخش دوم.',
    difficulty: 2,
  },
  'b1.social-media.ex.08': {
    text: 'I tried three apps, but I have used this one since last year.',
    questionFa: 'از چه زمانی این برنامه را استفاده می‌کند؟',
    accepted: ['last year'],
    explanationFa:
      'به tried three apps … but since last year گوش کن: از سال گذشته همین یکی. since /sɪns/ با حال کامل می‌آید.',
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
