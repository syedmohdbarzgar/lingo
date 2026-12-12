// Rewrites the A2 listening items from dictation to comprehension.
// Run once: node scripts/archive/v85_a2_listening.mjs --write   (already applied; do not re-run)
// Rule (ContentValidator): with questionFa set, `accepted` must NOT contain the spoken line.
import fs from "node:fs";

const FILE = "app/src/main/assets/content/exercises.json";

/** id -> [questionFa, ...accepted] */
const DATA = {
    "a2.airport.ex.05": ["دربارهٔ چه چیزی می‌پرسد؟ یک کلمه.", ["gate"]],
    "a2.restaurant.ex.05": ["چه چیزی می‌خواهد ببیند؟", ["menu"]],
    "a2.directions.ex.06": ["کدام پیچ را باید بگیرد، دوم یا سوم؟", ["second"]],
    "a2.health.ex.06": ["قرص را بعد از کدام وعده بخورد؟", ["breakfast"]],
    "a2.hobbies.ex.05": ["عضو چه باشگاهی است؟", ["chess"]],
    "a2.city-life.ex.05": ["صبح‌ها چه چیزی سنگین است؟", ["traffic"]],
    "a2.past-simple.ex.07": ["آخر هفته کجا رفتند؟", ["coast"]],
    "a2.hotel-booking.ex.08": ["هر شب چند یورو است؟ عدد را بنویس.", ["sixty", "60"]],
    "a2.plane-ticket.ex.08": ["بلیت به کدام شهر است؟", ["rome"]],
    "a2.hotel-checkin.ex.08": ["تخلیهٔ اتاق ساعت چند است؟", ["eleven", "11"]],
    "a2.train-bus.ex.08": ["اتوبوس هر چند ساعت حرکت می‌کند؟ عدد را بنویس.", ["two", "2"]],
    "a2.travel-info.ex.08": ["دربارهٔ چه چیزی اطلاعات می‌خواهد؟", ["museum"]],
    "a2.holiday-plans.ex.08": ["هتل کجا است؟", ["beach"]],
    "a2.buying-clothes.ex.08": ["شلوار تنگ است یا گشاد؟", ["tight"]],
    "a2.returns.ex.08": ["رسید کدام کالا را می‌خواهد؟", ["jacket"]],
    "a2.payments.ex.08": ["مبلغ کل چند دلار است؟ عدد را بنویس.", ["twelve", "12"]],
    "a2.symptoms.ex.08": ["چه علامتی دارد؟ یک کلمه.", ["cough"]],
    "a2.pharmacy.ex.08": ["چند قرص باید بخورد؟ عدد را بنویس.", ["two", "2"]],
    "a2.childhood.ex.08": ["محله آرام بود یا شلوغ؟", ["quiet"]],
    "a2.celebrations.ex.08": ["چند مهمان در عروسی بود؟ عدد را بنویس.", ["thirty", "30"]],
    "a2.invitations.ex.08": ["کدام روز نمی‌تواند بیاید؟", ["friday"]],
    "a2.phone.ex.08": ["چرا پیام گذاشت؟ خط مشغول بود یا قطع بود؟", ["busy"]],
    "a2.emails.ex.08": ["چه چیزی به ایمیل پیوست شده است؟", ["document"]],
    "a2.renting.ex.08": ["اجاره شامل آب و چه چیز دیگری است؟", ["electricity"]],
    "a2.house-problems.ex.08": ["نشتی کجا است؟ زیر سینک یا در حمام؟", ["sink"]],
    "a2.future-plans.ex.08": ["ماه آینده چه کاری را شروع می‌کند؟ یک کلمه.", ["course"]],
    "a2.comparing.ex.08": ["کدام صندلی‌ها راحت‌ترند، جدید یا قدیمی؟", ["new"]],
    "a2.opinions.ex.08": ["صبح‌ها چه چیزی را ترجیح می‌دهد؟", ["tea"]],
    "a2.asking-help.ex.08": ["چه چیزی را باید باز کند؟", ["window"]],
    "a2.sports.ex.08": ["مسابقه چه روزی است؟", ["saturday"]],
    "a2.work.ex.08": ["جلسه ساعت چند شروع می‌شود؟ عدد را بنویس.", ["nine", "9"]],
    "a2.everyday-problems.ex.08": ["دربارهٔ چه چیزی شکایت دارد؟ یک کلمه.", ["noise"]],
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
        fs.writeFileSync(path, body.replace(/"contentVersion": \d+/, '"contentVersion": 85'));
    }
}
console.log(`${write ? "rewrote" : "would rewrite"} ${changed} A2 listening items`);
