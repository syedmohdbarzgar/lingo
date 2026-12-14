#!/usr/bin/env node
// Bundle 103 → 104: the last thirteen B2 listening items that stated one fact and stopped.
//
// A caught noun answered every one of them ("The summary fits on one page."). Each line now
// holds the second half — a statement never prepared so the director spoke without notes, a
// summary on one page with appendices on forty, rehearsal with notes as backup, a weak
// assumption a minute of rebuttal settles, an ending the critics call bold, an apology offered
// even when you were right, a survey in May with results later, a bow instead of a handshake, a
// transfer where a grievance was filed, monthly measurement with quarterly targets, five years
// of confidence with the names removed now, one month's notice against a job that starts in
// two, and a summary that should include both sides — and the question asks for that half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all thirteen move 1 → 2.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'b2.crisis.ex.08': {
    text: 'Nobody had prepared a statement, so the director spoke without notes.',
    questionFa: 'مدیر بدون چه چیزی صحبت کرد؟ یک کلمه.',
    accepted: ['notes'],
    explanationFa:
      'به had prepared … so spoke without notes گوش کن: بیانیه آماده نبود، پس بدون یادداشت صحبت شد. notes /nəʊts/ یک هجا.',
    difficulty: 2,
  },
  'b2.reports.ex.08': {
    text: 'The summary fits on one page, but the appendices run to forty.',
    questionFa: 'پیوست‌ها تا چند صفحه می‌رسند؟ عدد را بنویس.',
    accepted: ['forty', '40'],
    explanationFa:
      'به fits on one page … but the appendices run to forty گوش کن: خلاصه کوتاه است، پیوست‌ها بلند. forty /ˈfɔːti/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.presentations.ex.08': {
    text: 'Confidence comes from rehearsal, and the notes are a backup.',
    questionFa: 'چه چیزی نقش پشتیبان دارد؟ یک کلمه.',
    accepted: ['notes'],
    explanationFa:
      'به comes from rehearsal … and the notes are a backup گوش کن: تمرین اصلی است، یادداشت پشتیبان. backup /ˈbækʌp/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.debate.ex.08': {
    text: 'Her argument rests on one weak assumption, so the rebuttal takes a minute.',
    questionFa: 'رد کردن استدلال چقدر طول می‌کشد؟ یک کلمه.',
    accepted: ['minute'],
    explanationFa:
      'به one weak assumption … so the rebuttal takes a minute گوش کن: فرض ضعیف است و ردّش کوتاه. minute /ˈmɪnɪt/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.review.ex.08': {
    text: 'The ending divides viewers, but critics agree it is bold.',
    questionFa: 'منتقدان پایان را چه می‌دانند؟ یک کلمه.',
    accepted: ['bold'],
    explanationFa:
      'به divides viewers … but critics agree it is bold گوش کن: بینندگان دو دسته‌اند، منتقدان هم‌نظر. bold /bəʊld/ یک هجا.',
    difficulty: 2,
  },
  'b2.idioms.ex.08': {
    text: 'You have to bite the bullet and apologise, even if you were right.',
    questionFa: 'با وجود اینکه چه بودی، باید عذرخواهی کنی؟ یک کلمه.',
    accepted: ['right'],
    explanationFa:
      'به bite the bullet … even if you were right گوش کن: عذرخواهی می‌کنی، هرچند حق با تو بود. right /raɪt/ یک هجا.',
    difficulty: 2,
  },
  'b2.phrasal-verbs.ex.08': {
    text: 'We must carry out the survey in May, but results come later.',
    questionFa: 'نتایج چه زمانی می‌آید؟ یک کلمه.',
    accepted: ['later'],
    explanationFa:
      'به carry out the survey in May … but results come later گوش کن: نظرسنجی در مه اجرا می‌شود، نتیجه بعد. later /ˈleɪtə/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.intercultural.ex.08': {
    text: 'She asked whether we shake hands, and I said we bow.',
    questionFa: 'من گفتم چه کاری انجام می‌دهیم؟ یک کلمه.',
    accepted: ['bow'],
    explanationFa:
      'به whether we shake hands … and I said we bow گوش کن: پرسید دست می‌دهیم، گفتم تعظیم می‌کنیم. bow /baʊ/ یک هجا.',
    difficulty: 2,
  },
  'b2.workplace-conflict.ex.08': {
    text: 'She filed a formal grievance, but the manager offered a transfer.',
    questionFa: 'مدیر چه چیزی پیشنهاد داد؟ یک کلمه.',
    accepted: ['transfer'],
    explanationFa:
      'به filed a formal grievance … but the manager offered a transfer گوش کن: شکایت ثبت شد، انتقال پیشنهاد شد. transfer /ˈtrænsfɜː/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.strategy.ex.08': {
    text: 'The results will be measured monthly, and the targets change each quarter.',
    questionFa: 'اهداف هر چند وقت عوض می‌شود؟ یک کلمه.',
    accepted: ['quarter'],
    explanationFa:
      'به measured monthly … and the targets change each quarter گوش کن: سنجش ماهانه است، هدف‌ها فصلی عوض می‌شوند. quarter /ˈkwɔːtə/ تکیهٔ اول.',
    difficulty: 2,
  },
  'b2.ethics.ex.08': {
    text: 'The report stays confidential for five years, but the names are removed now.',
    questionFa: 'الان چه چیزی حذف می‌شود؟ یک کلمه.',
    accepted: ['names'],
    explanationFa:
      'به confidential for five years … but the names are removed now گوش کن: گزارش می‌ماند، نام‌ها حذف می‌شوند. names /neɪmz/ یک هجا.',
    difficulty: 2,
  },
  'b2.career-decisions.ex.08': {
    text: 'My notice period is one month, but the new job starts in two.',
    questionFa: 'شغل جدید در چند ماه شروع می‌شود؟ عدد را بنویس.',
    accepted: ['two', '2'],
    explanationFa:
      'به notice period is one month … but the new job starts in two گوش کن: اطلاع یک ماه است، شروع دو ماه. two /tuː/ یک هجا.',
    difficulty: 2,
  },
  'b2.viewpoints.ex.08': {
    text: 'A one-sided summary convinces nobody, so we should include both.',
    questionFa: 'خلاصه باید چند طرف را در خود داشته باشد؟ یک کلمه.',
    accepted: ['both'],
    explanationFa:
      'به a one-sided summary convinces nobody … so we should include both گوش کن: یک‌طرفه کسی را قانع نمی‌کند، هر دو طرف لازم است. both /bəʊθ/ یک هجا.',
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
