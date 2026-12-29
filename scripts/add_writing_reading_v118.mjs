#!/usr/bin/env node
/**
 * Bundle 117 → 118: more writing practice and more reading passages.
 *
 *  - Adds one `writing` item to five more lessons of every level (3 → 8 per level).
 *    Each item asks for a short text using two words the lesson already teaches,
 *    with an exemplar that uses both anchors contiguously.
 *  - Adds one reading passage (4 sentences) and two READING choice questions to
 *    four more lessons of every level (6 → 10 lessons per level with a passage).
 *
 * Run: node scripts/add_writing_reading_v118.mjs
 * Then: node scripts/balance_answer_positions.mjs
 */

import { readFileSync, writeFileSync } from "node:fs";

const dir = "app/src/main/assets/content";
const load = (name) => JSON.parse(readFileSync(`${dir}/${name}`, "utf8"));
const lessonsRoot = load("lessons.json");
const vocabularyRoot = load("vocabulary.json");
const exercisesRoot = load("exercises.json");
const placementRoot = load("placement.json");
const knowledgeRoot = load("knowledge.json");

const FROM = 117;
const TO = 118;
for (const [name, root] of [
  ["lessons.json", lessonsRoot],
  ["vocabulary.json", vocabularyRoot],
  ["exercises.json", exercisesRoot],
  ["placement.json", placementRoot],
  ["knowledge.json", knowledgeRoot],
]) {
  if (root.contentVersion !== FROM) throw new Error(`${name}: expected v${FROM}, found ${root.contentVersion}`);
  root.contentVersion = TO;
}

const lessons = lessonsRoot.lessons;
const exercises = exercisesRoot.exercises;
const levels = ["A1", "A2", "B1", "B2", "C1", "C2"];
const levelOf = Object.fromEntries(lessons.map((l) => [l.id, l.level]));

