package com.therxmv.doomless.service

import android.accessibilityservice.AccessibilityService
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.AudioManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.therxmv.doomless.R
import com.therxmv.doomless.match.Source
import com.therxmv.doomless.match.Match
import com.therxmv.doomless.match.Presets
import com.therxmv.doomless.smart.SmartCheck
import com.therxmv.doomless.smart.SmartText
import com.therxmv.doomless.match.Strictness
import com.therxmv.doomless.match.TopicMatcher
import com.therxmv.doomless.settings.CoverStyle
import com.therxmv.doomless.settings.Settings
import com.therxmv.doomless.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Watches Instagram Reels and TikTok and covers possible spoilers.
 *
 * A finger landing anywhere starts a fast polling burst, because scroll events arrive only after about half
 * the swipe is over. Each poll finds the Reels on screen with their exact position, so the cover slides in
 * attached to the next one. All Reel state lives on the [tracker] thread; windows live on the main thread.
 */
class ReelsGuardService : AccessibilityService() {
  private class Tracked(var node: AccessibilityNodeInfo, var label: String, var state: ReelState) {
    var bounds = Rect()
    var topSpeed = 0f // px per ms; Android clips bounds to the screen, so only the edge on screen moves
    var bottomSpeed = 0f
    var seenAt = 0L
    var reported = Verdict.PENDING
    var countedHidden = false
    var labelChanged = false
  }

  private val main = Handler(Looper.getMainLooper())
  private lateinit var tracker: Handler
  private lateinit var store: SettingsStore
  private lateinit var cover: Cover
  private lateinit var reader: VideoTextReader
  private lateinit var smart: SmartCheck
  // Reading a whole page takes 0.3-0.6 s in TikTok. On the tracker thread the cover would stop following meanwhile.
  private val pageReader = Executors.newSingleThreadExecutor()
  private lateinit var scope: CoroutineScope
  private lateinit var audio: AudioManager
  private var debug = false

  // Tracker thread only
  private var settings = Settings()
  private var matcher = TopicMatcher(emptyList(), Strictness.STRICT)
  private val tracked = mutableListOf<Tracked>()
  private var onScreen: List<Tracked> = emptyList()
  private var watching = false
  private var burstUntil = 0L
  private var touchAt = 0L
  private var lastPollAt = 0L
  private var lastFeedAt = 0L
  private var feed: Feed = Feed.Instagram
  private var pageHeight = 0
  private var feedWindow = -1
  private var captureBusy = false
  private var captureStartedAt = 0L
  private var swipesWithoutReel = 0
  private var warned = false

  private val pollTask = Runnable { poll() }

