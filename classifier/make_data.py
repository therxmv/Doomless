"""Builds train.tsv: label, language, family, pattern id, text.

All plot statements are INVENTED or about older films. Nothing here comes from Doomsday leaks.
A pattern id marks texts made from one sentence, so evaluation can hold whole patterns out."""
import random, csv
random.seed(7)
# nominative, accusative, gender
N = {
 "en": [(x, x, g) for x, g in [("Tony","m"),("Steve","m"),("Thor","m"),("Loki","m"),("Wanda","f"),("Doom","m"),("Doctor Doom","m"),("Reed","m"),("Sue","f"),("Yelena","f"),("Bucky","m"),("Sam","m"),("Spider-Man","m"),("Wolverine","m"),("Deadpool","m"),("Shuri","f"),("Magneto","m"),("Professor X","m"),("Captain America","m"),("Hulk","m")]],
 "uk": [("Тоні","Тоні","m"),("Стів","Стіва","m"),("Тор","Тора","m"),("Локі","Локі","m"),("Ванда","Ванду","f"),("Дум","Дума","m"),("Доктор Дум","Доктора Дума","m"),("Рід","Ріда","m"),("Сью","Сью","f"),("Єлена","Єлену","f"),("Бакі","Бакі","m"),("Сем","Сема","m"),("Людина-павук","Людину-павука","m"),("Росомаха","Росомаху","m"),("Дедпул","Дедпула","m"),("Шурі","Шурі","f"),("Магнето","Магнето","m"),("Капітан Америка","Капітана Америку","m"),("Халк","Халка","m")],
 "ru": [("Тони","Тони","m"),("Стив","Стива","m"),("Тор","Тора","m"),("Локи","Локи","m"),("Ванда","Ванду","f"),("Дум","Дума","m"),("Доктор Дум","Доктора Дума","m"),("Рид","Рида","m"),("Сью","Сью","f"),("Елена","Елену","f"),("Баки","Баки","m"),("Сэм","Сэма","m"),("Человек-паук","Человека-паука","m"),("Росомаха","Росомаху","m"),("Дэдпул","Дэдпула","m"),("Шури","Шури","f"),("Магнето","Магнето","m"),("Капитан Америка","Капитана Америку","m"),("Халк","Халка","m")],
}
F = {"en":["Doomsday","Avengers Doomsday","the new Avengers","Endgame","the new Marvel movie","Secret Wars"],
     "uk":["Судний день","нові Месники","новий Марвел","Фінал","фільм"], "ru":["Судный день","новые Мстители","новый Марвел","Финал","фильм"]}
