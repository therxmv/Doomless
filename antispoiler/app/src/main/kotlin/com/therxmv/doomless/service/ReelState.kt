package com.therxmv.doomless.service

import com.therxmv.doomless.match.Match
import com.therxmv.doomless.match.Strictness

enum class Verdict { PENDING, CLEAR, SPOILER, UNREADABLE, REVEALED }

/** What is known so far about one Reel, and what to do with it. Pure logic, no Android calls. */
class ReelState(val firstSeenAt: Long) {
  var verdict = Verdict.PENDING
    private set
  var match: Match? = null
    private set
  var caption: String? = null
  var settledAt: Long? = null
  var lastCaptureAt = 0L
  var videoChecks = 0
    private set
  var videoFailures = 0
    private set
  private var videoReadable = false
  private var followedUp = false
  private var checksWaiting = 0
  private var checksSince = 0L

  fun flag(m: Match) {
    if (verdict == Verdict.REVEALED || verdict == Verdict.SPOILER) return
    match = m
    verdict = Verdict.SPOILER
  }

  fun checkStarted(now: Long) { if (checksWaiting++ == 0) checksSince = now }
  fun checkDone() { checksWaiting-- }

  fun reveal() { verdict = Verdict.REVEALED }

  fun videoRead(readable: Boolean) { videoChecks++; videoReadable = videoReadable || readable }
  fun videoFailed() { videoFailures++ }

  /** The caption element stays empty until it is on screen, so a blank one only counts after settling. */
  fun captionDone(now: Long) = caption != null || settledAt.let { it != null && now - it >= CAPTION_WAIT_MS }

  /** Many Reels open on a still image without text, so one empty result proves nothing. */
  private val videoDone get() = videoReadable || videoChecks >= 2

  private val videoGaveUp get() = videoChecks == 0 && videoFailures >= MAX_VIDEO_FAILURES

  fun decide(strictness: Strictness, now: Long) {
    if (verdict != Verdict.PENDING && verdict != Verdict.UNREADABLE) return
    if (!captionDone(now)) return
    if (checksWaiting > 0 && now - checksSince < CHECK_WAIT_MS) return
    when (strictness) {
      Strictness.RELAXED -> verdict = Verdict.CLEAR
      Strictness.STRICT -> if (videoDone || videoGaveUp) verdict = Verdict.CLEAR
      Strictness.SUPER_STRICT -> when {
        videoDone && (videoReadable || !caption.isNullOrBlank()) -> verdict = Verdict.CLEAR
        videoDone || videoGaveUp -> verdict = Verdict.UNREADABLE
      }
    }
  }

  fun wantsVideoCheck(strictness: Strictness, now: Long): Boolean {
    if (now - lastCaptureAt < MIN_CAPTURE_GAP_MS) return false
    return when (verdict) {
      Verdict.PENDING -> strictness != Strictness.RELAXED && !videoDone && !videoGaveUp
      Verdict.CLEAR, Verdict.UNREADABLE -> when (strictness) {
        Strictness.SUPER_STRICT -> now - lastCaptureAt >= RECHECK_MS
        Strictness.STRICT -> !followedUp && now - lastCaptureAt >= FOLLOW_UP_MS
        Strictness.RELAXED -> false
      }
      else -> false
    }
  }

  fun isCovered(strictness: Strictness) = when (verdict) {
    Verdict.PENDING -> strictness != Strictness.RELAXED
    Verdict.SPOILER, Verdict.UNREADABLE -> true
    Verdict.CLEAR, Verdict.REVEALED -> false
  }

  /** Strict looks once more after showing a Reel, when the video has surely started. */
  fun captureStarted(now: Long) {
    lastCaptureAt = now
    if (verdict == Verdict.CLEAR) followedUp = true
  }

  companion object {
    const val CAPTION_WAIT_MS = 250L
    /** Android refuses window captures less than 333 ms apart. */
    const val MIN_CAPTURE_GAP_MS = 345L
    /** Slower checks (the model, all text on a page) normally answer much sooner. A Reel must not stay hidden because one got stuck. */
    const val CHECK_WAIT_MS = 1500L
    const val RECHECK_MS = 1000L
    const val FOLLOW_UP_MS = 700L
    const val MAX_VIDEO_FAILURES = 3
  }
}