  override fun onServiceConnected() {
    debug = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    tracker = Handler(HandlerThread("reels-tracker", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper)
    store = SettingsStore.get(this)
    audio = getSystemService(AudioManager::class.java)
    if (store.mutedByApp) mute(false)
    setCacheEnabled(false) // positions change every frame
    cover = Cover(this, onTouch = { tracker.post(::onTouch) }, onReveal = { tracker.post(::reveal) })
    reader = VideoTextReader(this) { message -> log { message } }
    reader.warmUp()
    smart = SmartCheck(this) { message -> log { message } }
    scope = CoroutineScope(SupervisorJob() + tracker.asCoroutineDispatcher())
    scope.launch {
      store.settings.collect { s ->
        val changed = s.copy(cover = settings.cover) != settings // a new look needs no new check
        main.post { cover.setStyle(s.cover) }
        settings = s
        matcher = TopicMatcher(s.topics, s.strictness)
        if (s.smartActive) smart.load() else smart.unload()
        if (changed) tracked.clear() // judge the current Reel again under the new rules
        if (!s.active) stopWatching()
        // A paused video sends no events, so don't wait for one.
        else if (!watching && Feed.of(rootInActiveWindow?.packageName) != null) { startWatching(); pollNow() }
      }
    }
  }

  // Only the feeds' apps send events here; see res/xml/reels_guard.xml.
  override fun onAccessibilityEvent(event: AccessibilityEvent) {
    val scrolled = event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
    // In both apps the feed is the only full-screen pager that moves vertically.
    val reelSwipe = scrolled && event.scrollDeltaY != 0 && event.className?.contains("ViewPager") == true
    tracker.post {
      if (!settings.active) return@post
      val now = SystemClock.uptimeMillis()
      if (!watching) startWatching()
      if (scrolled) burstUntil = maxOf(burstUntil, now + 500)
      if (now - lastPollAt > 90) pollNow()
      if (reelSwipe) noteReelSwipe()
    }
  }

  private fun onTouch() {
    if (!watching) return
    touchAt = SystemClock.uptimeMillis()
    main.post { cover.keepAwake() }
    burstUntil = touchAt + 1200
    pollNow()
  }

  private fun pollNow() { tracker.removeCallbacks(pollTask); poll() }

  private fun startWatching() {
    watching = true
    lastFeedAt = SystemClock.uptimeMillis()
    main.post { cover.attach() }
  }

  private fun stopWatching() {
    tracker.removeCallbacks(pollTask)
    watching = false
    onScreen = emptyList()
    mute(false)
    main.post { cover.detach() }
  }

  private fun poll() {
    if (!watching) return
    val now = SystemClock.uptimeMillis()
    lastPollAt = now
    val root = rootInActiveWindow
    val app = root?.packageName?.toString()
    val current = Feed.of(app)
    when {
      current != null -> {
        if (current != feed) switchTo(current)
        lastFeedAt = now
        feedWindow = root!!.windowId
        track(root, now)
      }
      app == packageName -> lastFeedAt = now // our own button was just touched
      else -> if (now - lastFeedAt > 150) return stopWatching()
    }
    val waiting = onScreen.any { it.state.verdict == Verdict.PENDING }
    val delay = when {
      now < burstUntil -> 4L
      waiting -> 25L
      else -> 300L
    }
    tracker.postDelayed(pollTask, delay)
  }

  /** Another app's views never match the old ones, so nothing is lost. */
  private fun switchTo(next: Feed) {
    feed = next
    tracked.clear()
    pageHeight = 0
    swipesWithoutReel = 0
    log { "feed ${next.appName}" }
  }

  private fun track(root: AccessibilityNodeInfo, now: Long) {
    val reels = feed.pages(root) ?: return
    if (reels.size == 1) pageHeight = maxOf(pageHeight, reels[0].bounds.height())
    val gap = reels.sumOf { it.bounds.height() } < pageHeight * 0.97f
    val pages = if (!gap) reels else reels + feed.anyPages(root).filter { p ->
      reels.none { Rect.intersects(it.bounds, p.bounds) }
    }
    if (pages.isEmpty()) {
      // Comments, a profile or another tab. Keep the verdicts for when the Reel comes back.
      onScreen = emptyList()
      return publish()
    }
    swipesWithoutReel = 0
    val moving = pages.size > 1 || pages[0].bounds.top != 0
    onScreen = pages.map { p -> match(p, moving, now) }
    // A view that left the screen is reused for another Reel, so its verdict must not outlive it.
    tracked.retainAll { it in onScreen }
    publish() // before anything slow: every millisecond here is a visible part of the next Reel

    // The apps fill in a caption only when its strip near the bottom comes on screen. Asking earlier
    // would stall the cover for nothing.
    val total = onScreen.sumOf { it.bounds.height() }
    if (onScreen.any { (it.state.caption == null || it.labelChanged) && it.bounds.height() > total * 0.85f }) {
      val captions = feed.captions(root)
      for (t in onScreen) {
        val mine = captions.filter { it.top in t.bounds.top until t.bounds.bottom }
        val text = mine.joinToString("\n") { it.text }
        if (text.isEmpty()) continue
        if (t.labelChanged) {
          t.labelChanged = false
          if (t.state.caption != null && t.state.caption != text) reset(t, now)
        }
        if (t.state.caption == null) {
          t.state.caption = text
          log { "caption +${now - touchAt} top=${t.bounds.top}" }
          matcher.find(text, Source.CAPTION)?.let(t.state::flag)
          checkSmart(t.state, SmartText.caption(mine.filter { it.main }.joinToString("\n") { it.text }))
        }
      }
    }
    for (t in onScreen) {
      if (!moving && t.state.settledAt == null) {
        t.state.settledAt = now
        if (feed.readAllWhenStopped || t.label.isEmpty() && t.state.caption == null) readAll(t, now)
      }
      t.state.decide(settings.strictness, now)
      report(t, now)
    }
    capture(root, now)
    publish()
  }

  private fun match(p: Page, moving: Boolean, now: Long): Tracked {
    val known = tracked.firstOrNull { it.node == p.node }
    val t = known ?: Tracked(p.node, p.label, ReelState(now)).also { tracked += it; judgeLabel(it); log { "page +${now - touchAt} top=${p.bounds.top}" } }
    if (known != null) {
      val dt = now - t.seenAt
      if (dt > 0) {
        t.topSpeed = if (dt <= 100) (p.bounds.top - t.bounds.top).toFloat() / dt else 0f
        t.bottomSpeed = if (dt <= 100) (p.bounds.bottom - t.bounds.bottom).toFloat() / dt else 0f
      }
      if (t.label != p.label) {
        t.label = p.label
        if (moving) reset(t, now) else t.labelChanged = true // pausing may reword the label; the caption decides
      }
    }
    else if (moving && touchAt > 0 && now - touchAt in 1..400) {
      // First sight of the next Reel: its speed so far is the distance covered since the finger landed.
      t.topSpeed = -p.bounds.height().toFloat() / (now - touchAt)
      t.bottomSpeed = -t.topSpeed
    }
    t.bounds = p.bounds
    t.seenAt = now
    return t
  }

  private fun reset(t: Tracked, now: Long) {
    t.state = ReelState(now); t.reported = Verdict.PENDING; t.countedHidden = false; t.labelChanged = false
    judgeLabel(t)
  }

  /** The label is "Reel by <author>…" in Instagram's language. */
  private fun judgeLabel(t: Tracked) {
    val handles = t.label.split(' ').filter { it.isNotBlank() }.joinToString(" ") { "@" + it.trim('.', ',', '…') }
    matcher.find(handles, Source.CAPTION)?.let(t.state::flag)
  }

  private fun report(t: Tracked, now: Long) {
    val v = t.state.verdict
    if (v == t.reported) return
    val hide = (v == Verdict.SPOILER || v == Verdict.UNREADABLE) && !t.countedHidden
    store.count(checked = if (t.reported == Verdict.PENDING) 1 else 0, hidden = if (hide) 1 else 0)
    if (hide) t.countedHidden = true
    log { "verdict ${t.reported} -> $v +${now - touchAt} afterSettle=${t.state.settledAt?.let { now - it }} term=${t.state.match?.term}" }
    t.reported = v
  }

  private fun capture(root: AccessibilityNodeInfo, now: Long) {
    if (captureBusy && now - captureStartedAt < 3000) return
    // The next Reel is checked just before it stops, when only its caption strip is still off screen.
    val t = onScreen.maxByOrNull { it.bounds.height() } ?: return
    if (t.bounds.height() < onScreen.sumOf { it.bounds.height() } * 0.85f) return
    val state = t.state
    if (onScreen.size > 1 && state.verdict != Verdict.PENDING) return
    if (!state.wantsVideoCheck(settings.strictness, now) || now - captureStartedAt < ReelState.MIN_CAPTURE_GAP_MS) return
    captureBusy = true
    captureStartedAt = now
    state.captureStarted(now)
    reader.read(root.windowId, Rect(t.bounds), feed.crop, SystemClock::uptimeMillis) { result -> tracker.post {
      captureBusy = false
      if (result == null) state.videoFailed()
      else {
        log { "video ${result.timing} readable=${result.readable} +${SystemClock.uptimeMillis() - touchAt} text=${result.text.replace('\n', '|').take(160)}" }
        if (result.cyrillic.isNotEmpty()) log { "video cyrillic=${result.cyrillic.replace('\n', '|').take(160)}" }
        state.videoRead(result.readable)
        // Both readings go to the word list: the Cyrillic one only adds text, so it can only hide more.
        matcher.find(result.text + "\n" + result.cyrillic, Source.VIDEO)?.let(state::flag)
        checkSmart(state, SmartText.video(result.forModel))
      }
      if (watching) pollNow()
    } }
  }

  /**
   * Waits for the result only when there is no caption: TikTok's caption, author and tag are known before
   * the video stops, so its full read (0.3-0.7 s) only adds the sound's name and may hide it a moment later.
   */
  private fun readAll(t: Tracked, now: Long) {
    val state = t.state
    val node = t.node
    val wait = state.caption == null
    if (wait) state.checkStarted(now)
    pageReader.execute {
      val text = runCatching { allText(node) }.getOrDefault("")
      tracker.post {
        if (wait) state.checkDone()
        log { "all text in ${SystemClock.uptimeMillis() - now} ms: ${text.replace('\n', '|').take(200)}" }
        if (state.caption == null) state.caption = text
        matcher.find(text, Source.CAPTION)?.let(state::flag)
        if (watching) pollNow()
      }
    }
  }

  /** Only for what the word list let through: the model can hide more Reels, never show one. */
  private fun checkSmart(state: ReelState, text: String?) {
    if (text == null || !settings.smartActive || state.verdict == Verdict.SPOILER || state.verdict == Verdict.REVEALED) return
    state.checkStarted(SystemClock.uptimeMillis())
    smart.score(text) { p ->
      tracker.post {
        state.checkDone()
        if (p != null && p >= SmartCheck.CUTOFF && settings.smartActive) state.flag(Match(Presets.marvel, "smart %.2f".format(p), smart = true))
        if (watching) pollNow()
      }
    }
  }

  private fun publish() {
    val screen = onScreen.maxOfOrNull { it.bounds.bottom } ?: 0
    val strips = onScreen.filter { it.state.isCovered(settings.strictness) }.map { t ->
      // The cover reaches the screen a few frames after the position was read, so it reaches ahead of the
      // Reel. Covering a bit of the previous Reel is harmless; showing a bit of the next one isn't.
      val moving = onScreen.size > 1
      val ahead = (screen * MIN_LEAD).toInt()
      val top = if (moving && t.bounds.top > 0) (t.bounds.top - ahead + minOf(0f, t.topSpeed * LEAD_MS)).toInt().coerceAtLeast(0) else t.bounds.top
      val bottom = if (moving && t.bounds.top == 0) (t.bounds.bottom + ahead + maxOf(0f, t.bottomSpeed * LEAD_MS)).toInt().coerceAtMost(screen) else t.bounds.bottom
      when (t.state.verdict) {
        Verdict.SPOILER -> Strip(top, bottom, getString(R.string.possible_spoiler), t.state.match?.let { if (it.smart) getString(R.string.smart_hit) else it.topic.name })
        Verdict.UNREADABLE -> Strip(top, bottom, getString(R.string.unreadable), getString(R.string.unreadable_detail))
        else -> Strip(top, bottom)
      }
    }
    val judged = onScreen.singleOrNull()?.takeIf {
      it.bounds.top == 0 && (it.state.verdict == Verdict.SPOILER || it.state.verdict == Verdict.UNREADABLE)
    } != null
    mute(judged)
    main.post { cover.draw(strips, button = judged) }
  }

  private fun reveal() {
    val state = onScreen.singleOrNull()?.state ?: return
    var shown = false
    fun show(still: Bitmap?) {
      if (shown) return
      shown = true
      main.post { cover.dissolve(still) }
      state.reveal()
      publish()
    }
    if (settings.cover == CoverStyle.BLACK) return show(null)
    val start = SystemClock.uptimeMillis()
    reader.blurred(feedWindow) { still -> tracker.post {
      log { "still ${still?.width}x${still?.height} in ${SystemClock.uptimeMillis() - start} ms late=$shown" }
      show(still)
    } }
    tracker.postDelayed({ show(null) }, 450) // the effect is never worth a longer wait
  }

  private fun mute(on: Boolean) {
    if (on == store.mutedByApp) return
    if (on && audio.isStreamMute(AudioManager.STREAM_MUSIC)) return // already silent by the user's choice
    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
    store.mutedByApp = on
  }

  /** An app update could rename what we look for. Say so instead of silently letting everything through. */
  private fun noteReelSwipe() {
    if (++swipesWithoutReel < 25 || warned) return // one swipe sends about three events
    warned = true
    val name = feed.appName
    main.post { Toast.makeText(this, getString(R.string.cannot_read_reels, name), Toast.LENGTH_LONG).show() }
  }

  private inline fun log(message: () -> String) { if (debug) Log.d("Antispoiler", message()) }

  private companion object { const val LEAD_MS = 120f; const val MIN_LEAD = 0.25f }

  override fun onInterrupt() {}

  override fun onDestroy() {
    if (::tracker.isInitialized) {
      scope.cancel()
      mute(false)
      cover.detach()
      reader.close()
      pageReader.shutdownNow()
      smart.close()
      tracker.looper.quitSafely()
    }
    super.onDestroy()
  }
}
