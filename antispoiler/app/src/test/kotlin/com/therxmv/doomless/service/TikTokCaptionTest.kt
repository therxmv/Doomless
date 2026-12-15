package com.therxmv.doomless.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** Captions as TikTok reported them on the phone. */
class TikTokCaptionTest {
  @Test fun dropsMoreAndSeeTranslation() {
    assertEquals("В Запоріжжі дрон поцілив у родини з дітьми , які прийшли до головної…",
      tiktokClean("В Запоріжжі дрон поцілив у родини з дітьми , які прийшли до головної…⁠more⁠ ⁠|⁠ ⁠See translation"))
    assertEquals("New Avengers Doomsday Trailer.Editing skills is here 👆🏻#avengers #marvel #…", tiktokClean("New Avengers Doomsday Trailer.Editing skills is here 👆🏻#avengers #marvel #…⁠more"))
    assertEquals("My hands are falling apart #fyp ", tiktokClean("My hands are falling apart #fyp "))
    assertEquals("Путин заявил о желании прекратить войну в Украине", tiktokClean("Путин заявил о желании прекратить войну в Украине See translation"))
    assertEquals("we need more", tiktokClean("we need more"))
  }
}
