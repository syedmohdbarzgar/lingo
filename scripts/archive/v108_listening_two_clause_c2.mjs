#!/usr/bin/env node
// Bundle 107 → 108: the first ten C2 listening items that stated one fact and stopped.
//
// A caught noun answered every one of them ("Her remarks were deliberately vague."). Each line
// now holds the second half — vague remarks with a deliberate vagueness, polished rhetoric that
// lacks substance, a failed first trial and new results that corroborate the hypothesis, a novel
// about memory that never resolves the ambiguity, a conceded point followed by a return to the
// issue, a weak collocation that sounds translated, sharp self-deprecating humour that puts
// everyone at ease, an idiolect full of half-finished sentences, a guest who interrupts while
// the host keeps control, a deliberately minimal ontology with clear prose — and the question
// asks for that half.
//
// No line passes thirteen words, the lesson's own vocabulary stays, and all ten move 2 → 3.
//
// One shot: the JSON is the source of truth from here. Never re-run this file.
import { readFileSync, writeFileSync } from 'node:fs';

const EXERCISES = 'app/src/main/assets/content/exercises.json';

const changes = {
  'c2.nuance.ex.06': {
    text: 'Her remarks were vague, and the vagueness was deliberate.',
    questionFa: 'ابهام در گفته‌هایش عمدی بود یا تصادفی؟ یک کلمه.',
    accepted: ['deliberate'],
    explanationFa:
      'به were vague … the vagueness was deliberate گوش کن: جمله مبهم است و ابهام عمدی. deliberate /dɪˈlɪbərət/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.rhetoric.ex.06': {
    text: "The senator's rhetoric was polished, but the speech lacked substance.",
    questionFa: 'سخنرانی چه چیزی کم داشت؟ یک کلمه.',
    accepted: ['substance'],
    explanationFa:
      'به rhetoric was polished … but lacked substance گوش کن: لحن آراسته بود، محتوا نه. substance /ˈsʌbstəns/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.science.ex.06': {
    text: 'The first trial failed, but the new results corroborate the hypothesis.',
    questionFa: 'نتایج تازه با فرضیه چه می‌کنند؟ یک کلمه.',
    accepted: ['corroborate'],
    explanationFa:
      'به the first trial failed … but the new results corroborate گوش کن: آزمون اول شکست خورد، نتیجهٔ تازه تأیید کرد. corroborate /kəˈrɒbəreɪt/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.literature.ex.06': {
    text: 'The novel explores memory, but it never resolves the ambiguity.',
    questionFa: 'رمان دربارهٔ حافظه است و چه چیزی را حل نمی‌کند؟ یک کلمه.',
    accepted: ['ambiguity'],
    explanationFa:
      'به explores memory … but never resolves the ambiguity گوش کن: حافظه موضوع است و ابهام می‌ماند. ambiguity /ˌæmbɪˈɡjuːəti/ تکیهٔ سوم.',
    difficulty: 3,
  },
  'c2.argumentation.ex.05': {
    text: 'She conceded the point, but returned to the main issue.',
    questionFa: 'او به چه چیزی برگشت؟ یک کلمه.',
    accepted: ['issue'],
    explanationFa:
      'به conceded the point … but returned to the main issue گوش کن: نکته را پذیرفت و به موضوع اصلی برگشت. issue /ˈɪʃuː/ تکیهٔ اول.',
    difficulty: 3,
  },
  'c2.collocation.ex.05': {
    text: 'A strong collocation sounds natural, but a weak one sounds translated.',
    questionFa: 'هم‌نشینی ضعیف چگونه به گوش می‌رسد؟ یک کلمه.',
    accepted: ['translated'],
    explanationFa:
      'به sounds natural … but a weak one sounds translated گوش کن: قوی طبیعی است، ضعیف ترجمه‌شده. translated /trænsˈleɪtɪd/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.irony.ex.05': {
    text: 'Her self-deprecating humour was sharp, yet it put everyone at ease.',
    questionFa: 'این طنز چه اثری داشت؟ یک کلمه.',
    accepted: ['ease', 'relaxed', 'easy'],
    explanationFa:
      'به was sharp … yet it put everyone at ease گوش کن: طنز تیز بود، ولی فضا را آرام کرد. ease /iːz/ یک هجا.',
    difficulty: 3,
  },
  'c2.sociolinguistics.ex.08': {
    text: 'Her idiolect is formal in writing, but full of half-finished sentences.',
    questionFa: 'در گفتار چه جمله‌هایی دارد؟ یک کلمه.',
    accepted: ['half-finished', 'unfinished', 'half finished'],
    explanationFa:
      'به formal in writing … but full of half-finished sentences گوش کن: نوشتار رسمی، گفتار نیمه‌کاره. half-finished /ˌhɑːfˈfɪnɪʃt/ تکیهٔ دوم.',
    difficulty: 3,
  },
  'c2.discourse.ex.08': {
    text: 'The guest tried to interrupt, but the host controlled the turn-taking.',
    questionFa: 'چه کسی نوبت‌گیری را کنترل می‌کرد؟ یک کلمه.',
    accepted: ['host'],
    explanationFa:
      'به the guest tried to interrupt … but the host controlled گوش کن: مهمان قطع کرد، میزبان کنترل داشت. host /həʊst/ یک هجا.',
    difficulty: 3,
  },
  'c2.philosophy.ex.08': {
    text: "The paper's ontology is deliberately minimal, and its prose stays clear.",
    questionFa: 'نثر مقاله چه ویژگی دارد؟ یک کلمه.',
    accepted: ['clear'],
    explanationFa:
      'به ontology is deliberately minimal … and its prose stays clear گوش کن: هستی‌شناسی کم است و نثر روشن. clear /klɪə/ یک هجا.',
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
