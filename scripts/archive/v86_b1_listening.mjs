// Rewrites the B1 listening items from dictation to comprehension.
// Run once: node scripts/archive/v86_b1_listening.mjs --write   (already applied; do not re-run)
// Rule (ContentValidator): with questionFa set, `accepted` must NOT contain the spoken line.
import fs from "node:fs";

const FILE = "app/src/main/assets/content/exercises.json";

/** id -> [questionFa, ...accepted] */
const DATA = {
    "b1.work.ex.06": ["چند سال در این زمینه کار کرده است؟ عدد را بنویس.", ["ten", "10"]],
    "b1.news.ex.06": ["چه چیزی سال آینده افتتاح می‌شود؟", ["airport"]],
    "b1.plans.ex.06": ["ماه آینده چه کاری می‌کنند؟ یک کلمه.", ["move"]],
    "b1.experiences.ex.06": ["وقتی برق رفت چه کار می‌کردند؟ یک کلمه.", ["tv", "television"]],
    "b1.money.ex.05": ["بزرگ‌ترین هزینهٔ ماهانه چیست؟", ["rent"]],
    "b1.health-lifestyle.ex.05": ["بزرگسالان چند ساعت خواب نیاز دارند؟ عدد را بنویس.", ["eight", "8"]],
    "b1.personal-background.ex.08": ["زمینهٔ کاری یا تحصیلی او چیست؟ یک کلمه.", ["engineering"]],
    "b1.job-hunting.ex.08": ["برای کدام بخش درخواست داد؟", ["marketing"]],
    "b1.university.ex.08": ["سخنرانی ساعت چند شروع می‌شود؟", ["nine", "9"]],
    "b1.new-skills.ex.08": ["تمرین چه مهارتی را بهتر می‌کند؟", ["speaking"]],
    "b1.travel-problems.ex.08": ["چه چیزی نرسید؟", ["luggage"]],
    "b1.cultural-differences.ex.08": ["چه چیزی یک سلامِ رایج است؟", ["handshake"]],
    "b1.friendship.ex.08": ["دوستی‌شان کجا شروع شد؟", ["school"]],
    "b1.emotions.ex.08": ["بیان چه چیزی خوب است؟", ["feelings"]],
    "b1.conflicts.ex.08": ["بعد از چه مدت به توافق رسیدند؟", ["hour"]],
    "b1.agreeing.ex.08": ["آیا با نظر او موافق است؟ بله یا خیر.", ["no"]],
    "b1.storytelling.ex.08": ["شخصیت اصلی چه چیزی یاد می‌گیرد؟", ["lesson"]],
    "b1.technology.ex.08": ["چه چیزی تقریباً خالی است؟", ["battery"]],
    "b1.social-media.ex.08": ["چه چیزی را از سال پیش استفاده می‌کند؟", ["app"]],
    "b1.environment.ex.08": ["چه چیزی را می‌توان بازیافت کرد؟", ["plastic"]],
    "b1.eating-habits.ex.08": ["قبلاً هر روز چه چیزی می‌خورد؟ یک کلمه.", ["snacks"]],
    "b1.time-management.ex.08": ["بزرگ‌ترین عامل حواس‌پرتی چیست؟", ["phone"]],
    "b1.banking.ex.08": ["انتقال پول چه زمانی انجام شد؟", ["morning"]],
    "b1.complaints.ex.08": ["جعبه سالم بود یا آسیب دیده؟", ["damaged"]],
    "b1.formal-emails.ex.08": ["چه چیزی را باید تأیید کند؟", ["date"]],
    "b1.presentation.ex.08": ["دربارهٔ چند نکته صحبت می‌کند؟ عدد را بنویس.", ["three", "3"]],
    "b1.meetings.ex.08": ["با چه چیزی شروع کنند؟", ["agenda"]],
    "b1.charts.ex.08": ["بالاترین نقطه در کدام ماه است؟", ["june"]],
    "b1.goals.ex.08": ["اگر پول کافی پس‌انداز کند چه کاری می‌کند؟", ["travel"]],
    "b1.social-issues.ex.08": ["مشکل جدی این منطقه چیست؟", ["poverty"]],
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
        fs.writeFileSync(path, body.replace(/"contentVersion": \d+/, '"contentVersion": 86'));
    }
}
console.log(`${write ? "rewrote" : "would rewrite"} ${changed} B1 listening items`);
