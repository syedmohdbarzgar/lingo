#!/usr/bin/env node
// Bundle 106 → 107: the last eight one-clause C1 listening items.
//
// A caught noun answered every one of them ("Participants must be told the purpose of the
// study."). Each line now holds the second half — a purpose told but risks never explained,
// slow decisions that turn out better, a circular model with recycling alone not enough, two
// words for refusal where the first is blunt, one study that is never enough against several
// needed, a fixed budget with a timeline still to revise, an approved budget and a question
// about the pilot, a visualisation that hides the numbers — and the question asks for that
// half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all eight move 2 → 3.
// `c1.register.ex.05` already carries its contrast ("a formal reply, not a phone call") and is
// left alone.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'c1.research-ethics.ex.08': {
    text: 'Participants must be told the purpose, but the risks are never explained.',
    questionFa: 'چه چیزی هیچ‌وقت توضیح داده نمی‌شود؟ یک کلمه.',
    accepted: ['risks'],
    explanationFa:
      'به must be told the purpose … but the risks are never explained گوش کن: هدف گفته می‌شود، خطر نه. risks /rɪsks/ یک هجا.',
    difficulty: 3,
  },
  'c1.diversity-inclusion.ex.08': {
    text: 'Teams that listen to every voice decide slowly, but they decide better.',
    questionFa: 'این تیم‌ها در پایان چه تصمیمی می‌گیرند؟ یک کلمه.',
    accepted: ['better'],
    explanationFa:
      'به decide slowly … but they decide better گوش کن: کند تصمیم می‌گیرند، ولی بهتر. better /ˈbetə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.business-sustainability.ex.08': {
    text: 'A circular model keeps materials in use, but recycling alone is not enough.',
    questionFa: 'چه چیزی به‌تنهایی کافی نیست؟ یک کلمه.',
    accepted: ['recycling'],
    explanationFa:
      'به keeps materials in use … but recycling alone is not enough گوش کن: مواد در چرخه می‌مانند و بازیافت تنها کافی نیست. recycling /riːˈsaɪklɪŋ/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c1.semantic-nuance.ex.08': {
    text: 'The second word is softer, but the first is blunt.',
    questionFa: 'کدام کلمه تندتر است؟ یک کلمه.',
    accepted: ['first'],
    explanationFa:
      'به the second word is softer … but the first is blunt گوش کن: دومی نرم است، اولی تند. blunt /blʌnt/ یک هجا.',
    difficulty: 3,
  },
  'c1.argumentation.ex.08': {
    text: 'One study is never enough, and several are usually needed.',
    questionFa: 'معمولاً چند مطالعه لازم است؟ یک کلمه.',
    accepted: ['several'],
    explanationFa:
      'به one study is never enough … and several are usually needed گوش کن: یک مطالعه کافی نیست، چند لازم است. several /ˈsevrəl/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.proposals.ex.08': {
    text: 'The budget is fixed, but the timeline will be revised.',
    questionFa: 'چه چیزی بازنگری می‌شود؟ یک کلمه.',
    accepted: ['timeline'],
    explanationFa:
      'به the budget is fixed … but the timeline will be revised گوش کن: بودجه ثابت است، زمان‌بندی عوض می‌شود. timeline /ˈtaɪmlaɪn/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.stakeholders.ex.08': {
    text: 'The board approved the budget, but asked when the pilot would start.',
    questionFa: 'هیئت دربارهٔ شروع چه چیزی پرسید؟ یک کلمه.',
    accepted: ['pilot'],
    explanationFa:
      'به approved the budget … but asked when the pilot would start گوش کن: بودجه تصویب شد، پرسش دربارهٔ پایلوت بود. pilot /ˈpaɪlət/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c1.specialist-presentations.ex.08': {
    text: 'The visualisation replaced three tables, but it hides the exact numbers.',
    questionFa: 'چه چیزی پنهان می‌ماند؟ یک کلمه.',
    accepted: ['numbers'],
    explanationFa:
      'به replaced three tables … but it hides the exact numbers گوش کن: سه جدول جایش را داد، عدد دقیق پنهان شد. numbers /ˈnʌmbəz/ تکیهٔ اول.',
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
