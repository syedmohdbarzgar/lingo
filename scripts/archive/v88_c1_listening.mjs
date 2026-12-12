// Rewrites the C1 listening items from dictation to comprehension.
// Run once: node scripts/archive/v88_c1_listening.mjs --write   (already applied; do not re-run)
// Rule (ContentValidator): with questionFa set, `accepted` must NOT contain the spoken line.
import fs from "node:fs";

const FILE = "app/src/main/assets/content/exercises.json";

/** id -> [questionFa, ...accepted] */
const DATA = {
    "c1.academic.ex.06": ["آیا دربارهٔ یافته‌ها توافق هست؟ بله یا خیر.", ["no"]],
    "c1.persuasion.ex.06": ["آیا هزینه را می‌دانستند؟ بله یا خیر.", ["no"]],
    "c1.culture.ex.06": ["فیلم بهتر از انتظارش بود یا بدتر؟", ["worse"]],
    "c1.phrasal-idioms.ex.06": ["در نهایت چه شد؟ یک کلمه.", ["writer"]],
    "c1.inference.ex.05": ["خطر جدی صریح گفته شده یا فقط اشاره شده؟", ["implied", "implies", "implied not stated"]],
    "c1.register.ex.05": ["چه چیزی می‌خواهد؟ پاسخ رسمی یا تماس تلفنی؟", ["reply", "response"]],
    "c1.cohesion.ex.05": ["آیا مدرک قانع‌کننده است؟ بله یا خیر.", ["no"]],
    "c1.executive.ex.08": ["اختیار روشن بود یا مبهم؟", ["clear"]],
    "c1.negotiation.ex.08": ["آیا در مارس توافق کردند؟ بله یا خیر.", ["no"]],
    "c1.policy.ex.08": ["وزارت با اتحادیه‌ها مشورت کرد؟ بله یا خیر.", ["no"]],
    "c1.international.ex.08": ["سیگنال‌ها درست فهمیده شد یا بد فهمیده شد؟", ["misread"]],
    "c1.economy.ex.08": ["آیا بانک به‌موقع عمل کرد؟ بله یا خیر.", ["no"]],
    "c1.tech-ethics.ex.08": ["داده‌ها بعد از چند روز پاک می‌شوند؟ عدد را بنویس.", ["ninety", "90"]],
    "c1.philosophy.ex.08": ["آیا نتیجه هم فرو می‌ریزد؟ بله یا خیر.", ["yes"]],
    "c1.cognitive-bias.ex.08": ["روی کدام عدد لنگر انداختند، اولی یا آخری؟", ["first"]],
    "c1.statistics.ex.08": ["اثر بزرگ است یا کوچک؟", ["small"]],
    "c1.media-analysis.ex.08": ["گزارش چه چیزی را حذف کرده بود؟", ["figure"]],
    "c1.org-change.ex.08": ["در پایان چند تیم ماند؟ عدد را بنویس.", ["one", "1"]],
    "c1.risk.ex.08": ["اگر تأمین‌کننده شکست بخورد چند هفته از دست می‌رود؟ عدد را بنویس.", ["two", "2"]],
    "c1.research-reports.ex.08": ["نظرسنجی در کدام ماه انجام شد؟", ["june"]],
    "c1.research-method.ex.08": ["چه متغیری کنترل نشد؟ سن یا درآمد؟", ["age"]],
    "c1.data-interpretation.ex.08": ["افت از چه سالی شدیدتر نبوده است؟", ["2019"]],
    "c1.org-culture.ex.08": ["حالا کجا تصمیم می‌گیرند؟", ["chat"]],
    "c1.research-ethics.ex.08": ["به شرکت‌کنندگان چه چیزی باید گفته شود؟", ["purpose"]],
    "c1.diversity-inclusion.ex.08": ["تیم‌هایی که به همه گوش می‌دهند چه تصمیمی می‌گیرند؟", ["better"]],
    "c1.business-sustainability.ex.08": ["در مدل چرخشی چه چیزی در استفاده می‌ماند؟", ["materials"]],
    "c1.semantic-nuance.ex.08": ["کدام کلمه نرم‌تر است، دومی یا اولی؟", ["second"]],
    "c1.argumentation.ex.08": ["آیا یک مطالعه برای پاسخ کافی است؟ بله یا خیر.", ["no"]],
    "c1.proposals.ex.08": ["اگر بودجه عوض شود چه چیزی بازنگری می‌شود؟", ["timeline"]],
    "c1.stakeholders.ex.08": ["هیئت دربارهٔ شروع چه چیزی پرسید؟ یک کلمه.", ["pilot"]],
    "c1.specialist-presentations.ex.08": ["تصویر جای چند جدول را گرفت؟ عدد را بنویس.", ["three", "3"]],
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
        fs.writeFileSync(path, body.replace(/"contentVersion": \d+/, '"contentVersion": 88'));
    }
}
console.log(`${write ? "rewrote" : "would rewrite"} ${changed} C1 listening items`);
