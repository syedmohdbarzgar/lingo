// v119: adds a short check question right after every lesson's grammar rule.
// The section lives inside grammarTipFa (no schema change):
//   ## پرسش کوتاه
//   questionFa: ...
//   option: ...
//   answer: 2            (1-based)
//   explanationFa 1: ... (one explanation per option, keyed 1-based)
// For lessons that already ship a GRAMMAR multiple-choice item, its stem,
// options and authored explanation are reused. The remaining lessons get an
// authored check built from the same rule.
import fs from 'node:fs';

const ROOT = 'app/src/main/assets/content';
const VERSION = 119;
const lessonsPath = `${ROOT}/lessons.json`;
const lessonsJson = JSON.parse(fs.readFileSync(lessonsPath, 'utf8'));
const exercises = JSON.parse(fs.readFileSync(`${ROOT}/exercises.json`, 'utf8')).exercises;

const MANUAL = {
  'a1.spelling.lesson-01': {
    q: 'کدام پرسش برای پرسیدن املای نام درست است؟',
    o: ['How do you spell your name?', 'How you spell your name?', 'What do you spell your name?', 'How does you spell your name?'],
    reason: 'پرسش ثابت How do you spell …? است؛ بعد از do فعل لخت می‌آید.',
  },
  'a1.numbers.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The class has twenty students.', 'The class has twenty student.', 'The class have twenty students.', 'The class has twentieth students.'],
    reason: 'عدد پیش از اسم جمع می‌آید و با فاعل مفرد فعل has می‌گیرد: twenty students.',
  },
  'c1.register.lesson-01': {
    q: 'کدام جمله برای نوشتار رسمی مناسب‌تر است؟',
    o: ['Our decision was to postpone the meeting.', 'We decided to postpone the meeting.', 'We wanna postpone the meeting.', 'We thought it is better to postpone the meeting.'],
    reason: 'در نوشتار رسمی فعل را اسم می‌کنیم: We decided → Our decision was…',
  },
  'c2.argumentation.lesson-01': {
    q: 'کدام جمله ترتیب درست استدلال را دارد؟',
    o: ['Granted that the plan has flaws, it is still better than the alternative.', 'The plan has flaws, so it is better than the alternative.', 'The plan is better, although it has flaws, but we accept it.', 'Although the plan has flaws, but it is still better than the alternative.'],
    reason: 'استدلال قوی اول امتیاز طرف مقابل را می‌پذیرد و بعد پاسخ می‌دهد؛ Although با but نمی‌آید.',
  },
  'c2.irony.lesson-01': {
    q: 'کدام جمله از litotes استفاده می‌کند؟',
    o: ['Not bad for a first attempt!', 'Not common for a first attempt!', 'Very bad for a first attempt!', 'Bad is not for a first attempt!'],
    reason: 'litotes نفی ضد برای تأکید است: not bad یعنی نسبتاً خوب، نه بد.',
  },
  'a1.countries.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I am from Iran.', 'I am from Iranian.', 'I am from english.', 'I am from country.'],
    reason: 'بعد از from نام کشور می‌آید و نام کشور و زبان با حرف بزرگ نوشته می‌شود: I am from Iran.',
  },
  'a1.age-birthday.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I am twenty years old.', 'I have twenty years.', 'I am twenty years.', 'I born in Tehran.'],
    reason: 'سن با am/is/are + عدد + years old گفته می‌شود و born با گذشتهٔ be می‌آید: I was born.',
  },
  'a1.days-months.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I play football on Friday.', 'I play football in Monday.', 'I play football at Friday.', 'I play football on friday.'],
    reason: 'برای روزهای هفته on می‌آید و نام روز با حرف بزرگ نوشته می‌شود: on Friday.',
  },
  'a1.time.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ["The class starts at nine o'clock.", "The class starts in nine o'clock.", "The class starts on nine o'clock.", "The class starts at seven hours."],
    reason: "برای ساعت دقیق at + ساعت می‌آید: at nine o'clock.",
  },
  'a1.colors.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['She has a red coat.', 'She has a coat red.', 'She has a shirt blue.', 'She has two reds bags.'],
    reason: 'رنگ صفت است و پیش از اسم می‌آید و جمع بسته نمی‌شود: a red coat.',
  },
  'a1.classroom.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['This is my English book.', 'This are my English book.', 'These is my English book.', 'This is my English books.'],
    reason: 'برای یک چیز مفرد نزدیک this با is می‌آید: This is my book.',
  },
  'a1.jobs.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['My grandfather is a farmer.', 'My grandfather is farmer.', 'My grandfather is a farmer who have ten cows.', 'My grandfather is Farmer.'],
    reason: 'شغل با a یا an و حرف کوچک می‌آید: My grandfather is a farmer.',
  },
  'a1.belongings.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['My key is in my bag.', 'My key are in my bag.', 'My keys is in my bag.', 'My key in my bag is.'],
    reason: 'برای مالکیت my و برای مکان in می‌آید: My key is in my bag.',
  },
  'a1.home-rooms.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Our flat has two bedrooms.', 'Our flat has two bedroom.', 'Our flat have two bedrooms.', 'Our flat has a two bedrooms.'],
    reason: 'بعد از two اسم جمع می‌آید و فاعل مفرد has می‌گیرد: two bedrooms.',
  },
  'a1.house-objects.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Please open the window.', 'Please open window.', 'Please opens the window.', 'Please to open the window.'],
    reason: 'برای امر مؤدبانه please + فعل ساده می‌آید: Please open the window.',
  },
  'a1.food-drinks.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I eat an egg for breakfast.', 'I eat a egg for breakfast.', 'I eat an bread for breakfast.', 'I want breads for breakfast.'],
    reason: 'پیش از egg چون با صدای صدادار شروع می‌شود an می‌آید و bread غیرقابل‌شمارش است.',
  },
  'a1.fruits-vegetables.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I eat an apple every day.', 'I eat a apple every day.', 'I eat two tomato every day.', 'I eat a oranges every day.'],
    reason: 'پیش از apple و orange و onion با صدای صدادار حرف تعریف an می‌آید.',
  },
  'a1.clothes.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['These trousers are too long.', 'This trousers are too long.', 'These trousers is too long.', 'These trouser are too long.'],
    reason: 'trousers جمع است و با these و are می‌آید: These trousers are too long.',
  },
  'a1.body.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Wash your hands before dinner.', 'Wash your hands before dinner are.', 'Wash your hands before dinner is.', 'To wash your hands before dinner.'],
    reason: 'برای امر فعل ساده می‌آید و دست‌ها جمع است: Wash your hands before dinner.',
  },
  'a1.animals.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The cat is on the chair.', 'The cat are on the chair.', 'The cat is in the chair.', 'Two foots are on the chair.'],
    reason: 'برای «روی» on می‌آید و فاعل مفرد با is: The cat is on the chair.',
  },
  'a1.hobbies.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I listen to music every day.', 'I listen music every day.', 'I like read every day.', 'I listen to music the every day.'],
    reason: 'listen به to نیاز دارد و با music حرف تعریف نمی‌آید: listen to music.',
  },
  'a1.places-town.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The doctor works in a hospital.', 'The doctor work in a hospital.', 'The doctor works in hospital a.', 'The doctor is work in a hospital.'],
    reason: 'فاعل مفرد فعل s می‌گیرد و مکان با in a hospital می‌آید.',
  },
  'a1.directions.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The bank is on the left.', 'The bank is in the left.', 'The bank is at the left.', 'The bank on the left is.'],
    reason: 'برای گفتن سمت از on the left استفاده می‌کنیم.',
  },
  'a1.transport.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I go to work by bus.', 'I go to work by the bus.', 'I go to work on bus.', 'I go to work by a bus.'],
    reason: 'برای وسیلهٔ سفر by + وسیله بدون حرف تعریف می‌آید: by bus.',
  },
  'a1.cafe-restaurant.lesson-01': {
    q: 'کدام درخواست درست است؟',
    o: ['Can I see the menu, please?', 'Can I to see the menu, please?', 'Can I seeing the menu, please?', 'Can I see menu, please?'],
    reason: 'درخواست مؤدبانه با Can I + فعل ساده + please ساخته می‌شود: Can I see the menu?',
  },
  'a1.describing-people.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['My sister is very tall.', 'My sister is tall very.', 'My sister very tall is.', 'My sister is very highs.'],
    reason: 'صفت پس از is می‌آید و very پیش از صفت: is very tall.',
  },
  'a1.where-i-live.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I live in a big city.', 'I live in a city big.', 'I live on a big city.', 'I live in big a city.'],
    reason: 'برای محل زندگی live in می‌آید و صفت پیش از اسم قرار می‌گیرد: in a big city.',
  },
  'a2.hotel-booking.lesson-01': {
    q: 'کدام پرسش درست است؟',
    o: ['Could I book a room for tonight, please?', 'Could I to book a room for tonight, please?', 'Can you to book a room for tonight, please?', 'Could I booking a room for tonight, please?'],
    reason: 'درخواست مؤدبانه با Could I یا May I + فعل ساده ساخته می‌شود.',
  },
  'a2.plane-ticket.lesson-01': {
    q: 'کدام پرسش درست است؟',
    o: ['Could I have a window seat, please?', 'Could I to have a window seat, please?', 'Could I having a window seat, please?', 'Could I has a window seat, please?'],
    reason: 'بعد از Could I فعل ساده می‌آید: Could I have…?',
  },
  'a2.hotel-checkin.lesson-01': {
    q: 'کدام پرسش درست است؟',
    o: ['Could I have a room on a quiet floor, please?', 'Could I to have a room on a quiet floor, please?', 'Could I having a room on a quiet floor, please?', 'Could I has a room on a quiet floor, please?'],
    reason: 'بعد از Could I فعل ساده می‌آید: Could I have a room…?',
  },
  'a2.train-bus.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The train leaves at 7:15 from platform three.', 'The train leave at 7:15 from platform three.', 'The train leaves at 7:15 from three platform.', 'The train is leave at 7:15 from platform three.'],
    reason: 'فعل سوم‌شخص مفرد s می‌گیرد: The train leaves؛ عدد پیش از اسم می‌آید: platform three.',
  },
  'a2.travel-info.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The journey takes about four hours.', 'The journey take about four hours.', 'The journey takes about four hour.', 'The journey is take about four hours.'],
    reason: 'فاعل مفرد فعل s می‌گیرد و بعد از four اسم جمع hours می‌آید.',
  },
  'a2.holiday-plans.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I will buy a souvenir for my sister.', 'I will to buy a souvenir for my sister.', 'I will buying a souvenir for my sister.', 'I will buys a souvenir for my sister.'],
    reason: 'بعد از will فعل ساده می‌آید: will buy.',
  },
  'a2.buying-clothes.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['This jacket is too big for me.', 'This jacket is too big to me.', 'This jacket too big for me is.', 'This jacket is to big for me.'],
    reason: 'too پیش از صفت و for me برای «برای من» می‌آید: too big for me.',
  },
  'a2.returns.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ["I'd like to return these shoes.", "I'd like to returning these shoes.", "I'd like return these shoes.", "I like to returns these shoes."],
    reason: "بعد از I'd like to فعل ساده می‌آید: to return.",
  },
  'a2.payments.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Can I pay by card?', 'Can I pay by a card?', 'Can I pay on card?', 'Can I paying by card?'],
    reason: 'ساختار ثابت by card است و with a card هم درست است؛ پس از by حرف تعریف نمی‌آید.',
  },
  'a2.symptoms.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I have a bad headache.', 'I has a bad headache.', 'I am a bad headache.', 'I have a bad headaches.'],
    reason: 'ساختار have (got) a headache است و فاعل I فعل have می‌گیرد.',
  },
  'a2.pharmacy.lesson-01': {
    q: 'کدام پرسش درست است؟',
    o: ['How often should I take this?', 'How often should I to take this?', 'How much often should I take this?', 'How often I should take this?'],
    reason: 'قید پرسش How often پیش از فعل کمکی should می‌آید: How often should I take this?',
  },
  'a2.childhood.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['We played football every day when I was young.', 'We play football every day when I was young.', 'We were play football every day when I was young.', 'We played football every day when I am young.'],
    reason: 'برای عادت گذشته از گذشتهٔ ساده استفاده می‌کنیم: played … when I was young.',
  },
  'a2.celebrations.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['We had a big party last year.', 'We have a big party last year.', 'We holded a big party last year.', 'We were hold a big party last year.'],
    reason: 'گذشتهٔ have می‌شود had و hold می‌شود held؛ با last year گذشته می‌آید.',
  },
  'a2.invitations.lesson-01': {
    q: 'کدام دعوت درست است؟',
    o: ['Would you like to come to dinner?', 'Would you liking to come to dinner?', 'Would you like come to dinner?', 'Would you like to coming to dinner?'],
    reason: 'الگوی دعوت Would you like to + فعل ساده است: Would you like to come…?',
  },
  'a2.phone.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Can I speak to Sara, please?', 'Can I speak Sara, please?', 'Can I to speak to Sara, please?', 'Can I speaking to Sara, please?'],
    reason: 'speak به to نیاز دارد و بعد از Can I فعل ساده می‌آید: speak to Sara.',
  },
  'a2.emails.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Please write back to me soon.', 'Please write back me soon.', 'Please write to back me soon.', 'Please writing back to me soon.'],
    reason: 'write back to me ساختار درست است؛ back پس از write می‌آید.',
  },
  'a2.renting.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The rent includes water and electricity.', 'The rent include water and electricity.', 'The rent including water and electricity.', 'The rent is include water and electricity.'],
    reason: 'فاعل مفرد The rent فعل includes می‌گیرد.',
  },
  'a2.house-problems.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ["The light switch doesn't work.", "The light switch don't work.", "The light switch isn't work.", "The light switch doesn't works."],
    reason: "برای سوم‌شخص مفرد از doesn't + فعل ساده استفاده می‌کنیم: doesn't work.",
  },
  'a2.future-plans.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['We had to postpone the meeting until Monday.', 'We had to postponed the meeting until Monday.', 'We had postpone the meeting until Monday.', 'We had to postponing the meeting until Monday.'],
    reason: 'بعد از had to فعل ساده می‌آید: had to postpone.',
  },
  'a2.comparing.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['This bag is cheaper than that one.', 'This bag is cheaper that one.', 'This bag is more cheap than that one.', 'This bag is cheap than that one.'],
    reason: 'صفت کوتاه با -er و بعد از آن than می‌آید: cheaper than.',
  },
  'a2.opinions.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I prefer tea to coffee.', 'I prefer tea than coffee.', 'I prefer tea from coffee.', 'I prefer tea at coffee.'],
    reason: 'الگوی prefer A to B با to می‌آید: prefer tea to coffee.',
  },
  'a2.asking-help.lesson-01': {
    q: 'کدام درخواست درست است؟',
    o: ['May I borrow your phone?', 'May I to borrow your phone?', 'May I borrowing your phone?', 'May I borrowed your phone?'],
    reason: 'بعد از May I فعل ساده می‌آید: May I borrow…?',
  },
  'a2.sports.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['She goes running before work.', 'She goes run before work.', 'She go running before work.', 'She goes to running before work.'],
    reason: 'برای فعالیت‌های ing‌دار از go استفاده می‌کنیم: go running؛ فاعل مفرد goes می‌گیرد.',
  },
  'a2.work.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I have to finish the report today.', 'I have to finishing the report today.', 'I have finish the report today.', 'I have to finished the report today.'],
    reason: 'have to + فعل ساده الزام را می‌رساند: have to finish.',
  },
  'a2.everyday-problems.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['We had to cancel the order.', 'We had to cancelled the order.', 'We had cancel the order.', 'We had to cancelling the order.'],
    reason: 'بعد از had to فعل ساده می‌آید: had to cancel.',
  },
  'b1.job-hunting.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['You ought to update your CV before you send it.', 'You ought update your CV before you send it.', 'You ought to updating your CV before you send it.', 'You ought to updated your CV before you send it.'],
    reason: 'بعد از ought to فعل ساده و بدون to می‌آید: ought to update.',
  },
  'b1.conflicts.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['I should apologise to him.', 'I should to apologise to him.', 'I should apologise him.', 'I should apologising to him.'],
    reason: 'should + فعل ساده و apologise to + شخص: should apologise to him.',
  },
  'b1.eating-habits.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['He used to eat junk food, but now he cooks at home.', 'He used to eating junk food, but now he cooks at home.', 'He use to eat junk food, but now he cooks at home.', 'He used eat junk food, but now he cooks at home.'],
    reason: 'بعد از used to فعل ساده می‌آید: used to eat.',
  },
  'b1.social-issues.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The new houses were built last year.', 'The new houses were build last year.', 'The new houses was built last year.', 'The new houses built were last year.'],
    reason: 'مجهول گذشته: were + قسمت سوم فعل (build → built) برای اسم جمع houses.',
  },
  'b2.leadership.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The team must be tired after that meeting.', 'The team must to be tired after that meeting.', 'The team must being tired after that meeting.', 'The team must been tired after that meeting.'],
    reason: 'بعد از must فعل ساده be می‌آید: must be tired.',
  },
  'b2.education.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The system that tests memory is not working.', 'The system what tests memory is not working.', 'The system that tests memory are not working.', 'The system tests memory that is not working.'],
    reason: 'بند موصولی تعریف‌کننده با that یا which می‌آید و فاعل مفرد is می‌گیرد.',
  },
  'b2.debate.lesson-01': {
    q: 'کدام جملهٔ شرطی درست است؟',
    o: ['Even if that were true, the cost would still be too high.', 'Even if that were true, the cost will still be too high.', 'Even if that were true, the cost would still be too higher.', 'Even if that were true, the cost would still be too high than.'],
    reason: 'در شرط فرضی با even if، جملهٔ اصلی با would + فعل ساده می‌آید: would still be.',
  },
  'c1.policy.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The ministry should have consulted the unions first.', 'The ministry should have consult the unions first.', 'The ministry should has consulted the unions first.', 'The ministry should consulted the unions first.'],
    reason: 'ساختار should have + قسمت سوم فعل است: should have consulted.',
  },
  'c1.statistics.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Neither of the samples was significant.', 'Neither of the samples were significant.', 'Neither of the sample was significant.', 'Neither of the samples was not significant.'],
    reason: 'neither of با اسم جمع فعل مفرد می‌گیرد: neither of the samples was.',
  },
  'c1.org-culture.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['People used to decide in meetings; now they decide in chat.', 'People used to deciding in meetings; now they decide in chat.', 'People use to decide in meetings; now they decide in chat.', 'People used decide in meetings; now they decide in chat.'],
    reason: 'بعد از used to فعل ساده می‌آید و عادت گذشته را می‌رساند.',
  },
  'c1.specialist-presentations.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The results have been validated by an external lab.', 'The results have been validate by an external lab.', 'The results has been validated by an external lab.', 'The results have validated been by an external lab.'],
    reason: 'مجهول حال کامل: have/has been + قسمت سوم فعل؛ با results جمع از have استفاده می‌شود.',
  },
  'b2.viewpoints.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The view that the policy is unfair deserves an answer.', 'The view what the policy is unfair deserves an answer.', 'The view that the policy is unfair deserve an answer.', 'The view that policy is unfair deserves an answer.'],
    reason: 'بند موصولی تعریفی با that یا which می‌آید و فاعل مفرد deserves می‌گیرد.',
  },
  'c2.discourse.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['Not only does the pronoun point back, but it also sets the topic.', 'Not only the pronoun does point back, but it also sets the topic.', 'Not only does the pronoun points back, but it also sets the topic.', 'Not only the pronoun point back, but it also sets the topic.'],
    reason: 'پس از not only در آغاز جمله فعل کمکی پیش از فاعل می‌آید و فعل اصلی ساده است.',
  },
  'c2.argument-analysis.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The author should have defined the term before using it.', 'The author should have define the term before using it.', 'The author should has defined the term before using it.', 'The author should defined the term before using it.'],
    reason: 'should have + قسمت سوم فعل نقد کار انجام‌نشده در گذشته است.',
  },
  'c2.translation.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The pun cannot be reproduced in Persian.', 'The pun cannot reproduce in Persian.', 'The pun cannot be reproduce in Persian.', 'The pun cannot being reproduced in Persian.'],
    reason: 'پس از modal، مجهول با be + قسمت سوم فعل ساخته می‌شود: cannot be reproduced.',
  },
  'c2.audience.lesson-01': {
    q: 'کدام جمله درست است؟',
    o: ['The more technical the term, the fewer readers follow.', 'The more technical the term, the less readers follow.', 'The more technical the term, the few readers follow.', 'More technical the term, the fewer readers follow.'],
    reason: 'ساخت the more…, the fewer… است؛ fewer برای اسم قابل‌شمارش readers می‌آید.',
  },
};