# {A}/{B} name, {Ba} accusative, {F} film, {m|f} chooses by the gender of A
S = {"en": {
 "death": ["{A} dies at the end","{A} dies in {F}","{A} sacrifices {himself|herself} to save {B}","{A} kills {B} in the final battle","{B} gets killed by {A}","I can't believe {A} is dead","they really killed off {A}","{A} doesn't make it","RIP {A}, that death scene broke me","{A}'s death in {F} explained","{A} is gone for good after {F}","{B} dies in {A}'s arms","the first one to die is {A}","{A} snaps {B}'s neck"],
 "survive": ["{A} survives","{A} was alive the whole time","{A} comes back from the dead","{A} returns in the last scene","don't worry, {A} lives"],
 "identity": ["{A} is actually {B}","it was {A} all along","the man under the mask is {A}","turns out {A} is a variant of {B}","{A} is {B}'s child","{A} was the villain the whole time","{A} turns out to be a Skrull"],
 "cameo": ["{A} shows up in {F}","{A} has a cameo at the end","I screamed when {A} walked through the portal","yes {A} is in the movie","{A} appears in the post credits scene","surprise appearance by {A} confirmed, I just saw it"],
 "ending": ["the ending of {F}: {A} wins","in the end {A} destroys the multiverse","post credit scene explained: {A} finds {B}","{F} ends with {A} on the throne","the last shot is {A} holding the shield","{F} ending explained","they lose at the end","everyone gets erased at the end of {F}"],
 "betray": ["{A} betrays {B}","{A} joins {B} and turns on the team","{A} was working for {B}","{A} gives up {B} to the enemy","{A} and {B} end up together"],
 "report": ["just got out of {F} and {A} actually dies","leaked plot: {A} kills {B}","spoiler: {A} loses {his|her} powers","so in {F} {A} steals the machine and traps {B}","huge twist: {A} never left the void"],
}, "uk": {
 "death": ["{A} {помирає|помирає} в кінці","{A} гине у фіналі","{A} жертвує собою","{A} вбиває {Ba} у фінальній битві","{Ba} вбивають","не можу повірити, що {A} {мертвий|мертва}","вони реально вбили {Ba}","{A} не {вижив|вижила}","сцена, де {A} помирає, мене розбила","першим гине {A}","{A} {загинув|загинула}, я ридаю"],
 "survive": ["{A} {вижив|вижила}","{A} весь час {був живий|була жива}","{A} повертається з мертвих","{A} повертається в останній сцені","не хвилюйтесь, {A} {живий|жива}"],
 "identity": ["{A} насправді {B}","це весь час {був|була} {A}","під маскою {A}","виявилось, що {A} — варіант {B}","{A} — головний лиходій","{A} {виявився|виявилася} скруллом"],
 "cameo": ["{A} з'являється у фільмі","в кінці є камео: {A}","я кричав, коли {A} {вийшов|вийшла} з порталу","так, {A} є у фільмі","{A} у сцені після титрів"],
 "ending": ["кінцівка: {A} перемагає","в кінці {A} знищує мультивсесвіт","сцена після титрів: {A} знаходить {Ba}","фільм закінчується тим, що {A} сідає на трон","пояснення кінцівки: {F}","в кінці всі програють"],
 "betray": ["{A} зраджує {Ba}","{A} переходить на бік ворога","{A} {працював|працювала} на ворога","{A} і {B} в кінці разом"],
 "report": ["щойно з кінотеатру, {A} реально помирає","злив сюжету: {A} вбиває {Ba}","спойлер: {A} втрачає сили","коротше, {A} краде машину і замикає {Ba}","головний твіст: {A} не {повернувся|повернулася}"],
}, "ru": {
 "death": ["{A} умирает в конце","{A} погибает в финале","{A} жертвует собой","{A} убивает {Ba} в финальной битве","{Ba} убивают","не могу поверить, что {A} {мертв|мертва}","они реально убили {Ba}","{A} не {выжил|выжила}","сцена, где {A} умирает, меня разбила","первым погибает {A}","{A} {погиб|погибла}, я рыдаю"],
 "survive": ["{A} {выжил|выжила}","{A} все время {был жив|была жива}","{A} возвращается из мертвых","{A} возвращается в последней сцене","не волнуйтесь, {A} {жив|жива}"],
 "identity": ["{A} на самом деле {B}","это все время {был|была} {A}","под маской {A}","оказалось, что {A} — вариант {B}","{A} — главный злодей","{A} {оказался|оказалась} скруллом"],
 "cameo": ["{A} появляется в фильме","в конце есть камео: {A}","я орал, когда {A} {вышел|вышла} из портала","да, {A} есть в фильме","{A} в сцене после титров"],
 "ending": ["концовка: {A} побеждает","в конце {A} уничтожает мультивселенную","сцена после титров: {A} находит {Ba}","фильм заканчивается тем, что {A} садится на трон","объяснение концовки: {F}","в конце все проигрывают"],
 "betray": ["{A} предает {Ba}","{A} переходит на сторону врага","{A} {работал|работала} на врага","{A} и {B} в конце вместе"],
 "report": ["только что из кино, {A} реально умирает","слив сюжета: {A} убивает {Ba}","спойлер: {A} теряет силы","короче, {A} крадет машину и запирает {Ba}","главный твист: {A} не {вернулся|вернулась}"],
}}
H = {"en": {
 "hype": ["so excited for {F}","can't wait to see {F} this weekend","{F} is going to be insane","counting the days until {F}","I'm dying to see {F}","my body is ready for {F}","who else is watching {F} on opening night"],
 "tickets": ["got my {F} tickets","{F} tickets are sold out everywhere","paid 40 dollars for {F} tickets, my wallet is dead","who wants to come see {F} with me on friday","front row seats for {F}"],
 "costume": ["my {A} costume is finally done","{A} cosplay tutorial","making {A}'s helmet out of cardboard","my son dressed as {A} for school","{A} makeup look"],
 "avoid": ["please no spoilers for {F}","muting everyone until I see {F}","if you spoil {F} we are not friends","how I avoid {F} spoilers","deleting instagram until I watch {F}","no spoilers in the comments please"],
 "rank": ["ranking every Marvel movie","{A} or {B}, who wins?","{A} is the best avenger, change my mind","top 5 {A} moments","unpopular opinion: {A} is overrated","who is your favorite, {A} or {B}"],
 "meme": ["me when someone talks during {F}","when your girlfriend asks who {A} is","POV: you explain the MCU to your mom","bro thinks he is {A}","me pretending to be {A} in the shower","when {A} walks into the gym","my bank account after {F}","when my friend dies in the game and I pretend to be {A}","my back kills me after three hours of {F}"],
 "prep": ["what to watch before {F}","full MCU rewatch in order","MCU timeline explained in 60 seconds","{A}'s powers explained","who is {A}? a beginner guide","everything you need to know before {F}"],
 "actor": ["the {A} actor talks about his workout","{F} cast interview","red carpet looks from the {F} premiere","the cast of {F} plays a game","behind the scenes of {F}"],
 "trailer": ["new {F} trailer is out","trailer reaction: {F}","{F} trailer breakdown","the {F} poster looks amazing","{F} box office prediction"],
 "merch": ["unboxing the {A} lego set","new {A} figure arrived","{A} drawing in 30 seconds","{F} popcorn bucket review","painting {A} on my wall"],
}, "uk": {
 "hype": ["чекаю на {F}","вже не можу дочекатись, коли вийде {F}","рахую дні до прем'єри","помираю як хочу в кіно на Марвел","хто йде на прем'єру в перший день"],
 "tickets": ["купив квитки на {F}","квитки на прем'єру розкупили","квитки за 400 гривень, мій гаманець помер","хто зі мною в кіно в п'ятницю"],
 "costume": ["мій костюм готовий: {A}","косплей: {A}","роблю шолом з картону, буду як {A}","син на свято {A}"],
 "avoid": ["будь ласка, без спойлерів","хто заспойлерить, той не друг","як я уникаю спойлерів цього тижня","видаляю інстаграм до прем'єри","не спойлеріть у коментарях"],
 "rank": ["рейтинг усіх фільмів Марвел","{A} чи {B}, хто сильніший?","{A} найкращий месник","топ 5 моментів: {A}","хто твій улюблений герой, {A} чи {B}"],
 "meme": ["коли хтось говорить під час фільму","коли мама питає, хто такий {A}","я в душі уявляю, що я {A}","мій баланс після прем'єри","бро думає, що він {A}","коли друг помер у грі, а я {A}","спина вмирає після трьох годин у кіно"],
 "prep": ["що подивитись перед прем'єрою","передивляюсь увесь Марвел по порядку","хронологія Марвел за 60 секунд","хто такий {A}? пояснюю","все, що треба знати перед фільмом"],
 "actor": ["інтерв'ю з акторами: {F}","образи з червоної доріжки","актори грають у гру","за лаштунками зйомок"],
 "trailer": ["вийшов новий трейлер","реакція на трейлер","розбір трейлера","постер просто вогонь"],
 "merch": ["розпаковка лего: {A}","нова фігурка: {A}","малюю за 30 секунд: {A}","відро для попкорну з кінотеатру"],
}, "ru": {
 "hype": ["жду {F}","уже не могу дождаться, когда выйдет {F}","считаю дни до премьеры","умираю как хочу в кино на Марвел","кто идет на премьеру в первый день"],
 "tickets": ["купил билеты на {F}","билеты на премьеру раскупили","билеты за 800, мой кошелек умер","кто со мной в кино в пятницу"],
 "costume": ["мой костюм готов: {A}","косплей: {A}","делаю шлем из картона, буду как {A}","сын на праздник {A}"],
 "avoid": ["пожалуйста, без спойлеров","кто заспойлерит, тот не друг","как я избегаю спойлеров на этой неделе","удаляю инстаграм до премьеры","не спойлерите в комментариях"],
 "rank": ["рейтинг всех фильмов Марвел","{A} или {B}, кто сильнее?","{A} лучший мститель","топ 5 моментов: {A}","кто твой любимый герой, {A} или {B}"],
 "meme": ["когда кто-то говорит во время фильма","когда мама спрашивает, кто такой {A}","я в душе представляю, что я {A}","мой баланс после премьеры","бро думает, что он {A}","когда друг умер в игре, а я {A}","спина умирает после трех часов в кино"],
 "prep": ["что посмотреть перед премьерой","пересматриваю весь Марвел по порядку","хронология Марвел за 60 секунд","кто такой {A}? объясняю","все, что нужно знать перед фильмом"],
 "actor": ["интервью с актерами: {F}","образы с красной дорожки","актеры играют в игру","за кулисами съемок"],
 "trailer": ["вышел новый трейлер","реакция на трейлер","разбор трейлера","постер просто огонь"],
 "merch": ["распаковка лего: {A}","новая фигурка: {A}","рисую за 30 секунд: {A}","ведро для попкорна из кинотеатра"],
}}
U = {"en": ["best pasta recipe","gym motivation monday","my dog refuses to walk","how to fix your sleep","POV: exam week","he won the race in the last lap","this chess move ends the game","my plant died again","christmas gift ideas","the team lost in the final","how to survive finals week","she said yes","my phone died at the worst moment","travel tips for Vienna"],
     "uk": ["рецепт борщу","тренування вдома","мій кіт знову спить","ідеї подарунків на свята","сесія почалась","команда програла у фіналі","моя рослина померла","телефон сів у найгірший момент","мат у два ходи","вона сказала так","як пережити сесію"],
     "ru": ["рецепт борща","тренировка дома","мой кот опять спит","идеи подарков на праздники","сессия началась","команда проиграла в финале","мое растение умерло","телефон сел в худший момент","мат в два хода","она сказала да","как пережить сессию"]}
