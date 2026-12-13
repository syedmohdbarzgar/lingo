#!/usr/bin/env node
// Bundle 101 → 102: the first six B2 listening items that stated one fact and stopped.
//
// Projects, leadership, entrepreneurship, the economy, privacy and mental health each had a
// line a caught noun answered ("The report has been sent to the client."). Each line now holds
// the second half — a report sent but no timeline, a manager who delegates yet forgets morale,
// three investors pitched but one meeting, a recession and exports halved, a changed password
// without consent, therapy that is not weakness yet still carries stigma — and the question
// asks for that half.
//
// No line passes thirteen words, every lesson's own vocabulary stays in its line, and all six
// move 1 → 2.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'b2.projects.ex.08': {
    text: 'The report has been sent, but the timeline is still missing.',
    questionFa: 'چه چیزی هنوز آماده نیست؟ یک کلمه.',
    accepted: ['timeline'],
    explanationFa:
      'به has been sent … but the timeline is missing گوش کن: گزارش فرستاده شد، ولی زمان‌بندی نیست. timeline /ˈtaɪmlaɪn/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.leadership.ex.08': {
    text: 'The manager delegates well, but she forgets to check morale.',
    questionFa: 'مدیر چه چیزی را فراموش می‌کند بررسی کند؟',
    accepted: ['morale'],
    explanationFa:
      'به delegates well … but forgets to check morale گوش کن: واگذاری خوب است، ولی روحیه بررسی نمی‌شود. morale /məˈrɑːl/ تکیهٔ دوم.',
    difficulty: 2,
  },
  'b2.entrepreneurship.ex.08': {
    text: 'They pitched the idea to three investors, but only one agreed to meet.',
    questionFa: 'چند سرمایه‌گذار قبول کرد جلسه بگذارد؟ عدد را بنویس.',
    accepted: ['one', '1'],
    explanationFa:
      'به three investors … but only one agreed گوش کن: سه نفر شنیدند و یک نفر جلسه پذیرفت. investors /ɪnˈvestəz/ تکیهٔ دوم.',
    difficulty: 2,
  },
  'b2.economy.ex.08': {
    text: 'The country entered a recession last year, and exports fell by half.',
    questionFa: 'صادرات چقدر کم شد؟ یک کلمه.',
    accepted: ['half'],
    explanationFa:
      'به a recession … and exports fell by half گوش کن: رکود آمد و صادرات نصف شد. recession /rɪˈseʃn/ تکیهٔ دوم.',
    difficulty: 2,
  },
  'b2.privacy.ex.08': {
    text: 'My password has been changed, but I never gave my consent.',
    questionFa: 'کاربر چه چیزی نداده بود؟',
    accepted: ['consent'],
    explanationFa:
      'به has been changed … but I never gave my consent گوش کن: رمز عوض شد، ولی اجازه داده نشد. consent /kənˈsent/ تکیهٔ دوم.',
    difficulty: 2,
  },
  'b2.mental-health.ex.08': {
    text: 'Therapy is not a sign of weakness, but it still carries a stigma.',
    questionFa: 'درمان هنوز با چه چیزی همراه است؟',
    accepted: ['stigma'],
    explanationFa:
      'به not a sign of weakness … but it still carries a stigma گوش کن: درمان ضعف نیست، ولی هنوز برچسب دارد. stigma /ˈstɪɡmə/ تکیهٔ اول.',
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
