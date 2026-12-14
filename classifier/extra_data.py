"""Adds train_v2.tsv: train.tsv plus loosely worded scenes and figurative harmless texts.
Written after seeing baseline mistakes on test_written.tsv, so that test is no longer independent. test_fresh.tsv was locked first."""
import csv, os, random
import make_data as M
S = {"en": """{A} pushes {B} out of the way and the roof comes down
the last thing {A} says is tell my kids I tried
{B} finds {A}'s body in the snow
{A} holds the door so the others can run
you see {A}'s empty chair at the table
nobody comes to help {A} and the ship goes down
{A} looks at the camera and fades away
the letter was from {A}, written before the battle
{A} gets stabbed while {B} watches
{A} gives {B} the ring and walks into the light
they bring {A} back with a spell and it goes wrong
the baby is {A}'s
{A} has been a prisoner for ten years and a copy took the job
{B} was raised by {A} and never knew
{A} has a twin nobody talks about
under the helmet there's just {A}, older
{A} opens the box and the whole city is gone
the villain gets what he wants and the screen cuts to black
{A} takes the throne and {B} kneels
half the heroes never come home
{A} picks the villain over {B}
{A} sells everyone out for one more day with his family
the plan was {A}'s idea from the start
{A} lets {B} fall
in the mid credits {A} knocks on {B}'s door
{A} walks out of the fire in the last minute
the voice on the radio at the end is {A}
and then {A} steps out of the ship, the whole theater lost it
{A} wakes up in another universe and nobody remembers {him|her}
{A} loses an arm in the second fight
{A} can't lift the hammer anymore
{A} and {B} get married in the last scene
{A} burns the house with the book inside
they trade {A} for the hostages
{A} closes the portal from the other side
it all resets and {A} is the only one who knows
the funeral at the start is for {A}
{B} carries {A} out and there's no heartbeat""",
"uk": """{A} відштовхує {Ba}, і дах падає
останні слова: {A} просить передати дітям, що любить їх
{B} знаходить тіло в снігу, це {A}
{A} тримає двері, щоб інші втекли
за столом порожній стілець, там мав сидіти {A}
ніхто не приходить на допомогу, і корабель тоне
{A} дивиться в камеру і зникає
лист був від {A}, написаний ще до битви
{Ba} проколюють мечем, а {A} стоїть поруч
{Ba} повертають закляттям, і все йде не так
дитина від {A}
десять років замість {A} працювала копія
у {A} є близнюк, про якого мовчать
під шоломом просто {A}, тільки старший
{A} відкриває скриню, і міста більше нема
лиходій отримує своє, і екран гасне
{A} сідає на трон, а {B} стає на коліна
половина героїв не повертається додому
{A} здає всіх заради одного дня з родиною
план від початку придумав {A}
{A} відпускає руку, і {B} падає
після титрів {A} стукає у двері
в останню хвилину {A} виходить з вогню
голос по радіо в кінці це {A}
{A} прокидається в іншому світі, і ніхто не пам'ятає хто це
{A} втрачає руку в другому бою
в останній сцені весілля, {A} і {B}
{Ba} міняють на заручників
{A} закриває портал з того боку
все починається спочатку, і тільки {A} пам'ятає
похорон на початку це для {A}""",
"ru": """{A} отталкивает {Ba}, и крыша падает
последние слова: {A} просит передать детям, что любит их
{B} находит тело в снегу, это {A}
{A} держит дверь, чтобы остальные убежали
за столом пустой стул, там должен был сидеть {A}
никто не приходит на помощь, и корабль тонет
{A} смотрит в камеру и исчезает
письмо было от {A}, написано еще до битвы
{Ba} протыкают мечом, а {A} стоит рядом
{Ba} возвращают заклинанием, и все идет не так
ребенок от {A}
десять лет вместо {A} работала копия
у {A} есть близнец, о котором молчат
под шлемом просто {A}, только старше
{A} открывает ящик, и города больше нет
злодей получает свое, и экран гаснет
{A} садится на трон, а {B} встает на колени
половина героев не возвращается домой
{A} сдает всех ради одного дня с семьей
план с самого начала придумал {A}
{A} отпускает руку, и {B} падает
после титров {A} стучит в дверь
в последнюю минуту {A} выходит из огня
голос по радио в конце это {A}
{A} просыпается в другом мире, и никто не помнит кто это
{A} теряет руку во втором бою
в последней сцене свадьба, {A} и {B}
{Ba} меняют на заложников
{A} закрывает портал с той стороны
все начинается заново, и только {A} помнит
похороны в начале это для {A}"""}
H = {"en": """this {A} edit killed me
I'm dead, look at his {A} face
{A} fans are not going to survive this teaser
my legs died halfway through the {A} workout
RIP my savings after the {F} merch drop
murdered by my own {A} cosplay boots
my girlfriend left me on read for {F}
she said it's me or {F}, I'll miss her
he came back from the store with a {A} mug
grandpa returns with {A} stickers again
my little brother is secretly {A}
the real villain is the guy chewing during {F}
mom reveals she had a crush on {A} in 2012
plot twist: my dad likes {F} more than me
the end of my diet: {F} popcorn
we lost our seats for {F} and cried in the parking lot
my phone battery died during the {F} teaser
destroyed my sleep schedule for a {F} rewatch
{A} at the school play stole the show
{A} and {B} walk into a bar
{A} if he worked in customer service
what your favorite avenger says about you
my cat attacks the {A} figure every night
{A} actor surprises kids at the hospital
saved for a year to buy the {A} helmet
failed my exam because of {F}
survived the {F} ticket queue
beat my friends at {F} trivia
my teacher looks like {A}
the baby is dressed as {A} and I can't cope
fighting for the last {F} poster
{A} theme on piano
my boss is {A} without the charm
drop your {F} theory, wrong answers only
turned my garage into {A}'s lab
sacrificed my lunch money for {F}
{A} would be a terrible roommate
bro got betrayed by his own {A} costume zipper
goodbye social media, see you after {F}
crying because {F} is sold out in my town""",
"uk": """цей едіт мене вбив, {A} топ
я померла з його обличчя, чистий {A}
ноги померли на середині тренування як {A}
прощавайте мої гроші, вийшов мерч Марвел
дівчина сказала: або я, або Марвел
тато повернувся з магазину з чашкою {A}
мій молодший брат таємно {A}
справжній лиходій той, хто чавкає в кіно
мама зізналась, що їй подобався {A}
сюжетний поворот: тато любить Марвел більше за мене
кінець моєї дієти: попкорн на прем'єрі
ми загубили квитки і плакали на парковці
батарея померла під час тизера
знищила режим сну заради Марвел
{A} у шкільній виставі був найкращий
{A} і {B} заходять у бар
якби {A} працював у підтримці
кіт щоночі нападає на фігурку, бідний {A}
рік збирав на шолом, тепер я {A}
завалив іспит через Марвел
пережив чергу за квитками на Марвел
переміг друзів у грі про месників
мій викладач схожий на {A}
мій начальник це {A} без харизми
перетворив гараж на лабораторію, я тепер {A}
віддав гроші на обід за квиток на Марвел
{A} був би жахливим сусідом
костюм мене зрадив, блискавка зламалась, {A} плаче
прощавай інстаграм, побачимось після прем'єри
плачу, бо в моєму місті нема квитків на Марвел""",
"ru": """этот эдит меня убил, {A} топ
я умерла с его лица, чистый {A}
ноги умерли на середине тренировки как {A}
прощайте мои деньги, вышел мерч Марвел
девушка сказала: или я, или Марвел
папа вернулся из магазина с кружкой {A}
мой младший брат тайно {A}
настоящий злодей тот, кто чавкает в кино
мама призналась, что ей нравился {A}
сюжетный поворот: папа любит Марвел больше меня
конец моей диеты: попкорн на премьере
мы потеряли билеты и плакали на парковке
батарея умерла во время тизера
уничтожила режим сна ради Марвел
{A} в школьном спектакле был лучшим
{A} и {B} заходят в бар
если бы {A} работал в поддержке
кот каждую ночь нападает на фигурку, бедный {A}
год копил на шлем, теперь я {A}
завалил экзамен из-за Марвел
пережил очередь за билетами на Марвел
победил друзей в игре про мстителей
мой преподаватель похож на {A}
мой начальник это {A} без харизмы
превратил гараж в лабораторию, я теперь {A}
отдал деньги на обед за билет на Марвел
{A} был бы ужасным соседом
костюм меня предал, молния сломалась, {A} плачет
прощай инстаграм, увидимся после премьеры
плачу, потому что в моем городе нет билетов на Марвел"""}
random.seed(11); rows = set(M.rows)
for lang in S:
    for label, src, fam in ((1, S, "scene"), (0, H, "figurative")):
        for i, p in enumerate(src[lang].split("\n")):
            for _ in range(10): rows.add((label, lang, fam, f"{lang}-{label}-{fam}-{i}", M.noise(M.fill(p, lang), lang)))
rows = sorted(rows); random.shuffle(rows)
csv.writer(open("train_v2.tsv", "w", newline=""), delimiter="\t").writerows(rows)
tests = {l.rstrip("\n").split("\t")[2].lower() for n in ("test_fresh.tsv", "test_written.tsv", "test_real.tsv") if os.path.exists(n) for l in open(n)}
print(len(rows), "texts,", len({r[3] for r in rows}), "patterns | identical to a test sentence:", sum(r[4].lower() in tests for r in rows))
