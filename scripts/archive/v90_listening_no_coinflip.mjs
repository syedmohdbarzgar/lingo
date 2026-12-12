// Replaces the 14 yes/no listening answers with a short answer that guessing cannot reach.
// Run once: node scripts/archive/v90_listening_no_coinflip.mjs --write   (already applied; do not re-run)
// Rule: a yes/no item is a coin flip (50% by guessing) and proves nothing, so the question
// now asks for the fact behind the answer instead of for agreement.
import fs from "node:fs";

const FILE = "app/src/main/assets/content/exercises.json";

/** id -> [questionFa, ...accepted] */
const DATA = {
    "c1.academic.ex.06": ["یافته‌ها قطعی‌اند یا محل بحث؟", ["debated", "disputed", "debatable"]],
    "c1.persuasion.ex.06": ["چرا جور دیگری انتخاب نکردند؟ چه چیزی را نمی‌دانستند؟", ["cost", "price"]],
    "c1.cohesion.ex.05": ["مدرک به نتیجه رسیده یا هنوز نارس است؟", ["inconclusive", "not conclusive", "unclear"]],
    "b1.agreeing.ex.08": ["نظر طرف مقابل را چگونه می‌بیند؟ محترم یا بی‌ارزش؟", ["respect", "respectful", "respects"]],
    "b2.leadership.ex.08": ["چقدر مطمئن است که او خبر دارد؟", ["unsure", "uncertain", "not sure"]],
    "b2.mental-health.ex.08": ["درمان نشانهٔ ضعف است یا نشانهٔ چیز دیگری؟ یک کلمه.", ["strength", "courage"]],
    "b2.review.ex.08": ["پایان، بینندگان را به چند دسته تقسیم می‌کند؟ عدد را بنویس.", ["two", "2"]],
    "c1.negotiation.ex.08": ["الان موقعیت‌شان قوی‌تر از آنچه می‌توانست باشد است یا ضعیف‌تر؟", ["weaker"]],
    "c1.policy.ex.08": ["وزارت با چه کسی مشورت نکرد؟", ["unions"]],
    "c1.economy.ex.08": ["تورم الان پایین است یا بالا؟", ["higher", "high"]],
    "c1.philosophy.ex.08": ["چند چیز فرو می‌ریزد، فقط مقدمه یا یکی دیگر هم؟ عدد را بنویس.", ["two", "2", "both"]],
    "c1.argumentation.ex.08": ["برای پاسخ به چند مطالعه نیاز است؟ یکی یا بیشتر؟", ["more", "several", "many"]],
    "b2.viewpoints.ex.08": ["خلاصه برای قانع‌کردن باید چند طرف را نشان دهد؟", ["both", "two"]],
    "c2.pragmatics.ex.08": ["پاسخ صریح گفته شده یا ضمنی؟", ["implicit", "implied", "implicature"]],
};

const write = process.argv.includes("--write");
let text = fs.readFileSync(FILE, "utf8");
const escapes = (s) => JSON.stringify(s);
let changed = 0;
const missing = [];

for (const [id, [question, accepted]] of Object.entries(DATA)) {
    const at = text.indexOf(`"id": "${id}"`);
    if (at < 0) { missing.push(`${id} (id not found)`); continue; }
    const window = text.slice(at, at + 1600);
    const match = /"questionFa": ("(?:[^"\\]|\\.)*"),\n(\s*)"accepted": \[\n((?:\s*"[^"]*",?\n)+)\s*\]/.exec(window);
    if (!match) { missing.push(`${id} (questionFa+accepted not found)`); continue; }
    const [whole, , indent] = match;
    const newBlock =
        `"questionFa": ${escapes(question)},\n` +
        `${indent}"accepted": [\n` +
        accepted.map((a) => `${indent}  ${escapes(a)}`).join(",\n") +
        `\n${indent}]`;
    text = text.slice(0, at + match.index) + newBlock + text.slice(at + match.index + whole.length);
    changed++;
}

if (missing.length) {
    console.error("NOT REWRITTEN:\n" + missing.join("\n"));
    process.exit(1);
}
if (write) {
    fs.writeFileSync(FILE, text);
    // Keep the five files in step (AGENTS.md §5).
    for (const name of ["exercises", "knowledge", "lessons", "placement", "vocabulary"]) {
        const path = `app/src/main/assets/content/${name}.json`;
        const body = fs.readFileSync(path, "utf8");
        fs.writeFileSync(path, body.replace(/"contentVersion": \d+/, '"contentVersion": 90'));
    }
}
console.log(`${write ? "rewrote" : "would rewrite"} ${changed} yes/no listening items`);
