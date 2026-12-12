// Rewrites the A1 listening items from dictation to comprehension.
// Run once: node scripts/archive/v84_a1_listening.mjs --write   (already applied; do not re-run)
// Rule (ContentValidator): with questionFa set, `accepted` must NOT contain the spoken line.
import fs from "node:fs";

const FILE = "app/src/main/assets/content/exercises.json";

/** id -> [questionFa, ...accepted] */
const DATA = {
    "a1.daily-routine.ex.05": ["چه چیزی تماشا می‌کنند؟ یک کلمهٔ انگلیسی بنویس.", ["tv", "television"]],
    "a1.family.ex.05": ["پدر گوینده کجا کار می‌کند؟ یک کلمه بنویس.", ["bank"]],
    "a1.shopping.ex.06": ["فروشگاه تا ساعت چند باز است؟ ساعت را با عدد بنویس.", ["nine", "9"]],
    "a1.introductions.ex.05": ["گوینده اهل کجاست؟ نام کشور را به انگلیسی بنویس.", ["iran"]],
    "a1.weather.ex.05": ["هوا بارانی است و چه چیزی شدید است؟", ["wind"]],
    "a1.daily-routine.ex.08": ["ساعت چند بیدار می‌شود؟ ساعت را بنویس.", ["seven", "7"]],
    "a1.family.ex.08": ["خواهر با چه کسی زندگی می‌کند؟", ["father"]],
    "a1.shopping.ex.08": ["پیراهن دوم گران است یا ارزان؟", ["expensive"]],
    "a1.introductions.ex.07": ["نام گوینده چیست؟", ["amir"]],
    "a1.weather.ex.07": ["امروز صبح هوا بارانی و … است؟ یک کلمه.", ["cold"]],
    "a1.articles.ex.07": ["هتل کنار چه چیزی است؟", ["bank"]],
    "a1.plurals.ex.07": ["چند بچه در پارک است؟ عدد را بنویس.", ["three", "3"]],
    "a1.pronouns.ex.07": ["آن‌ها را کجا دیدند؟", ["station"]],
    "a1.can.ex.07": ["پدر چه کاری را خوب انجام می‌دهد؟", ["cook", "cooking"]],
    "a1.imperatives.ex.07": ["باید بنشیند و چه کاری کند؟", ["listen"]],
    "a1.question-words.ex.07": ["این پرسش دربارهٔ چه چیزی از قطار است؟ یک کلمه.", ["time"]],
    "a1.alphabet.ex.06": ["الفبای انگلیسی چند حرف دارد؟ عدد را بنویس.", ["twenty-six", "twenty six", "26"]],
    "a1.spelling.ex.05": ["چه چیزی را باید هجی کند؟", ["surname", "name"]],
    "a1.numbers.ex.08": ["چند دانش‌آموز در کلاس است؟ عدد را بنویس.", ["twenty", "20"]],
    "a1.countries.ex.08": ["ملیت گوینده چیست؟", ["iranian"]],
    "a1.age-birthday.ex.08": ["خواهر چند ساله است؟ عدد را بنویس.", ["twelve", "12"]],
    "a1.days-months.ex.08": ["آخر هفته چه کار می‌کند؟", ["rest", "rests"]],
    "a1.time.ex.08": ["اتوبوس دیر است یا زود؟", ["late"]],
    "a1.colors.ex.08": ["رنگ کیف جدید چیست؟", ["black"]],
    "a1.classroom.ex.08": ["نام را کجا بنویسد؟", ["board"]],
    "a1.jobs.ex.08": ["پرستار به چه کسی کمک می‌کند؟", ["doctor"]],
    "a1.belongings.ex.08": ["کلید کدام در را باز می‌کند؟ یک کلمه.", ["front"]],
    "a1.home-rooms.ex.08": ["باغ بزرگ است یا کوچک؟", ["small"]],
    "a1.house-objects.ex.08": ["چه چیزی را ببندد؟", ["door"]],
    "a1.food-drinks.ex.08": ["پسر چه چیزی می‌نوشد؟", ["milk"]],
    "a1.fruits-vegetables.ex.08": ["چه چیزی در سالاد می‌ریزند؟", ["tomatoes", "tomato"]],
    "a1.clothes.ex.08": ["پیراهن چه رنگی است؟", ["white"]],
    "a1.body.ex.08": ["کدام عضو درد می‌کند؟", ["foot"]],
    "a1.animals.ex.08": ["گربه کجاست؟", ["chair"]],
    "a1.hobbies.ex.08": ["چه چیزی تماشا می‌کنند؟", ["film", "movie"]],
    "a1.places-town.ex.08": ["بچه‌ها کجا بازی می‌کنند؟", ["park"]],
    "a1.directions.ex.08": ["ایستگاه نزدیک است یا دور؟", ["far"]],
    "a1.transport.ex.08": ["ایستگاه قطار بزرگ است یا کوچک؟", ["big"]],
    "a1.cafe-restaurant.ex.08": ["این جمله در رستوران چه می‌خواهد؟ سفارش یا صورت‌حساب؟", ["order"]],
    "a1.describing-people.ex.08": ["پدربزرگ پیر است یا جوان؟", ["old"]],
    "a1.where-i-live.ex.08": ["شهر صبح‌ها چه حالی دارد؟", ["busy"]],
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
    const [whole, spoken, indent, oldAnswers] = textMatch;
    const newBlock =
        `"text": ${spoken},\n` +
        `${indent}"questionFa": ${escapes(question)},\n` +
        `${indent}"accepted": [\n` +
        accepted.map((a) => `${indent}  ${escapes(a)}`).join(",\n") +
        `\n${indent}]`;
    text = text.slice(0, at + textMatch.index) + newBlock + text.slice(at + textMatch.index + whole.length);
    changed++;
    void oldAnswers;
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
        fs.writeFileSync(path, body.replace(/"contentVersion": \d+/, '"contentVersion": 84'));
    }
}
console.log(`${write ? "rewrote" : "would rewrite"} ${changed} A1 listening items`);