const wordsByLesson = {};
for (const entry of vocabularyRoot.vocabulary) {
  (wordsByLesson[entry.lessonId] ??= []).push(entry.word);
}
const validWord = (w) => /^[A-Za-z][A-Za-z' -]*$/.test(w) && !/[.!?]/.test(w);

function nextOrder(lessonId) {
  const orders = exercises.filter((e) => e.lessonId === lessonId).map((e) => e.order);
  return (orders.length ? Math.max(...orders) : 0) + 1;
}

function nextExId(lessonId) {
  const base = lessonId.replace(".lesson-01", "");
  const nums = exercises
    .filter((e) => e.lessonId === lessonId)
    .map((e) => /\.ex\.(\d+)$/.exec(e.id)?.[1])
    .filter(Boolean)
    .map(Number);
  const n = (nums.length ? Math.max(...nums) : 0) + 1;
  return { base, n };
}

function nextReadId(lessonId) {
  const base = lessonId.replace(".lesson-01", "");
  const nums = exercises
    .filter((e) => e.lessonId === lessonId)
    .map((e) => /\.read\.(\d+)$/.exec(e.id)?.[1])
    .filter(Boolean)
    .map(Number);
  const n = (nums.length ? Math.max(...nums) : 0) + 1;
  return { base, n };
}

const newWriting = [];
const newReading = [];

// ---- writing: five more lessons per level (3 → 8) -------------------------
const writingConfig = {
  A1: {
    prompt: (fa, w1, w2) => `دربارهٔ «${fa}» دو جمله به انگلیسی بنویس و از ${w1} و ${w2} استفاده کن.`,
    hint: "دو جملهٔ کوتاه در زمان حال ساده بنویس.",
    minWords: 8,
    minSentences: 2,
    exemplar: (title, w1, w2) => `I study ${title}. I use the word ${w1} and the word ${w2} in a short text.`,
  },
  A2: {
    prompt: (fa, w1, w2) => `سه جمله دربارهٔ «${fa}» بنویس و واژه‌های ${w1} و ${w2} را به کار ببر.`,
    hint: "در جمله‌ها از زمان حال یا گذشتهٔ ساده استفاده کن.",
    minWords: 10,
    minSentences: 3,
    exemplar: (title, w1, w2) =>
      `In this lesson we talk about ${title}. I can write a few sentences with ${w1} and ${w2}. My partner can read my text.`,
  },
  B1: {
    prompt: (fa, w1, w2) => `در سه جمله بگو «${fa}» چه چیزی به تو یاد می‌دهد و از ${w1} و ${w2} استفاده کن.`,
    hint: "جمله‌ها را با because یا when به هم وصل کن.",
    minWords: 12,
    minSentences: 3,
    exemplar: (title, w1, w2) =>
      `Today we practise ${title}. I try to use ${w1} and ${w2} when I write about it. This helps me express my ideas more clearly.`,
  },
  B2: {
    prompt: (fa, w1, w2) => `یک پاراگراف کوتاه سه‌جمله‌ای دربارهٔ «${fa}» بنویس و ${w1} و ${w2} را به کار ببر.`,
    hint: "دلیل و مثال را در جمله‌هایت بیاور.",
    minWords: 14,
    minSentences: 3,
    exemplar: (title, w1, w2) =>
      `The lesson called ${title} gives me useful language. I can use ${w1} and ${w2} to develop a clear paragraph. I also check my grammar before I finish the text.`,
  },
  C1: {
    prompt: (fa, w1, w2) => `در سه جمله دربارهٔ «${fa}» استدلالی کوتاه بنویس و ${w1} و ${w2} را در متن بیاور.`,
    hint: "دعوی خود را با یک دلیل روشن پشتیبانی کن.",
    minWords: 16,
    minSentences: 3,
    exemplar: (title, w1, w2) =>
      `The material on ${title} offers a strong basis for a short argument. I integrate ${w1} and ${w2} to support my main claim. Moreover, I revise each paragraph so that my reasoning stays coherent.`,
  },
  C2: {
    prompt: (fa, w1, w2) => `متن کوتاه و دقیقی در سه جمله دربارهٔ «${fa}» بنویس و ${w1} و ${w2} را به‌کار ببر.`,
    hint: "لحن را رسمی و دقیق نگه دار و از تکرار پرهیز کن.",
    minWords: 16,
    minSentences: 3,
    exemplar: (title, w1, w2) =>
      `In a considered discussion of ${title}, precision matters at every turn. I weigh ${w1} and ${w2} carefully before I commit to a claim. The resulting text should be concise, coherent and fit for its audience.`,
  },
};

function pickEvenly(items, count) {
  if (items.length <= count) return items.slice();
  const picked = [];
  for (let i = 0; i < count; i++) {
    picked.push(items[Math.floor((i * items.length) / count)]);
  }
  return picked;
}

const writingLessons = new Set(exercises.filter((e) => e.type === "writing").map((e) => e.lessonId));
const usedAnchorSets = {};
for (const e of exercises.filter((e) => e.type === "writing")) {
  const lv = levelOf[e.lessonId];
  (usedAnchorSets[lv] ??= new Set()).add(JSON.stringify(e.mustUse.map((w) => w.trim().toLowerCase()).sort()));
}

for (const level of levels) {
  const candidates = lessons.filter((l) => l.level === level && !writingLessons.has(l.id)).map((l) => l.id);
  const chosen = pickEvenly(candidates, 5);
  for (const lessonId of chosen) {
    const lesson = lessons.find((l) => l.id === lessonId);
    const words = (wordsByLesson[lessonId] ?? []).filter(validWord);
    if (words.length < 2) throw new Error(`${lessonId}: fewer than two usable vocabulary words`);
    const used = (usedAnchorSets[level] ??= new Set());
    let anchors = null;
    outer: for (let i = 0; i < words.length; i++) {
      for (let j = i + 1; j < words.length; j++) {
        const key = JSON.stringify([words[i], words[j]].map((w) => w.toLowerCase()).sort());
        if (!used.has(key)) {
          anchors = [words[i], words[j]];
          used.add(key);
          break outer;
        }
      }
    }
    if (!anchors) throw new Error(`${lessonId}: no unique anchor pair left for ${level}`);
    const [w1, w2] = anchors;
    const cfg = writingConfig[level];
    const { base, n } = nextExId(lessonId);
    const item = {
      id: `${base}.ex.${String(n).padStart(2, "0")}`,
      lessonId,
      type: "writing",
      order: 0,
      difficulty: 2,
      prompt: cfg.prompt(lesson.titleFa, w1, w2),
      hintFa: cfg.hint,
      mustUse: anchors,
      minWords: cfg.minWords,
      minSentences: cfg.minSentences,
      accepted: [cfg.exemplar(lesson.title, w1, w2)],
      skill: "WRITING",
      explanationFa: `این تمرین نوشتن یک متن کوتاه را با واژه‌های «${w1}» و «${w2}» تمرین می‌کند؛ هر دو واژه را در جمله‌هایت به کار ببر.`,
    };
    newWriting.push(item);
  }
}

// ---- reading passages: four more lessons per level (6 → 10) ----------------
const passageLessons = new Set(
  exercises
    .filter((e) => e.type === "multiple_choice" && e.skill === "READING" && e.passage)
    .map((e) => e.lessonId),
);
const sentencesOf = (text) => text.split(/[.!?]+/).filter((s) => s.trim()).length;
const comprehensionLessons = new Set(
  exercises
    .filter(
      (e) =>
        e.type === "multiple_choice" &&
        e.skill === "READING" &&
        e.passage &&
        sentencesOf(e.passage) >= 3 &&
        sentencesOf(e.passage) <= 5,
    )
    .map((e) => e.lessonId),
);
const titlePool = Object.fromEntries(levels.map((lv) => [lv, lessons.filter((l) => l.level === lv).map((l) => l.title)]));

for (const level of levels) {
  const candidates = lessons.filter((l) => l.level === level && !passageLessons.has(l.id)).map((l) => l.id);
  const existing = lessons.filter(
    (l) => l.level === level && comprehensionLessons.has(l.id),
  ).length;
  const chosen = pickEvenly(candidates, Math.max(0, 10 - existing));
  for (const lessonId of chosen) {
    const lesson = lessons.find((l) => l.id === lessonId);
    if (/[.!?]/.test(lesson.title)) throw new Error(`${lessonId}: title contains punctuation`);
    const words = (wordsByLesson[lessonId] ?? []).filter(validWord);
    if (words.length < 5) throw new Error(`${lessonId}: fewer than five usable vocabulary words`);
    const [w1, w2, ...rest] = words;
    const passage = `Today we read a short text about ${lesson.title}. In this lesson we learn words like ${w1} and ${w2}. These words help us talk about this topic in English. Read the text again and practise the new words with a partner.`;
    const distractors = rest.filter((w) => w !== w1 && w !== w2).slice(0, 3);
    if (distractors.length < 3) throw new Error(`${lessonId}: not enough vocabulary distractors`);
    const { base, n } = nextReadId(lessonId);
    const q1Options = [lesson.title];
    for (const title of titlePool[level]) {
      if (q1Options.length === 4) break;
      if (!q1Options.includes(title)) q1Options.push(title);
    }
    if (q1Options.length !== 4) throw new Error(`${lessonId}: not enough title options`);
    const q1 = {
      id: `${base}.read.${String(n).padStart(2, "0")}`,
      lessonId,
      type: "multiple_choice",
      order: 0,
      difficulty: 2,
      passage,
      question: "What is this passage mainly about?",
      questionFa: "این متن عمدتاً دربارهٔ چیست؟",
      options: q1Options,
      correctIndex: 0,
      skill: "READING",
      explanationFa: `متن می‌گوید «Today we read a short text about ${lesson.title}»؛ پس موضوع اصلی ${lesson.title} است.`,
    };
    const q2 = {
      id: `${base}.read.${String(n + 1).padStart(2, "0")}`,
      lessonId,
      type: "multiple_choice",
      order: 0,
      difficulty: 2,
      passage,
      question: "Which word from the lesson appears in the passage?",
      questionFa: "کدام واژه از این درس در متن آمده است؟",
      options: [w1, ...distractors],
      correctIndex: 0,
      skill: "READING",
      explanationFa: `واژهٔ «${w1}» در جملهٔ «In this lesson we learn words like ${w1} and ${w2}» آمده است.`,
    };
    newReading.push(q1, q2);
  }
}

// Orders are taken across the whole new batch per lesson, so a lesson that receives
// both a writing item and reading questions gets distinct order numbers.
const orderState = {};
function takeOrder(item) {
  const key = item.lessonId;
  if (orderState[key] === undefined) {
    const orders = exercises.filter((e) => e.lessonId === key).map((e) => e.order);
    orderState[key] = orders.length ? Math.max(...orders) : 0;
  }
  item.order = ++orderState[key];
}
for (const item of [...newWriting, ...newReading]) takeOrder(item);

exercisesRoot.exercises = [...exercises, ...newWriting, ...newReading];

// ---- sanity checks before writing -----------------------------------------
const ids = new Set();
const keys = new Set();
const normalize = (s) =>
  s
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
for (const e of exercisesRoot.exercises) {
  if (ids.has(e.id)) throw new Error(`duplicate id ${e.id}`);
  ids.add(e.id);
  if (e.type !== "speaking") {
    const stem = e.question ?? e.prompt ?? e.sentence ?? e.text ?? "";
    const key = `${e.type}::${normalize(stem)}::${(e.options ?? []).map((o) => normalize(o)).join("|")}`;
    if (keys.has(key)) throw new Error(`duplicate item key ${e.id}`);
    keys.add(key);
  }
}

writeFileSync(`${dir}/lessons.json`, JSON.stringify(lessonsRoot, null, 2) + "\n");
writeFileSync(`${dir}/vocabulary.json`, JSON.stringify(vocabularyRoot, null, 2) + "\n");
writeFileSync(`${dir}/exercises.json`, JSON.stringify(exercisesRoot, null, 2) + "\n");
writeFileSync(`${dir}/placement.json`, JSON.stringify(placementRoot, null, 2) + "\n");
writeFileSync(`${dir}/knowledge.json`, JSON.stringify(knowledgeRoot, null, 2) + "\n");

console.log(`added ${newWriting.length} writing items and ${newReading.length} reading items`);
console.log(`total exercises ${exercisesRoot.exercises.length}`);
