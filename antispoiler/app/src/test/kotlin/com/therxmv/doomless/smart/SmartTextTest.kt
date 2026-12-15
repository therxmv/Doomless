package com.therxmv.doomless.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The samples are what the text reader returned on the phone. */
class SmartTextTest {
  @Test fun skipsMisreadCyrillic() {
    listOf(
      "Reels Friends D\nTbi npocTO OTABIXaewb\nM BCNOMMHaeIb, Kak MaBua lyuc\n3a6un TOT WegeBp 12 neT Hasag",
      "HaraayBaHHA: AKUJO TM\nnponycTMLI OAHy npooixKy,\nBCA TBOA oopMa 3HMKHe, i\nHİXTO HikonM Teốe He",
      "nOB: NpMxOMI B O6mary\nicnA BaKKOrO AHAiuo\nBUAae TBOA CyciAka:",
      "Moi nocASHeHHA 3a eŭ piK:\n1. He 36iNbWnna HaceneHHA NNaHeTn",
    ).forEach { assertNull(it, SmartText.video(it)) }
  }

  @Test fun keepsEnglishAndDropsInstagramsOwnText() {
    assertEquals("Fridge of my dreams:", SmartText.video("Reels Friends\nFridge of my dreams:\n186K\n339\n18.8K"))
    assertEquals("How mfs with doomsday tickets on or after the 20th needa be scrolling", SmartText.video("How mfs with doomsday\ntickets on or after the\n20th needa be scrolling\n4,870\n26"))
    assertEquals("when Im having agreat day but rememnber that a year ago lwas", SmartText.video("when Im having\nagreat day but\nrememnber that a\nyear ago lwas\n74.1K"))
  }

  @Test fun keepsLinesTheCyrillicReaderRead() {
    assertEquals("Спойлери до Думсдею тут", SmartText.video("Reels Friends\nСпойлери до Думсдею тут\n12K"))
    assertEquals("Marvel фанати, це для вас", SmartText.video("Marvel фанати, це для вас"))
    assertNull(SmartText.video("Спoйлери дo Думсдeю тут")) // Latin o and e inside Cyrillic words
  }

  @Test fun ignoresTextTooShortToJudge() {
    assertNull(SmartText.video("LOUIS VUITTON\n2,408")); assertNull(SmartText.caption("Always! 🥹 …")); assertNull(SmartText.caption("#fyp #reels #marvel nice"))
    assertEquals("Ванду ховають під горою", SmartText.caption("Ванду ховають під горою …"))
  }
}
