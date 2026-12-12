// Rewrites the C2 listening items from dictation to comprehension.
// Run once: node scripts/archive/v89_c2_listening.mjs --write   (already applied; do not re-run)
// Rule (ContentValidator): with questionFa set, `accepted` must NOT contain the spoken line.
import fs from "node:fs";

const FILE = "app/src/main/assets/content/exercises.json";

/** id -> [questionFa, ...accepted] */
const DATA = {
    "c2.nuance.ex.06": ["ابهام در گفته‌هایش عمدی بود یا تصادفی؟", ["deliberate", "deliberately"]],
    "c2.rhetoric.ex.06": ["سخنرانی چه چیزی کم داشت؟ محتوا یا لحن؟", ["substance"]],
    "c2.science.ex.06": ["نتایج فرضیه را تأیید می‌کند یا رد؟", ["corroborate", "confirm", "confirms"]],
    "c2.literature.ex.06": ["رمان دربارهٔ ابهام چه چیزی است؟", ["memory"]],
    "c2.argumentation.ex.05": ["او با نکته موافقت کرد یا مخالفت؟", ["conceded", "agreed"]],
    "c2.collocation.ex.05": ["برای گویشور بومی چه چیزی طبیعی به نظر می‌رسد؟", ["collocation"]],
    "c2.irony.ex.05": ["طنز او فضا را راحت کرد یا سنگین؟", ["ease", "relaxed", "easy"]],
    "c2.sociolinguistics.ex.08": ["جمله‌های او کامل است یا نیمه‌کاره؟", ["half-finished", "unfinished", "half finished"]],
    "c2.discourse.ex.08": ["در آن مصاحبه چه کسی نوبت‌گیری را کنترل می‌کرد؟", ["host"]],
    "c2.philosophy.ex.08": ["هستی‌شناسی مقاله پرشیاست یا کم؟ یک کلمه.", ["minimal"]],
    "c2.speeches.ex.08": ["لحن گوینده یک خبر را به چه چیزی تبدیل کرد؟ هشدار یا شوخی؟", ["warning"]],
    "c2.advanced-persuasion.ex.08": ["نیمهٔ دوم سخنرانی بر چه چیزی تکیه داشت؟", ["logos"]],
    "c2.academic-writing.ex.08": ["تز باید قابل بحث باشد یا بدیهی؟", ["arguable"]],
    "c2.editing.ex.08": ["ویرایشِ نهایی چه چیزی را می‌گیرد؟ خطاهای باقی‌مانده یا همهٔ خطاها؟", ["errors"]],
    "c2.synthesis.ex.08": ["ترکیب به چه پرسشی پاسخ می‌دهد؟ پرسشی که منابع نپرسیده‌اند یا همان پرسش منابع؟", ["sources", "did not ask"]],
    "c2.argument-analysis.ex.08": ["مقدمه درست است یا نادرست؟", ["false"]],
    "c2.dialects.ex.08": ["مرز زبانی کجای رودخانه است؟ شمال یا جنوب؟", ["north"]],
    "c2.pragmatics.ex.08": ["معنای ضمنی پاسخ بله است یا خیر؟", ["no"]],
    "c2.culture-expressions.ex.08": ["ترجمهٔ کلمه‌به‌کلمهٔ ضرب‌المثل چه چیزی را از دست می‌دهد؟", ["force"]],
    "c2.allusions.ex.08": ["پاستیش با سبکی که تقلید می‌کند چه می‌کند؟ تحقیر یا چاپلوسی؟", ["flatters", "flatter"]],
    "c2.paraphrasing.ex.08": ["یک تحریف کوچک چه چیزی را عوض می‌کند؟", ["position"]],
    "c2.translation.ex.08": ["آوانویسی چه چیزی را نگه می‌دارد و چه چیزی را از دست می‌دهد؟ پاسخ یک کلمه: چه چیزی از دست می‌رود؟", ["sense", "meaning"]],
    "c2.diplomacy.ex.08": ["کدام سند بدون امضا می‌چرخد؟ یک کلمه.", ["non-paper", "nonpaper", "non paper"]],
    "c2.specialist-audiences.ex.08": ["خلاصه به جز متخصصان به چه کسانی کمک می‌کند؟", ["beginners"]],
    "c2.narrative.ex.08": ["پایان داستان به پرسش کدام فصل پاسخ می‌دهد؟", ["first"]],
    "c2.uncertainty.ex.08": ["برآورد مقاوم با تغییر یک فرض چه می‌کند؟ جابه‌جا می‌شود یا نه؟", ["does not move", "stays", "no"]],
    "c2.sensitive.ex.08": ["صداقت چه زمانی کمک می‌کند؟ پیش از شنیدن خانواده یا بعد از آن؟", ["after"]],
    "c2.policy.ex.08": ["اثر ناخواسته چه بود؟ صف کوتاه‌تر یا بلندتر؟", ["longer"]],
    "c2.legal.ex.08": ["خواهان بند را خواند؛ فهمید یا از دست داد؟", ["missed"]],
    "c2.audience.ex.08": ["لحن از بالا به پایین خواننده را در کدام خط از دست می‌دهد؟", ["first"]],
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
        fs.writeFileSync(path, body.replace(/"contentVersion": \d+/, '"contentVersion": 89'));
    }
}
console.log(`${write ? "rewrote" : "would rewrite"} ${changed} C2 listening items`);
