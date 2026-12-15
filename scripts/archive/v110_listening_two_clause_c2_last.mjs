#!/usr/bin/env node
// Bundle 109 → 110: the last ten one-clause C2 listening items — C2 is closed.
//
// A caught noun answered every one of them ("A small distortion can reverse the writer's
// position."). Each line now holds the second half — small wording changes that leave the
// position reversed, a transliteration that keeps the sound while the sense disappears, an
// unsigned non-paper that lets an idea circulate freely, a recap that helps specialists and
// beginners, a first chapter's question answered by the denouement, a robust estimate that does
// not move, candour only after the family has been heard, a policy for shorter waits that made
// the queue longer, a clause read twice and still missed, a patronising tone that loses the
// reader immediately — and the question asks for that half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all ten move 2 → 3.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'c2.paraphrasing.ex.08': {
    text: "The wording changes little, but the writer's position is reversed.",
    questionFa: 'با تغییر کوچک واژه‌ها، موضع نویسنده چه می‌شود؟ یک کلمه.',
    accepted: ['reversed'],
    explanationFa:
      'به the wording changes little … but the position is reversed گوش کن: واژه‌ها کم عوض شدند، موضع برعکس. reversed /rɪˈvɜːst/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.translation.ex.08': {
    text: 'A transliteration keeps the sound, but the sense disappears.',
    questionFa: 'آوانویسی چه چیزی را از دست می‌دهد؟ یک کلمه.',
    accepted: ['sense', 'meaning'],
    explanationFa:
      'به keeps the sound … but the sense disappears گوش کن: صدا می‌ماند، معنا می‌رود. sense /sens/ یک هجا.',
    difficulty: 3,
  },
  'c2.diplomacy.ex.08': {
    text: 'A non-paper carries no signature, so an idea can circulate freely.',
    questionFa: 'ایده با سند بی‌امضا چگونه می‌چرخد؟ یک کلمه.',
    accepted: ['freely'],
    explanationFa:
      'به carries no signature … so an idea can circulate freely گوش کن: امضا نیست و ایده آزاد می‌چرخد. freely /ˈfriːli/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.specialist-audiences.ex.08': {
    text: 'The recap helps the specialists, and it also helps the beginners.',
    questionFa: 'علاوه بر متخصصان به چه کسانی کمک می‌کند؟ یک کلمه.',
    accepted: ['beginners'],
    explanationFa:
      'به helps the specialists … and it also helps the beginners گوش کن: خلاصه برای هر دو گروه است. beginners /bɪˈɡɪnəz/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.narrative.ex.08': {
    text: 'The first chapter asks a question, and the denouement answers it.',
    questionFa: 'چه چیزی به پرسش فصل اول پاسخ می‌دهد؟ یک کلمه.',
    accepted: ['denouement'],
    explanationFa:
      'به the first chapter asks … and the denouement answers گوش کن: پرسش در آغاز، پاسخ در پایان. denouement /deɪˈnuːmɒ̃/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.uncertainty.ex.08': {
    text: 'One assumption changes, but the robust estimate does not move.',
    questionFa: 'برآورد مقاوم با تغییر یک فرض چه می‌کند؟ جابه‌جا می‌شود یا نه؟',
    accepted: ['does not move', 'stays', 'no'],
    explanationFa:
      'به one assumption changes … but the estimate does not move گوش کن: فرض عوض شد، برآورد نماند سر جایش. robust /rəʊˈbʌst/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.sensitive.ex.08': {
    text: 'Candour is useful, but only after the family has been heard.',
    questionFa: 'صداقت چه زمانی کمک می‌کند؟ پیش از شنیدن خانواده یا بعد از آن؟ یک کلمه.',
    accepted: ['after'],
    explanationFa:
      'به candour is useful … but only after the family has been heard گوش کن: صراحت بعد از شنیدن خانواده. after /ˈɑːftə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.policy.ex.08': {
    text: 'The policy aimed at shorter waits, but the clinic queue grew longer.',
    questionFa: 'صف کلینیک چه شد؟ کوتاه‌تر یا بلندتر؟ یک کلمه.',
    accepted: ['longer'],
    explanationFa:
      'به aimed at shorter waits … but the queue grew longer گوش کن: هدف کوتاه‌تر بود، نتیجه بلندتر. longer /ˈlɒŋɡə/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.legal.ex.08': {
    text: 'The plaintiff read the clause twice, but still missed it.',
    questionFa: 'خواهان بند را خواند؛ فهمید یا از دست داد؟ یک کلمه.',
    accepted: ['missed'],
    explanationFa:
      'به read the clause twice … but still missed it گوش کن: دو بار خواند و باز ندید. missed /mɪst/ یک هجا.',
    difficulty: 3,
  },
  'c2.audience.ex.08': {
    text: 'A patronising tone is common, but it loses the reader immediately.',
    questionFa: 'لحن از بالا به پایین خواننده را چه زمانی از دست می‌دهد؟ یک کلمه.',
    accepted: ['immediately'],
    explanationFa:
      'به a patronising tone … but it loses the reader immediately گوش کن: این لحن رایج است و خواننده را فوری می‌پراند. immediately /ɪˈmiːdiətli/ تکیهٔ دوم.',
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