function clauseFor(option, base) {
  const clauses = base.split(/[؛;.\n]/).map((s) => s.trim()).filter(Boolean);
  // An option like "Good night" is two words; match the longest token of the
  // option that is not a tiny stop word so inflected forms still match.
  const needle = option.replace(/[«»"]/g, '').trim();
  const hit = clauses.find((c) => c.toLowerCase().includes(needle.toLowerCase()));
  if (hit && needle.length >= 3) return hit;
  return '';
}

function buildFromGrammarMc(mc) {
  const options = [...mc.options];
  const ci = mc.correctIndex;
  const base = (mc.explanationFa || '').trim();
  const q = (mc.questionFa || mc.question).trim();
  const explanations = options.map((opt, i) => {
    if (i === ci) return base;
    const clause = clauseFor(opt, base);
    if (clause) return `«${opt}» پاسخ درست نیست — ${clause}`;
    return `«${opt}» با قاعدهٔ این درس هم‌خوان نیست؛ ${base}`;
  });
  return { q, o: options, ci, explanations };
}

function buildFromManual(m) {
  return {
    q: m.q,
    o: m.o,
    ci: 0,
    explanations: m.o.map((opt, i) => (i === 0 ? m.reason : `«${opt}» پاسخ درست نیست؛ ${m.reason}`)),
  };
}

function sectionFor(c) {
  const lines = ['## پرسش کوتاه', `questionFa: ${c.q}`];
  c.o.forEach((o) => lines.push(`option: ${o}`));
  lines.push(`answer: ${c.ci + 1}`);
  c.explanations.forEach((e, i) => lines.push(`explanationFa ${i + 1}: ${e}`));
  return lines.join('\n');
}

function injectSection(tip, section) {
  const without = (tip || '').replace(/\n## پرسش کوتاه[\s\S]*?(?=\n## |$)/g, '').trimEnd();
  const marker = '\n## ';
  const idx = without.indexOf(marker);
  if (idx === -1) return `${without}\n${section}`;
  return `${without.slice(0, idx)}\n${section}${without.slice(idx)}`;
}

let added = 0;
for (const lesson of lessonsJson.lessons) {
  const grammarMc = exercises
    .filter((e) => e.lessonId === lesson.id && e.type === 'multiple_choice' && e.skill === 'GRAMMAR')
    .sort((a, b) => (a.order || 0) - (b.order || 0))[0];
  const check = grammarMc ? buildFromGrammarMc(grammarMc) : buildFromManual(MANUAL[lesson.id]);
  if (!check || !check.q || check.o.length !== 4) {
    throw new Error(`No quick check for ${lesson.id}`);
  }
  if (new Set(check.o).size !== 4) throw new Error(`Duplicate options for ${lesson.id}`);
  if (check.explanations.some((e) => !e || !e.trim())) throw new Error(`Missing explanation for ${lesson.id}`);
  lesson.grammarTipFa = injectSection(lesson.grammarTipFa, sectionFor(check));
  added += 1;
}

lessonsJson.contentVersion = VERSION;
fs.writeFileSync(lessonsPath, JSON.stringify(lessonsJson, null, 2) + '\n');
for (const file of ['vocabulary.json', 'exercises.json', 'placement.json', 'knowledge.json']) {
  const p = `${ROOT}/${file}`;
  const obj = JSON.parse(fs.readFileSync(p, 'utf8'));
  obj.contentVersion = VERSION;
  fs.writeFileSync(p, JSON.stringify(obj, null, 2) + '\n');
}
console.log(`v${VERSION}: quick checks written to ${added} lessons`);
