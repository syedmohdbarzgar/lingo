#!/usr/bin/env node
// Bundle 100 → 101: the last five B1 listening items that stated one fact and stopped.
//
// Friendship, emotions, the environment, eating habits and meetings each still had an item a
// caught noun answered ("Our friendship started at school."). Each line now holds the second
// half — a friendship that started at school and lasted twenty years, feelings expressed but not
// in anger, plastic recyclable yet mostly burned, sugary snacks once every day and now only on
// Fridays, minutes ready but the agenda first — and the question asks for that half.
//
// No line passes thirteen words, every lesson's own vocabulary stays in its line, and all five
// move 1 → 2. With this batch the B1 first-encounter set has no one-clause item left except the
// two that were already two-clause (`experiences.ex.06`, `agreeing.ex.08`, `goals.ex.08`).
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'b1.friendship.ex.08': {
    text: 'Our friendship started at school, and it has lasted twenty years.',
    questionFa: 'دوستی چند سال دوام داشته؟ عدد را بنویس.',
    accepted: ['twenty', '20'],
    explanationFa:
      'به started at school … lasted twenty years گوش کن: از مدرسه تا حالا بیست سال. friendship /ˈfrendʃɪp/ تکیهٔ بخش اول.',
    difficulty: 2,
  },
  'b1.emotions.ex.08': {
    text: 'It is good to express your feelings, but not in anger.',
    questionFa: 'احساسات را چگونه نباید بیان کرد؟',
    accepted: ['anger'],
    explanationFa:
      'به express your feelings … but not in anger گوش کن: بیان احساس خوب است، ولی با خشم نه. express /ɪkˈspres/ تکیهٔ دوم.',
    difficulty: 2,
  },
  'b1.environment.ex.08': {
    text: 'Plastic waste can be recycled, but most of it is burned.',
    questionFa: 'بیشتر زبالهٔ پلاستیکی چه می‌شود؟',
    accepted: ['burned', 'burnt'],
    explanationFa:
      'به recycled … but most of it is burned گوش کن: بازیافت ممکن است، ولی بیشترش سوزانده می‌شود. waste /weɪst/ و recycled /ˌriːˈsaɪkld/.',
    difficulty: 2,
  },
  'b1.eating-habits.ex.08': {
    text: 'She used to eat sugary snacks every day, but now only on Fridays.',
    questionFa: 'الان چه وقت‌هایی خوراکی شیرین می‌خورد؟',
    accepted: ['fridays', 'friday'],
    explanationFa:
      'به used to … every day … but now only on Fridays گوش کن: قبلاً هر روز و الان فقط جمعه‌ها. used to /ˈjuːstə/ یک‌جا تلفظ می‌شود.',
    difficulty: 2,
  },
  'b1.meetings.ex.08': {
    text: 'The minutes are ready, but we ought to start with the agenda.',
    questionFa: 'با چه چیزی باید شروع کنند؟',
    accepted: ['agenda'],
    explanationFa:
      'به minutes are ready … but start with the agenda گوش کن: صورت‌جلسه آماده است و شروع با دستور جلسه. ought to /ˈɔːtə/.',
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
