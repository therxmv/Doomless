package com.therxmv.doomless.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TopicMatcherTest {
  private val strict = TopicMatcher(listOf(Presets.marvel), Strictness.STRICT)
  private val relaxed = TopicMatcher(listOf(Presets.marvel), Strictness.RELAXED)

  private fun hit(text: String, m: TopicMatcher = strict, s: Source = Source.CAPTION) = assertNotNull(text, m.find(text, s))
  private fun miss(text: String, m: TopicMatcher = strict, s: Source = Source.CAPTION) = assertNull("$text -> ${m.find(text, s)}", m.find(text, s))

  @Test fun realCaptionsFromThePhoneTest() {
    hit("DOOMSDAY In a Nutshell #meme #avengers …", relaxed)
    hit("Everything you need to know before Doomsday in 60 …", relaxed)
    hit("Talking to friends who dont gaf about doomsday", relaxed, Source.VIDEO)
    listOf(
      "twitch: somestreamer #somestreamer #стрімер …", "300 iq мув …", "Пампухи до різдвяного столу🎄 …",
      "What do you mean Git? 😭 …", "😏Do u need an license too ? …", "#chess #chessplayer #explore #reels #fyp …",
      "Викачуйте весь інтернет, поки є час 🙌 …", "гениальный мув игрока …", "хто теж так? #понеділок #холостяк …",
      "Someone has got to do it 🧚🏼‍♀️ @scuderiaferrari my pixi …", "Ход белых. Мат в 2 хода. (Burbach, Johannes Jacob, …",
      "Квіти, які не зів'януть. …", "Tomorrow…. …",
    ).forEach { miss(it) }
  }

  @Test fun missesFoundOnThePhone() {
    hit("POV: When I finally get a girlfriend but the TVA shows up", s = Source.VIDEO)
    hit("What Dr. Strange was trying to say:|Fly up. Thanos can't fly|I AM IRONMAN", s = Source.VIDEO)
  }

  @Test fun hashtagsHandlesAndFancyFonts() {
    hit("#AvengersDoomsday", relaxed); hit("#avengers_doomsday", relaxed); hit("#marvelstudios", relaxed)
    hit("@marvel.ua", relaxed); hit("𝐀𝐯𝐞𝐧𝐠𝐞𝐫𝐬 𝐥𝐞𝐚𝐤", relaxed); hit("#месники2026", relaxed)
    hit("#ironman"); hit("Spider-Man returns"); hit("SPIDERMAN"); hit("X-Men cameo")
  }

  @Test fun doomsdayInCyrillic() {
    listOf("Спойлери до Думсдею", "ДУМСДЕЙ вже скоро", "Когда выйдет Думсдэй?").forEach { hit(it, relaxed) }
    hit("Думсдій скоро", relaxed, Source.VIDEO) // one letter misread in a video
    listOf("Моя думка про це", "думав сьогодні", "Дума збереться в понеділок", "Думсін салон").forEach { miss(it, relaxed); miss(it, relaxed, Source.VIDEO) }
  }

  @Test fun cyrillicForms() {
    listOf("Дивився нових Месників", "про месників", "Мстителей показали", "фанат Марвелу", "кіно від Марвела").forEach { hit(it, relaxed) }
    hit("Доктор Дум зняв маску"); hit("з Доктором Думом"); hit("Тоні Старка повернули"); hit("Людина-павук")
  }

  @Test fun lookalikesStayVisible() {
    listOf(
      "я думаю що так", "Доктор думает иначе", "мстительный характер", "місник", "історія", "тортик", "Doomscrolling all day",
      "authority", "author", "halkidiki", "scavengers reign", "помісники",
    ).forEach { miss(it) }
    miss("revengers", s = Source.VIDEO); miss("scavengers", s = Source.VIDEO)
  }

  @Test fun distinctiveNamesCountAlone() {
    listOf(
      "Wanda finds her boys in another universe", "Romanoff's grave is empty", "Ванду ховають під горою", "Стрендж віддає око",
      "Росомаху снимают с креста", "Людину-павука всі забувають", "Черную Вдову не спасли", "Капитану Америке отдают щит",
      "Канга перемагають мурахи", "Роуді підмінили",
    ).forEach { hit(it); miss(it, relaxed) }
  }

  @Test fun commonNamesNeedASecondOne() {
    hit("Tony hands the shield to Steve"); hit("Peggy opens the door and it's Steve"); hit("Стив танцует с Пегги"); hit("Стів віддає щит")
    miss("Tony hands the shield to Steve", relaxed)
    listOf(
      "Steve Jobs presentation tips", "Tony Hawk lands it at 57", "Logan Sargeant and Charles in the same garage", "Steve and Steve again",
      "Queen's Gambit accepted", "that's so strange, my vision is blurry", "a portal in the shield", "Наташа из Питера", "Наташа з Пітером в Карпатах",
      "вандали розмалювали зупинку", "Госдума приняла закон", "баки для воды", "один день", "людина, яка боїться павуків", "кангал охороняє отару",
      "Doom scrolling art", "doom-scrolling again",
    ).forEach { miss(it) }
    hit("Doom takes the throne")
  }

  @Test fun relaxedIgnoresCharactersAndActors() {
    miss("Thor and Loki", relaxed); hit("Thor and Loki")
    miss("Robert Downey Jr. interview", relaxed); hit("Robert Downey Jr. interview")
  }

  @Test fun wordCutOffByInstagram() {
    hit("new leak from the #aveng …", relaxed); hit("they said dooms…", relaxed)
    miss("they said dooms", relaxed); miss("so it was av…", relaxed)
  }

  @Test fun videoTextAllowsOneWrongLetter() {
    hit("AVENGER5 ENDING", relaxed, Source.VIDEO); hit("DO0MSDAY", relaxed, Source.VIDEO)
    miss("DO0MSDAY", relaxed, Source.CAPTION)
  }

  @Test fun userTopics() {
    fun topic(vararg k: String) = TopicMatcher(listOf(Topic("1", "t", obvious = k.toList())), Strictness.RELAXED)
    hit("дивлюсь Відьмака", topic("Відьмак")); hit("про Дюну 3", topic("Дюна 3").let { topic("дюна", "дюну") })
    hit("нова серія Аркейну", topic("Аркейн")); hit("#HouseOfTheDragon s3", topic("House of the Dragon"))
    miss("house of cards", topic("House of the Dragon")); miss("anything", topic("", "  ", "!!"))
    assertEquals("severance", topic("severance").find("Severance finale", Source.CAPTION)?.term)
  }

  @Test fun disabledTopicNeverMatches() =
    miss("avengers", TopicMatcher(listOf(Presets.marvel.copy(enabled = false)), Strictness.SUPER_STRICT))

  @Test fun emptyText() { miss(""); miss("…"); miss("🙌🔥") }
}
