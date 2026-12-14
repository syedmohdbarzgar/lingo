#!/usr/bin/env node
// Bundle 102 → 103: twelve more B2 listening items that stated one fact and stopped.
//
// Every one of them could be answered by catching the noun the line already named
// ("Recycling can help reduce the amount of waste."). Each line now carries a second
// half — the partner who never checked the sources, the food waste that still goes to
// landfill, the team with no budget, the paper that stops printing, the invoice that
// charged for two, the margin that falls, the tax that was huge, the warning the team
// ignores, the roof that needs repairs, the class size that helps memory, the photo
// still unverified, the invented numbers — and the question asks for that half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all twelve
// move 1 → 2.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'b2.technology.ex.06': {
    text: 'Artificial intelligence writes our reports, but nobody checks its sources.',
    questionFa: 'چه چیزی را هیچ‌کس بررسی نمی‌کند؟ یک کلمه.',
    accepted: ['sources'],
    explanationFa:
      'به writes … but nobody checks its sources گوش کن: هوش مصنوعی می‌نویسد، ولی منبع بررسی نمی‌شود. sources /sɔːsɪz/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.environment.ex.06': {
    text: 'Recycling helps with plastic, but most food waste still goes to landfill.',
    questionFa: 'بیشتر زبالهٔ غذایی کجا می‌رود؟ یک کلمه.',
    accepted: ['landfill'],
    explanationFa:
      'به helps with plastic … but most food waste goes to landfill گوش کن: پلاستیک بازیافت می‌شود، ولی غذای دورریز دفن می‌شود. landfill /ˈlændfɪl/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.interview.ex.06': {
    text: 'I was in charge of fifteen people, but the team had no budget.',
    questionFa: 'تیم چه چیزی نداشت؟ یک کلمه.',
    accepted: ['budget'],
    explanationFa:
      'به in charge of fifteen people … but the team had no budget گوش کن: مدیریت بود، بودجه نبود. budget /ˈbʌdʒɪt/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.media.ex.06': {
    text: 'The newspaper has printed since 1850, but its print edition stops in June.',
    questionFa: 'نسخهٔ چاپی در چه ماهی متوقف می‌شود؟ یک کلمه.',
    accepted: ['june'],
    explanationFa:
      'به has printed since 1850 … but its print edition stops in June گوش کن: چاپ کاغذی در ژوئن تمام می‌شود. June /dʒuːn/ یک هجا.',
    difficulty: 2,
  },
  'b2.problems.ex.05': {
    text: 'The item was delivered late, but the invoice charged for two.',
    questionFa: 'فاکتور برای چند عدد حساب کرده بود؟ عدد را بنویس.',
    accepted: ['two', '2'],
    explanationFa:
      'به delivered late … but the invoice charged for two گوش کن: کالا رسید، ولی فاکتور دو عدد حساب کرده. two /tuː/ یک هجا.',
    difficulty: 2,
  },
  'b2.negotiation.ex.08': {
    text: 'Lowering the price would win the contract, but the margin would drop.',
    questionFa: 'در این معامله چه چیزی کم می‌شود؟ یک کلمه.',
    accepted: ['margin'],
    explanationFa:
      'به win the contract … but the margin would drop گوش کن: قرارداد می‌آمد، ولی حاشیهٔ سود کم می‌شد. margin /ˈmɑːdʒɪn/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.finance.ex.08': {
    text: 'We bought in March and doubled our money, but the tax was huge.',
    questionFa: 'چه چیزی بزرگ بود؟ یک کلمه.',
    accepted: ['tax'],
    explanationFa:
      'به doubled our money … but the tax was huge گوش کن: پول دو برابر شد، ولی مالیات سنگین بود. tax /tæks/ یک هجا.',
    difficulty: 2,
  },
  'b2.ai.ex.08': {
    text: 'The model makes the same mistake again, but the team ignores the warning.',
    questionFa: 'تیم چه چیزی را نادیده می‌گیرد؟ یک کلمه.',
    accepted: ['warning'],
    explanationFa:
      'به the same mistake … but the team ignores the warning گوش کن: خطا تکرار می‌شود و هشدار نادیده می‌ماند. warning /ˈwɔːnɪŋ/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.renewables.ex.08': {
    text: 'Solar panels cut the bills, but the roof needs repairs first.',
    questionFa: 'سقف اول به چه چیزی نیاز دارد؟ یک کلمه.',
    accepted: ['repairs'],
    explanationFa:
      'به cut the bills … but the roof needs repairs first گوش کن: صورتحساب کم می‌شود، ولی اول سقف تعمیر می‌خواهد. repairs /rɪˈpeəz/ تکیهٔ دوم.',
    difficulty: 2,
  },
  'b2.education.ex.08': {
    text: 'Students talk more in small classes, and they remember the lesson longer.',
    questionFa: 'دانش‌آموزان درس را چه مدت به یاد می‌آورند؟ یک کلمه.',
    accepted: ['longer'],
    explanationFa:
      'به talk more in small classes … and remember the lesson longer گوش کن: کلاس کوچک گفتگو می‌دهد و یادگیری می‌ماند. longer /ˈlɒŋɡə/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.media-literacy.ex.08': {
    text: 'Every claim is checked, but the photo is still unverified.',
    questionFa: 'چه چیزی هنوز تأیید نشده است؟ یک کلمه.',
    accepted: ['photo'],
    explanationFa:
      'به every claim is checked … but the photo is still unverified گوش کن: ادعا بررسی شد، عکس نه. photo /ˈfəʊtəʊ/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.persuasion.ex.08': {
    text: 'One testimonial sold more than any slogan, but its numbers were invented.',
    questionFa: 'در آن نظر مشتری چه چیزی ساختگی بود؟ یک کلمه.',
    accepted: ['invented', 'numbers'],
    explanationFa:
      'به sold more than any slogan … but its numbers were invented گوش کن: نظر مؤثر بود، ولی عددها ساختگی بودند. invented /ɪnˈventɪd/ تکیهٔ دوم.',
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
