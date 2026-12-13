#!/usr/bin/env node
// Bundle 96 → 97: six A2 listening items whose line stated one bare fact.
//
// The A2 travel-and-money lessons still had items a caught number or noun could answer
// ("The total is twelve dollars."). Each now puts the answer next to a second fact —
// a choice at the desk (sixty with breakfast, fifty without), a later hour (checkout at
// eleven, bags until two), the sum behind the total (four for the coffee, twelve all in),
// what the rent does *not* include (water yes, electricity extra), a club that is not the
// one (chess, not tennis) and a plan that moved (June, now next month).
//
// Every lesson's own vocabulary word stays in its line, no line passes thirteen words, and
// all six move 1 → 2, the A2 ceiling.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'a2.hobbies.ex.05': {
    text: 'I am a member of a chess club, not a tennis club.',
    questionFa: 'عضو چه باشگاهی است؟',
    accepted: ['chess'],
    explanationFa:
      'به member of a chess club … not a tennis club گوش کن: باشگاه شطرنج است. chess با /tʃ/ شروع می‌شود.',
    difficulty: 2,
  },
  'a2.hotel-booking.ex.08': {
    text: 'The room costs sixty euros per night with breakfast, or fifty without.',
    questionFa: 'اتاق با صبحانه شبی چند یورو است؟',
    accepted: ['sixty', '60'],
    explanationFa:
      'به sixty with breakfast … or fifty without گوش کن: با صبحانه شصت. per /pər/ کوتاه و sixty /ˈsɪksti/ با تکیهٔ اول.',
    difficulty: 2,
  },
  'a2.hotel-checkin.ex.08': {
    text: 'Checkout is at eleven, but you can leave your bags until two.',
    questionFa: 'تخلیهٔ اتاق ساعت چند است؟',
    accepted: ['eleven', '11'],
    explanationFa:
      'به checkout at eleven … bags until two گوش کن: تحویل اتاق یازده است و چمدان تا دو می‌ماند. checkout /ˈtʃekaʊt/ تکیهٔ اول.',
    difficulty: 2,
  },
  'a2.payments.ex.08': {
    text: 'The coffee is four dollars, so the total is twelve.',
    questionFa: 'جمع کل چند دلار است؟',
    accepted: ['twelve', '12'],
    explanationFa:
      'به coffee four … so total twelve گوش کن: چهار برای قهوه و جمع دوازده. total /ˈtəʊtl/ و twelve با /tw/.',
    difficulty: 2,
  },
  'a2.renting.ex.08': {
    text: 'The rent includes water, but electricity is extra.',
    questionFa: 'چه چیزی در اجاره نیست؟',
    accepted: ['electricity'],
    explanationFa:
      'به includes water … but electricity extra گوش کن: آب در اجاره هست و برق نه. electricity /ɪˌlekˈtrɪsəti/ تکیهٔ هجای سوم.',
    difficulty: 2,
  },
  'a2.future-plans.ex.08': {
    text: 'My plan was to start in June, but the new course begins next month.',
    questionFa: 'درس تازه چه زمانی شروع می‌شود؟',
    accepted: ['next month', 'month'],
    explanationFa:
      'به plan was June … but begins next month گوش کن: قرار بود خرداد باشد و درس تازه ماه بعد شروع می‌شود. course /kɔːs/.',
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
