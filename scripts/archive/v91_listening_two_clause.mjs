#!/usr/bin/env node
// Bundle 90 → 91: seven listening items that a keyword could answer.
//
// The comprehension pass (84–90) stopped these items accepting their own transcript, but
// many still asked for a word that the line simply *says* — «کدام پیچ، دوم یا سوم؟» against
// "Take the second turning on the right." A learner who caught one number passed without
// understanding the sentence, so the item measured hearing, not comprehension.
//
// Each rewrite below keeps the item's own question (or tightens it) and adds a second
// clause the answer has to be related to: a contrast (`first … second`), a tense change
// (`used to … now`), or an order (`from eight to nine`). The answer is still one word, so
// grading and the item's difficulty band are unchanged; the explanation now names what the
// new clause does, because the old one described a sound the line no longer repeats.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

/** Every listening item a keyword could answer, with the line that makes it a question. */
const changes = {
  'a2.directions.ex.06': {
    text: 'The turning to the market is the first one, so take the second.',
    questionFa: 'کدام پیچ به بازار می‌رود؟',
    accepted: ['first', 'the first'],
    explanationFa:
      'به first و second با هم گوش کن: پیچ بازار اولی است و باید دومی را بگیری. /ɜː/ در turning و تکیهٔ اول در ˈfirst و ˈsecond را بشنو.',
  },
  'a2.health.ex.06': {
    text: 'Take one pill after breakfast and the other after dinner, never at lunch.',
    questionFa: 'قرص دوم را بعد از کدام وعده بخورد؟',
    accepted: ['dinner'],
    explanationFa:
      'به one … the other گوش کن: قرص اول breakfast و قرص دوم dinner است. /p/ در pill و /ˈdɪnə/ در dinner را بشنو.',
  },
  'a2.symptoms.ex.08': {
    text: 'My sore throat is gone, but I still have a bad cough.',
    questionFa: 'الان چه علامتی دارد؟ یک کلمه.',
    accepted: ['cough'],
    explanationFa:
      'به gone و still گوش کن: گلودرد رفع شده و cough /kɒf/ با /f/ پایانی مانده است. bad /bæd/ با /æ/ کوتاه گفته می‌شود.',
  },
  'b1.time-management.ex.08': {
    text: 'My phone used to be my biggest distraction, but now the television is.',
    questionFa: 'الان بزرگ‌ترین عامل حواس‌پرتی چیست؟',
    accepted: ['television', 'tv'],
    explanationFa:
      'به used to … but now گوش کن: وضعیت گذشته را با وضعیت الان عوض می‌کند. television /ˈtelɪvɪʒn/ با تکیهٔ اول و /ʒ/.',
    difficulty: 2,
  },
  'b1.complaints.ex.08': {
    text: 'The first box arrived damaged, so we sent a replacement; the second was fine.',
    questionFa: 'کدام جعبه آسیب دیده بود؟',
    accepted: ['first', 'the first'],
    explanationFa:
      'به so و the second گوش کن: جعبهٔ اول damaged /ˈdæmɪdʒd/ بود و جعبهٔ دوم سالم رسید.',
    difficulty: 2,
  },
  'a2.work.ex.08': {
    text: 'The meeting moves from eight to nine, so we meet an hour later.',
    questionFa: 'جلسه ساعت چند شروع می‌شود؟ عدد را بنویس.',
    accepted: ['nine', '9'],
    explanationFa:
      'به from eight to nine گوش کن: ساعت جلسه تغییر کرده است. meeting /ˈmiːtɪŋ/ با /iː/ بلند گفته می‌شود.',
  },
  'b1.banking.ex.08': {
    text: 'The transfer left today, but it reaches the other bank on Wednesday.',
    questionFa: 'پول چه روزی به بانک مقصد می‌رسد؟',
    accepted: ['wednesday'],
    explanationFa:
      'به today و but on Wednesday گوش کن: ارسال امروز است و رسیدن چهارشنبه. Wednesday /ˈwenzdeɪ/ با /d/ نانویسا در وسط.',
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
