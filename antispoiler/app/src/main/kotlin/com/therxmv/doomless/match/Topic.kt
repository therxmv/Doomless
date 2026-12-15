package com.therxmv.doomless.match

import kotlinx.serialization.Serializable

/**
 * Something the user wants hidden.
 *
 * [obvious] terms name the topic itself and count at every strictness. [broad] terms, such as characters
 * and actors, count only in the strict levels. A trailing `*` allows up to three more letters.
 *
 * [pairs] are first names too common to count alone. Each entry lists the forms of one name, split by `|`.
 * In the strict levels, two different entries in one text count as a match.
 */
@Serializable
data class Topic(
  val id: String,
  val name: String,
  val enabled: Boolean = true,
  val builtIn: Boolean = false,
  val obvious: List<String> = emptyList(),
  val broad: List<String> = emptyList(),
  val pairs: List<String> = emptyList(),
)

enum class Strictness { RELAXED, STRICT, SUPER_STRICT }

object Presets {
  const val MARVEL_ID = "preset.marvel"

  val marvel = Topic(
    id = MARVEL_ID,
    name = "Avengers / Marvel",
    builtIn = true,
    obvious = listOf(
      "avengers", "avenger", "doomsday", "secret wars", "marvel", "mcu",
      // Full word forms: a stem would also catch "мстительный" (vindictive).
      "месники", "месників", "месникам", "месниками", "месниках", "месник", "месника",
      "мстители", "мстителей", "мстителям", "мстителями", "мстителях", "мститель", "мстителя",
      // Doomsday spelled in Cyrillic, as in a Ukrainian Reel ("спойлери до Думсдею").
      "думсдей", "думсдея", "думсдею", "думсдеєм", "думсдеем", "думсдэй", "думсдэя", "думсдэю", "думсдэем",
      "марвел*", "судний день", "судного дня", "судный день", "таємні війни", "тайные войны", "секретные войны",
    ),
    broad = listOf(
      // Doom
      "doom", "doctor doom", "dr doom", "victor von doom",
      "доктор дум", "доктора дума", "доктору думу", "доктору думові", "доктором думом", "докторе думе", "докторе дум",
      // Characters
      "iron man", "tony stark", "captain america", "steve rogers", "sam wilson", "bucky", "winter soldier",
      "thor", "loki", "hulk", "bruce banner", "black widow", "hawkeye", "thanos", "wakanda", "black panther", "shuri",
      "namor", "ant man", "doctor strange", "dr strange", "scarlet witch", "wanda maximoff", "spider man", "peter parker",
      "shang chi", "yelena belova", "thunderbolts", "fantastic four", "reed richards", "sue storm", "johnny storm",
      "franklin richards", "galactus", "silver surfer", "x men", "wolverine", "deadpool", "professor x", "magneto",
      "cyclops", "mystique", "nightcrawler", "multiverse", "incursion",
      "tva", "time variance authority", "he who remains", "kang", "ultron", "infinity war", "endgame", "stan lee",
      "guardians of the galaxy", "star lord", "rocket raccoon", "groot", "captain marvel", "moon knight", "daredevil",
      "she hulk", "nick fury", "infinity stones", "vibranium", "mjolnir", "latveria", "quantumania",
      "залізн* людин*", "железн* человек*", "железным человеком", "тоні старк*", "тони старк*",
      "капітан* америк*", "капітан* америці", "капитан* америк*", "стів роджерс*", "стив роджерс*",
      "тор", "локі", "локи", "халк*", "гальк", "чорн* вдов*", "черн* вдов*", "танос*", "ваканд*",
      "чорн* пантер*", "черн* пантер*", "стрендж*", "стрэндж*", "людин* павук*", "людей павуків", "человек* паук*", "людей пауков",
      "фантастичн* четвірк*", "фантастическ* четверк*", "люди ікс", "людей ікс", "люди икс", "людей икс", "росомах*", "росомасі", "дедпул*", "магнето",
      "мультивсесвіт*", "мультивселенн*", "громовержц*",
      // Distinctive on their own
      "wanda", "maximoff", "wandavision", "gamora", "drax", "yondu", "killmonger", "tchalla", "okoye", "mbaku",
      "ironheart", "riri williams", "war machine", "rhodey", "talos", "skrull", "kree", "monica rambeau", "kamala khan",
      "agatha harkness", "khonshu", "kingpin", "wilson fisk", "punisher", "frank castle", "green goblin",
      "norman osborn", "doc ock", "otto octavius", "miles morales", "gwen stacy", "wade wilson", "charles xavier",
      "jean grey", "scott summers", "sabretooth", "kitty pryde", "psylocke", "x mansion", "laura kinney",
      "mister fantastic", "mr fantastic", "invisible woman", "human torch", "ben grimm", "baxter building",
      "quicksilver", "darkhold", "america chavez", "dormammu", "clint barton", "romanoff", "yelena", "red guardian",
      "bob reynolds", "peggy carter", "howard stark", "pepper potts", "happy hogan", "morgan stark", "cassie lang",
      "hank pym", "isaiah bradley", "heimdall", "asgard", "bifrost", "stormbreaker", "jane foster", "eternals",
      "infinity stone", "infinity gauntlet", "time stone", "soul stone", "mind stone", "reality stone", "power stone",
      "quantum realm", "sacred timeline", "battleworld", "no way home", "love and thunder",
      "ванда", "ванди", "ванді", "ванду", "вандою", "ванды", "ванде", "вандой", "гамор*",
      "канг", "канга", "кангу", "кангом", "канге", "галактус*", "гелактус*", "містеріо", "мистерио", "альтрон*",
      "асгард*", "скрул*", "бакі", "роуді", "романоф*", "мстител* финал", "киллмонгер*", "кілмонгер*", "тчалл*", "хеймдал*", "геймдал*",
      "пітер* паркер*", "питер* паркер*", "єлен* белов*", "елен* белов*", "грут*", "бифрост*", "біфрост*",
      "зимов* солдат*", "зимн* солдат*", "багрян* відьм*", "алая ведьма", "алой ведьмы", "алую ведьму", "алой ведьмой",
      "соколин* око", "соколин* глаз*", "вартов* галактик*", "страж* галактик*", "зорян* лорд*", "звездн* лорд*",
      "людин* мурах*", "человек* муравь*", "срібн* серфер*", "серебрян* серфер*", "нік* фюрі", "ник* фьюри",
      "війн* нескінченності", "войн* бесконечности", "камін* нескінченності", "камен* нескінченності",
      "камен* бесконечности", "камн* бесконечности",
      // People and shorthand
      "rdj", "robert downey", "chris evans", "chris hemsworth", "tom hiddleston", "anthony mackie", "sebastian stan",
      "letitia wright", "paul rudd", "simu liu", "florence pugh", "pedro pascal", "vanessa kirby", "patrick stewart",
      "ian mckellen", "james marsden", "channing tatum", "hayley atwell", "russo brothers", "kevin feige",
      "роберт дауні", "роберта дауні", "роберт дауни", "роберта дауни", "кріс еванс*", "крис эванс*",
      "кріс гемсворт*", "крис хемсворт*", "брати руссо", "братья руссо",
    ),
    // Left out on purpose: "питер" is also a place name, "наташа" is a common name, "один" also means "one", "vision" and
    // "strange" are ordinary words, and "charles" is mostly a Formula 1 driver.
    pairs = listOf(
      "tony|тоні|тони", "steve|стів|стіва|стіву|стівом|стив|стива|стиву|стивом", "peggy|пеггі|пегги",
      "peter|пітер|пітера|пітеру|пітером", "pepper|пеппер", "bruce|брюс*", "clint|клінт|клінта|клинт|клинта",
      "natasha", "pietro|пєтро|пьетро", "reed|рід|ріда|рид|рида|ридом", "sue|сью", "johnny|джонні|джонни",
      "franklin|франклін*|франклин*", "logan|логан*", "wade|вейд*|уейд*|уэйд*", "xavier|ксавєр*|ксавьер*",
      "nebula|небул*", "odin|одін|одіна", "hela|гела|хела|хелу", "mysterio", "gambit|гамбіт|гамбит", "sylvie|сільві|сильви",
      "mobius|мобіус*|мебиус*", "дум|думом", "тора|тору|тором", "шурі|шури", "баки", "роуди", "єлен*|елен*", "jarvis|джарвіс*|джарвис*", "stark|старк|старка|старку|старком",
      // Things from the films; together they count as one entry, so a name is always needed as well.
      "shield|щит*|mutant|мутант*|superhero*|супергеро*|post credit|post credits|mid credits|після титрів|после титров|portal|портал*",
    ),
  )
}
