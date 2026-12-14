#!/usr/bin/env node
// Bundle 105 → 106: ten more C1 listening items that stated one fact and stopped.
//
// A caught noun answered every one of them ("The data show that the effect is small."). Each
// line now holds the second half — a bank that waited while inflation rose, data deleted after
// ninety days but kept in backups forever, a panel that anchored on the first of two figures, a
// large sample with a small effect, a Monday report that omitted the figure, teams merged while
// both managers stayed, a stable supplier whose one delay costs two weeks, a survey designed in
// April and conducted in June, a study that controlled for income but forgot age, a steep fall
// against a steeper 2019 — and the question asks for that half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all ten move 2 → 3.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'c1.economy.ex.08': {
    text: 'The bank waited a year, so inflation is higher now.',
    questionFa: 'تورم حالا در چه وضعی است؟ یک کلمه.',
    accepted: ['higher'],
    explanationFa:
      'به waited a year … so inflation is higher now گوش کن: بانک صبر کرد و تورم بالا رفت. higher /ˈhaɪə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.tech-ethics.ex.08': {
    text: 'Data should be deleted after ninety days, but backups keep it forever.',
    questionFa: 'نسخه‌های پشتیبان داده را چه مدت نگه می‌دارند؟ یک کلمه.',
    accepted: ['forever'],
    explanationFa:
      'به deleted after ninety days … but backups keep it forever گوش کن: پاک‌سازی نود روزه است، پشتیبان همیشگی. forever /fərˈevə/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c1.cognitive-bias.ex.08': {
    text: 'The panel heard two figures, but it anchored on the first.',
    questionFa: 'روی کدام عدد تکیه کرد؟ یک کلمه.',
    accepted: ['first'],
    explanationFa:
      'به heard two figures … but anchored on the first گوش کن: دو عدد شنید و اولی را گرفت. first /fɜːst/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.statistics.ex.08': {
    text: 'The sample is large, but the effect is still small.',
    questionFa: 'نمونه چه وضعی دارد؟ یک کلمه.',
    accepted: ['large'],
    explanationFa:
      'به the sample is large … but the effect is small گوش کن: نمونه بزرگ است، اثر نه. large /lɑːdʒ/ یک هجا.',
    difficulty: 3,
  },
  'c1.media-analysis.ex.08': {
    text: 'The report was published on Monday, but it omitted the figure.',
    questionFa: 'گزارش چه چیزی را جا انداخت؟ یک کلمه.',
    accepted: ['figure'],
    explanationFa:
      'به published on Monday … but it omitted the figure گوش کن: گزارش چاپ شد، عدد حذف شد. figure /ˈfɪɡə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.org-change.ex.08': {
    text: 'Two teams were merged, but the old managers both stayed.',
    questionFa: 'چه کسانی ماندند؟ یک کلمه.',
    accepted: ['managers'],
    explanationFa:
      'به two teams were merged … but the managers stayed گوش کن: تیم‌ها یکی شدند، مدیران ماندند. managers /ˈmænɪdʒəz/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.risk.ex.08': {
    text: 'The supplier is stable, yet one delay would cost two weeks.',
    questionFa: 'یک تأخیر چند هفته هزینه دارد؟ عدد را بنویس.',
    accepted: ['two', '2'],
    explanationFa:
      'به is stable … yet one delay would cost two weeks گوش کن: تأمین‌کننده پایدار است، ولی یک تأخیر دو هفته است. two /tuː/ یک هجا.',
    difficulty: 3,
  },
  'c1.research-reports.ex.08': {
    text: 'The survey was designed in April, but conducted in June.',
    questionFa: 'نظرسنجی در چه ماهی اجرا شد؟ یک کلمه.',
    accepted: ['june'],
    explanationFa:
      'به designed in April … but conducted in June گوش کن: طراحی آوریل بود، اجرا ژوئن. June /dʒuːn/ یک هجا.',
    difficulty: 3,
  },
  'c1.research-method.ex.08': {
    text: 'The study controlled for income, but forgot age.',
    questionFa: 'چه چیزی فراموش شد؟ یک کلمه.',
    accepted: ['age'],
    explanationFa:
      'به controlled for income … but forgot age گوش کن: درآمد کنترل شد، سن نه. age /eɪdʒ/ یک هجا.',
    difficulty: 3,
  },
  'c1.data-interpretation.ex.08': {
    text: 'The fall is steep, but 2019 was steeper.',
    questionFa: 'کدام سال شیب بیشتری داشت؟ یک کلمه.',
    accepted: ['2019'],
    explanationFa:
      'به the fall is steep … but 2019 was steeper گوش کن: افت تند است، ۲۰۱۹ تندتر. steeper /ˈstiːpə/ تکیهٔ اول.',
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
