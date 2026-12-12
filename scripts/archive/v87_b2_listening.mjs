// Rewrites the B2 listening items from dictation to comprehension.
// Run once: node scripts/archive/v87_b2_listening.mjs --write   (already applied; do not re-run)
// Rule (ContentValidator): with questionFa set, `accepted` must NOT contain the spoken line.
import fs from "node:fs";

const FILE = "app/src/main/assets/content/exercises.json";

/** id -> [questionFa, ...accepted] */
const DATA = {
    "b2.technology.ex.06": ["چه چیزی در بیشتر صناعت‌ها استفاده می‌شود؟", ["intelligence", "ai", "artificial intelligence"]],
    "b2.environment.ex.06": ["بازیافت چه چیزی را کم می‌کند؟", ["waste"]],
    "b2.interview.ex.06": ["مدیر چند نفر بود؟ عدد را بنویس.", ["fifteen", "15"]],
    "b2.media.ex.06": ["این روزنامه از چه سالی منتشر می‌شود؟", ["1850"]],
    "b2.problems.ex.05": ["چه چیزی هنوز نرسیده است؟", ["item"]],
    "b2.research.ex.05": ["برای نتیجهٔ قطعی چه چیزی لازم است؟ یک کلمه.", ["data"]],
    "b2.negotiation.ex.08": ["با پایین‌آوردن قیمت چه چیزی به دست می‌آید؟", ["contract"]],
    "b2.projects.ex.08": ["گزارش برای چه کسی فرستاده شد؟", ["client"]],
    "b2.leadership.ex.08": ["آیا مطمئن است که او از تغییر خبر دارد؟ بله یا خیر.", ["no"]],
    "b2.entrepreneurship.ex.08": ["ایده را به چند سرمایه‌گذار ارائه کردند؟ عدد را بنویس.", ["three", "3"]],
    "b2.finance.ex.08": ["در کدام ماه باید می‌خریدند؟", ["march"]],
    "b2.economy.ex.08": ["کشور در چه وضعیتی قرار گرفت؟ یک کلمه.", ["recession"]],
    "b2.ai.ex.08": ["چه چیزی ممکن است دوباره تکرار شود؟", ["mistake"]],
    "b2.privacy.ex.08": ["چه چیزی بدون اجازه عوض شد؟", ["password"]],
    "b2.renewables.ex.08": ["با سرمایه‌گذاری در انرژی خورشیدی چه چیزی کم می‌شود؟", ["bills"]],
    "b2.education.ex.08": ["دانش‌آموزان در کلاس‌هایی که چه اجازه‌ای دارند بهتر یاد می‌گیرند؟", ["talk"]],
    "b2.mental-health.ex.08": ["آیا درمان نشانهٔ ضعف است؟ بله یا خیر.", ["no"]],
    "b2.media-literacy.ex.08": ["پیش از بازنشر یک ادعا چه کاری باید کرد؟", ["checked", "check"]],
    "b2.persuasion.ex.08": ["کدام مؤثرتر است، شعار یا نظر یک مشتری؟", ["testimonial"]],
    "b2.crisis.ex.08": ["چه چیزی آماده نشده بود؟", ["statement"]],
    "b2.reports.ex.08": ["خلاصه در چند صفحه جا می‌شود؟ عدد را بنویس.", ["one", "1"]],
    "b2.presentations.ex.08": ["اعتماد به نفس از چه چیزی می‌آید؟", ["rehearsal"]],
    "b2.debate.ex.08": ["استدلال او روی چند فرض ضعیف بنا شده است؟ عدد را بنویس.", ["one", "1"]],
    "b2.review.ex.08": ["آیا بینندگان دربارهٔ پایان فیلم هم‌عقیده‌اند؟ بله یا خیر.", ["no"]],
    "b2.idioms.ex.08": ["چه کاری باید بکند؟ عذرخواهی یا شکایت؟", ["apologise", "apologize"]],
    "b2.phrasal-verbs.ex.08": ["نظرسنجی در کدام ماه اجرا می‌شود؟", ["may"]],
    "b2.intercultural.ex.08": ["دربارهٔ چه کاری پرسید؟ دست‌دادن یا خداحافظی؟", ["hands", "handshake"]],
    "b2.workplace-conflict.ex.08": ["چه چیزی را رسماً ثبت کرد؟", ["grievance"]],
    "b2.strategy.ex.08": ["نتایج هر چند وقت اندازه‌گیری می‌شود؟", ["monthly"]],
    "b2.ethics.ex.08": ["گزارش چند سال محرمانه می‌ماند؟ عدد را بنویس.", ["five", "5"]],
    "b2.career-decisions.ex.08": ["مدت اطلاع چند ماه است؟ عدد را بنویس.", ["one", "1"]],
    "b2.viewpoints.ex.08": ["آیا خلاصهٔ یک‌طرفه کسی را قانع می‌کند؟ بله یا خیر.", ["no"]],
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
    const textMatch = /"text": ("(?:[^"\\]|\\.)*"),\n(\s*)"accepted": \[\n((?:\s*"[^"]*",?\n)+)\s*\]/.exec(window);
    if (!textMatch) { missing.push(`${id} (text+accepted not found)`); continue; }
    const [whole, spoken, indent] = textMatch;
    const newBlock =
        `"text": ${spoken},\n` +
        `${indent}"questionFa": ${escapes(question)},\n` +
        `${indent}"accepted": [\n` +
        accepted.map((a) => `${indent}  ${escapes(a)}`).join(",\n") +
        `\n${indent}]`;
    text = text.slice(0, at + textMatch.index) + newBlock + text.slice(at + textMatch.index + whole.length);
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
        fs.writeFileSync(path, body.replace(/"contentVersion": \d+/, '"contentVersion": 87'));
    }
}
console.log(`${write ? "rewrote" : "would rewrite"} ${changed} B2 listening items`);
