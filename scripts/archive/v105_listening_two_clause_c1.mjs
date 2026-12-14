#!/usr/bin/env node
// Bundle 104 → 105: the first ten C1 listening items that stated one fact and stopped.
//
// A caught noun answered every one of them ("The findings have been subject to considerable
// debate."). Each line now holds the second half — findings debated but the sample never
// questioned, a plan chosen because it was cheaper, a film below expectation with a superb
// score, a writer who never finished the novel, a formal reply wanted rather than a phone call,
// data collected a year ago and evidence still inconclusive, a board that agreed fast on a
// clear mandate, a May settlement that leaves a weaker position, rules published without
// consulting the unions, a delegation that misread clear signals — and the question asks for
// that half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all ten move 2 → 3.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'c1.academic.ex.06': {
    text: 'The findings have been debated, but the sample size is never questioned.',
    questionFa: 'چه چیزی هیچ‌وقت زیر سؤال نمی‌رود؟ یک کلمه.',
    accepted: ['sample'],
    explanationFa:
      'به have been debated … but the sample size is never questioned گوش کن: یافته‌ها بحث شده‌اند، اندازهٔ نمونه نه. sample /ˈsɑːmpl/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.persuasion.ex.06': {
    text: 'They knew the cost but ignored it, and chose the cheaper plan.',
    questionFa: 'کدام طرح را انتخاب کردند؟ یک کلمه.',
    accepted: ['cheaper'],
    explanationFa:
      'به knew the cost but ignored it … and chose the cheaper plan گوش کن: هزینه را می‌دانستند و طرح ارزان‌تر را برداشتند. cheaper /ˈtʃiːpə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.culture.ex.06': {
    text: 'The film was weaker than I expected, but the score was superb.',
    questionFa: 'چه چیزی عالی بود؟ یک کلمه.',
    accepted: ['superb'],
    explanationFa:
      'به weaker than I expected … but the score was superb گوش کن: فیلم ضعیف‌تر از انتظار بود، موسیقی عالی. superb /suːˈpɜːb/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c1.phrasal-idioms.ex.06': {
    text: 'He ended up a famous writer, but he never finished the novel.',
    questionFa: 'چه چیزی را تمام نکرد؟ یک کلمه.',
    accepted: ['novel'],
    explanationFa:
      'به ended up a famous writer … but never finished the novel گوش کن: نویسندهٔ مشهور شد، رمان را تمام نکرد. novel /ˈnɒvl/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.register.ex.05': {
    text: 'We would be grateful for a formal reply, not a phone call.',
    questionFa: 'چه چیزی جای پاسخ رسمی را نمی‌گیرد؟ یک کلمه.',
    accepted: ['phone'],
    explanationFa:
      'به a formal reply … not a phone call گوش کن: پاسخ رسمی لازم است، تماس تلفنی کافی نیست. phone /fəʊn/ یک هجا.',
    difficulty: 3,
  },
  'c1.cohesion.ex.05': {
    text: 'The data were collected last year, but the evidence is still inconclusive.',
    questionFa: 'شواهد در چه وضعی است؟ یک کلمه.',
    accepted: ['inconclusive'],
    explanationFa:
      'به collected last year … but the evidence is still inconclusive گوش کن: داده هست، ولی نتیجه قطعی نیست. inconclusive /ˌɪnkənˈkluːsɪv/ تکیهٔ سوم.',
    difficulty: 3,
  },
  'c1.executive.ex.08': {
    text: 'Rarely has the board agreed so fast, and the mandate is clear.',
    questionFa: 'حکم چه ویژگی دارد؟ یک کلمه.',
    accepted: ['clear'],
    explanationFa:
      'به rarely has the board agreed … and the mandate is clear گوش کن: تصویب سریع بود و حکم روشن. clear /klɪə/ یک هجا.',
    difficulty: 3,
  },
  'c1.negotiation.ex.08': {
    text: 'We settled in May, so we are now in a weaker position.',
    questionFa: 'موقعیت ما حالا چگونه است؟ یک کلمه.',
    accepted: ['weaker'],
    explanationFa:
      'به settled in May … so we are now in a weaker position گوش کن: توافق در مه بود و موقعیت ضعیف‌تر شد. weaker /ˈwiːkə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.policy.ex.08': {
    text: 'The ministry published the rules, but it never consulted the unions.',
    questionFa: 'وزارت با چه کسی مشورت نکرد؟ یک کلمه.',
    accepted: ['unions'],
    explanationFa:
      'به published the rules … but it never consulted the unions گوش کن: قانون منتشر شد، مشورت نه. unions /ˈjuːniənz/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.international.ex.08': {
    text: 'The summit sent clear signals, but the delegation misread them.',
    questionFa: 'هیئت چه کاری کرد؟ یک کلمه.',
    accepted: ['misread'],
    explanationFa:
      'به sent clear signals … but the delegation misread them گوش کن: نشانه‌ها روشن بودند و بد خوانده شدند. misread /ˌmɪsˈriːd/ تکیهٔ دوم.',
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
