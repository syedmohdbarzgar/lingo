#!/usr/bin/env node
// Bundle 91 → 92: ten more listening items a caught keyword could answer.
//
// Same defect, different shape from `v91`: the answer was the one content word or number
// the line says, so the item measured hearing. Each line below now carries a second clause
// the answer depends on — a contrast (`closed … so … fourteen`), a negation
// (`we have already ordered, so we need the bill, not the menu`), a time that moved
// (`was on Saturday, but it is now on Sunday`), or a quantity split across two parts of the
// day (`one in the morning and two in the evening`).
//
// Answers stay one word (or a number), so grading and the level's difficulty band are
// unchanged; the two B1-style contrasts at A2 move 1 → 2 where the item needed the contrast
// to be understood at all. Explanations were rewritten because each described a sound the
// old line repeated.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'a2.airport.ex.05': {
    text: 'Gate twelve is closed today, so your flight leaves from gate fourteen.',
    questionFa: 'پرواز از کدام دروازه حرکت می‌کند؟ عدد را بنویس.',
    accepted: ['fourteen', '14'],
    explanationFa:
      'به closed today و so گوش کن: دروازهٔ دوازده بسته است و پرواز از fourteen /ˌfɔːˈtiːn/ می‌رود؛ -teen تکیهٔ پایانی دارد.',
    difficulty: 2,
  },
  'a2.restaurant.ex.05': {
    text: 'We have already ordered, so we need the bill, not the menu.',
    questionFa: 'چه چیزی لازم دارند؟',
    accepted: ['bill'],
    explanationFa:
      'به already ordered و not the menu گوش کن: غذا سفارش داده شده، پس bill /bɪl/ با /b/ پایانی لازم است.',
    difficulty: 2,
  },
  'a2.buying-clothes.ex.08': {
    text: 'The shirt fits well, but these jeans are too tight.',
    questionFa: 'کدام لباس اندازه‌اش خوب است؟ یک کلمه.',
    accepted: ['shirt'],
    explanationFa:
      'به fits well و but گوش کن: shirt اندازهٔ خوبی دارد و jeans /dʒiːnz/ با tight /taɪt/ تنگ است.',
  },
  'a2.childhood.ex.08': {
    text: 'My neighbourhood was noisy, but our house had a quiet garden.',
    questionFa: 'کدام جای خانه آرام بود؟ یک کلمه.',
    accepted: ['garden'],
    explanationFa:
      'به noisy و but گوش کن: محله شلوغ بود و garden /ˈɡɑːdn/ آرام. neighbourhood /ˈneɪbəhʊd/ سه هجا دارد.',
    difficulty: 2,
  },
  'a2.comparing.ex.08': {
    text: 'The new chairs are cheaper, but the old ones are more comfortable.',
    questionFa: 'کدام صندلی‌ها راحت‌ترند، جدید یا قدیمی؟',
    accepted: ['old'],
    explanationFa:
      'به cheaper و but more comfortable گوش کن: قدیمی‌ها راحت‌ترند. comfortable /ˈkʌmftəbl/ سه هجا خوانده می‌شود و ones جایگزین chairs است.',
  },
  'a2.pharmacy.ex.08': {
    text: 'Take one pill in the morning and two in the evening.',
    questionFa: 'شب چند قرص باید بخورد؟ عدد را بنویس.',
    accepted: ['two', '2'],
    explanationFa:
      'به one in the morning و two in the evening گوش کن: صبح یکی و شب دو. pills /pɪlz/ با /z/ پایانی.',
    difficulty: 2,
  },
  'a2.train-bus.ex.08': {
    text: 'The coach leaves every two hours, so after nine the next is at eleven.',
    questionFa: 'اتوبوس بعد از ساعت نه چه ساعتی حرکت می‌کند؟ عدد را بنویس.',
    accepted: ['eleven', '11'],
    explanationFa:
      'به every two hours و so گوش کن: با فاصلهٔ دو ساعت، حرکت بعد از نه، eleven /ɪˈlevn/ است. coach /kəʊtʃ/.',
    difficulty: 2,
  },
  'a2.invitations.ex.08': {
    // «sorry» is a word this lesson ships, so the line keeps it; a rewrite that dropped it
    // failed `VocabularyContentTest`, which asks every shipped word to be asked back.
    text: 'I am sorry, I cannot come on Friday, but Saturday is fine for me.',
    questionFa: 'کدام روز می‌تواند بیاید؟',
    accepted: ['saturday'],
    explanationFa:
      'به sorry و but گوش کن: جمعه نمی‌تواند و Saturday /ˈsætədeɪ/ را می‌تواند؛ تکیه روی هجای اول.',
  },
  'a2.opinions.ex.08': {
    text: 'I drink coffee in the morning, but I prefer tea in the evening.',
    questionFa: 'شب‌ها چه چیزی را ترجیح می‌دهد؟',
    accepted: ['tea'],
    explanationFa:
      'به in the morning و but in the evening گوش کن: صبح قهوه و شب tea /tiː/. prefer /prɪˈfɜː/ تکیه روی هجای دوم دارد.',
  },
  'a2.sports.ex.08': {
    text: 'The match was on Saturday, but it is now on Sunday at five.',
    questionFa: 'مسابقه حالا چه روزی است؟',
    accepted: ['sunday'],
    explanationFa:
      'به was on Saturday و but now on Sunday گوش کن: روز عوض شده. Sunday /ˈsʌndeɪ/ تکیه روی هجای اول دارد.',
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