TAGS = {"en":["#marvel","#avengers","#doomsday","#mcu","#fyp","#reels"],"uk":["#марвел","#месники","#кіно","#fyp"],"ru":["#марвел","#мстители","#кино","#fyp"]}
PRE = {"en":["","","","bro ","omg ","wait ","ngl ","so "],"uk":["","","","боже ","бро ","та ну ","коротше "],"ru":["","","","боже ","бро ","да ну ","короче "]}
EMO = ["","","",""," 😭"," 💀"," 😂"," 🔥","!!","..."," 😱"]
import re
def fill(p, lang):
    a, b = random.sample(N[lang], 2); g = 0 if a[2] == "m" else 1
    s = re.sub(r"\{([^{}|]*)\|([^{}|]*)\}", lambda m: m.group(g + 1), p)
    return (s.replace("{A}",a[0]).replace("{B}",b[0]).replace("{Ba}",b[1]).replace("{F}",random.choice(F[lang])))
def noise(s, lang):
    s = random.choice(PRE[lang]) + s + random.choice(EMO)
    r = random.random()
    if r < .3: s = s.lower()
    elif r < .38: s = s.upper()
    if random.random() < .35: s += " " + " ".join(random.sample(TAGS[lang], random.randint(1, 3)))
    return s
rows = set()
def add(label, lang, fam, pid, p, n):
    for _ in range(n): rows.add((label, lang, fam, pid, noise(fill(p, lang), lang)))
for lang in N:
    for label, src, per in ((1, S, 16), (0, H, 15)):
        for fam, ps in src[lang].items():
            for i, p in enumerate(ps): add(label, lang, fam, f"{lang}-{label}-{fam}-{i}", p, per)
    for i, p in enumerate(U[lang]): add(0, lang, "unrelated", f"{lang}-0-unrelated-{i}", p, 9)
rows = sorted(rows); random.shuffle(rows)
with open("train.tsv", "w", newline="") as f: csv.writer(f, delimiter="\t").writerows(rows)
from collections import Counter
print(len(rows), "texts,", len({r[3] for r in rows}), "patterns", Counter((r[1], "spoiler" if r[0] else "harmless") for r in rows))
