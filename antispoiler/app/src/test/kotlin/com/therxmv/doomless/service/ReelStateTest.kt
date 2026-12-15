package com.therxmv.doomless.service

import com.therxmv.doomless.match.Match
import com.therxmv.doomless.match.Presets
import com.therxmv.doomless.match.Strictness.*
import org.junit.Assert.*
import org.junit.Test

class ReelStateTest {
  private val m = Match(Presets.marvel, "avengers")
  private fun reel() = ReelState(0).apply { lastCaptureAt = -10_000 }

  @Test fun strictStaysCoveredUntilCaptionAndVideoAreChecked() {
    val r = reel(); r.decide(STRICT, 10); assertTrue(r.isCovered(STRICT))
    r.caption = "hello"; r.decide(STRICT, 20); assertTrue(r.isCovered(STRICT))
    r.videoRead(false); r.decide(STRICT, 30); assertTrue(r.isCovered(STRICT))
    r.videoRead(false); r.decide(STRICT, 40); assertFalse(r.isCovered(STRICT))
  }
  @Test fun videoAloneIsNotEnoughWhileCaptionMayStillAppear() {
    val r = reel(); r.videoRead(true); r.decide(STRICT, 10); assertTrue(r.isCovered(STRICT))
    r.settledAt = 100; r.decide(STRICT, 200); assertTrue(r.isCovered(STRICT))
    r.decide(STRICT, 350); assertFalse(r.isCovered(STRICT))
  }
  @Test fun relaxedCoversOnlySpoilersAndNeverReadsVideo() {
    val r = reel(); assertFalse(r.isCovered(RELAXED)); assertFalse(r.wantsVideoCheck(RELAXED, 0))
    r.flag(m); assertTrue(r.isCovered(RELAXED))
  }
  @Test fun superStrictKeepsUnreadableHiddenThenClearsWhenTextAppears() {
    val r = reel(); r.settledAt = 0; repeat(2) { r.videoRead(false) }; r.decide(SUPER_STRICT, 300)
    assertEquals(Verdict.UNREADABLE, r.verdict); assertTrue(r.isCovered(SUPER_STRICT))
    r.videoRead(true); r.decide(SUPER_STRICT, 1400); assertEquals(Verdict.CLEAR, r.verdict)
  }
  @Test fun superStrictRechecksClearReelsAndCanStillFlagThem() {
    val r = reel(); r.caption = "x"; repeat(2) { r.videoRead(false) }; r.lastCaptureAt = 0; r.decide(SUPER_STRICT, 10)
    assertEquals(Verdict.CLEAR, r.verdict)
    assertFalse(r.wantsVideoCheck(SUPER_STRICT, 900)); assertTrue(r.wantsVideoCheck(SUPER_STRICT, 1000))
    r.flag(m); assertTrue(r.isCovered(SUPER_STRICT))
  }
  /** The Doctor Strange meme from the phone test: a still image first, the text only once the video started. */
  @Test fun strictLooksOnceMoreAfterShowingAReel() {
    val r = reel(); r.caption = "x"; r.videoRead(true); r.lastCaptureAt = 0; r.decide(STRICT, 10)
    assertFalse(r.wantsVideoCheck(STRICT, 600)); assertTrue(r.wantsVideoCheck(STRICT, 1000)); r.captureStarted(1000)
    assertFalse(r.wantsVideoCheck(STRICT, 9000))
    r.flag(m); assertTrue(r.isCovered(STRICT))
  }
  @Test fun staysCoveredWhileTheModelIsThinkingButNotForever() {
    val r = reel(); r.caption = "x"; r.checkStarted(0); r.videoRead(true); r.checkStarted(400)
    r.decide(STRICT, 500); assertTrue(r.isCovered(STRICT))
    r.checkDone(); r.decide(STRICT, 510); assertTrue(r.isCovered(STRICT))
    r.checkDone(); r.decide(STRICT, 520); assertFalse(r.isCovered(STRICT))
    val stuck = reel(); stuck.caption = "x"; stuck.videoRead(true); stuck.checkStarted(0)
    stuck.decide(STRICT, 1499); assertTrue(stuck.isCovered(STRICT)); stuck.decide(STRICT, 1500); assertFalse(stuck.isCovered(STRICT))
  }
  @Test fun revealSticks() {
    val r = reel(); r.flag(m); r.reveal(); r.flag(m); r.decide(SUPER_STRICT, 9999)
    assertEquals(Verdict.REVEALED, r.verdict); assertFalse(r.wantsVideoCheck(SUPER_STRICT, 9999))
  }
  @Test fun failedCapturesOpenInStrictAndStayHiddenInSuperStrict() {
    for ((mode, expected) in listOf(STRICT to Verdict.CLEAR, SUPER_STRICT to Verdict.UNREADABLE)) {
      val r = reel(); r.caption = "x"; repeat(2) { r.videoFailed() }; r.decide(mode, 10)
      assertEquals(Verdict.PENDING, r.verdict)
      r.videoFailed(); r.decide(mode, 20); assertEquals(expected, r.verdict)
    }
  }
}
