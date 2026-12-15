package com.therxmv.doomless.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

const val INSTAGRAM = "com.instagram.android"
const val TIKTOK = "com.zhiliaoapp.musically"

class Page(val node: AccessibilityNodeInfo, val label: String, val bounds: Rect)

/** [main] is the caption itself, without the author, tag or sound. */
class Caption(val top: Int, val text: String, val main: Boolean)

/**
 * The part of a page to read text from, as shares of its height: [top] and [bottom] are cut off (status bar,
 * tabs, caption), and text above [header] in what is left still belongs to the app.
 */
class Crop(val top: Float, val bottom: Float, val header: Float)

/**
 * A full-screen video feed: Instagram Reels or TikTok. Looks views up by ID instead of walking the tree:
 * a walk takes up to half a second during a swipe, and a lookup about 5 ms. See FINDINGS.md.
 */
sealed class Feed(val app: String, val appName: String) {
  protected val id = "$app:id/"
  protected abstract val pageId: String
  protected abstract val captionIds: List<String>
  protected abstract val mainCaptionId: String
  abstract val crop: Crop

  /** Read every text on a page once it stops, not only the caption. */
  open val readAllWhenStopped = false

  /** Null means "ask again": mid-swipe the app briefly reports pages with empty bounds. */
  fun pages(root: AccessibilityNodeInfo): List<Page>? {
    val nodes = root.findAccessibilityNodeInfosByViewId(pageId)
    val pages = nodes.map { n -> Page(n, label(n), Rect().also(n::getBoundsInScreen)) }.filter { !it.bounds.isEmpty }
    return if (pages.isEmpty() && nodes.isNotEmpty()) null else pages
  }

  protected open fun label(n: AccessibilityNodeInfo) = ""

  /** Whatever else fills the pager, such as photo posts. Empty while comments are open. */
  abstract fun anyPages(root: AccessibilityNodeInfo): List<Page>

  /** Caption texts. A text belongs to the page whose area contains its top edge. */
  fun captions(root: AccessibilityNodeInfo): List<Caption> = captionIds.flatMap { cid ->
    root.findAccessibilityNodeInfosByViewId(id + cid).mapNotNull { n ->
      val text = clean(text(n)).trim()
      if (text.isEmpty()) null else Caption(Rect().also(n::getBoundsInScreen).top, text, cid == mainCaptionId)
    }
  }

  protected open fun clean(text: String) = text

  protected fun children(n: AccessibilityNodeInfo?) =
    if (n == null) emptyList() else (0 until n.childCount).mapNotNull { n.getChild(it) }
      .map { c -> Page(c, "", Rect().also(c::getBoundsInScreen)) }.filter { !it.bounds.isEmpty }

  private fun text(n: AccessibilityNodeInfo): String {
    val own = (n.contentDescription ?: n.text)?.toString().orEmpty()
    if (own.isNotBlank()) return own
    return (0 until n.childCount).mapNotNull { n.getChild(it) }.map(::text).filter { it.isNotBlank() }.joinToString(" ")
  }

  object Instagram : Feed(INSTAGRAM, "Instagram Reels") {
    override val pageId = id + "clips_media_component"
    override val captionIds = listOf("clips_caption_component")
    override val mainCaptionId = "clips_caption_component"
    override val crop = Crop(top = 0.055f, bottom = 0.16f, header = 0.08f) // "Reels / Friends" stays in
    private val pager = id + "clips_viewer_view_pager"
    private val commentBox = id + "layout_comment_thread_edittext_multiline"

    /** "Reel by <author>…" in Instagram's language. */
    override fun label(n: AccessibilityNodeInfo) = n.contentDescription?.toString().orEmpty()

    /** Includes photo posts and "Suggested for you". Empty with comments open: the Reel underneath is only resized. */
    override fun anyPages(root: AccessibilityNodeInfo): List<Page> {
      if (root.findAccessibilityNodeInfosByViewId(commentBox).isNotEmpty()) return emptyList()
      return children(root.findAccessibilityNodeInfosByViewId(pager).firstOrNull()?.getChild(0))
    }
  }

  /** TikTok's For You and Following feeds. Its page has no label; the author, tag and sound are read as text. */
  object TikTok : Feed(TIKTOK, "TikTok") {
    override val pageId = id + "view_rootview"
    override val captionIds = listOf("feed_multi_tag_layout", "title", "desc")
    override val mainCaptionId = "desc"
    // Cuts "Community  Following  For You" and the caption block, which is read as text anyway.
    override val crop = Crop(top = 0.13f, bottom = 0.21f, header = 0f)
    override fun clean(text: String) = tiktokClean(text)
    override val readAllWhenStopped = true
    private val pager = id + "viewpager" // three pagers share this ID; only the feed's is a plain ViewPager

    override fun anyPages(root: AccessibilityNodeInfo) = children(
      root.findAccessibilityNodeInfosByViewId(pager).lastOrNull { it.className?.endsWith(".ViewPager") == true },
    )
  }

  companion object {
    // A getter, not a stored list: Feed is set up before its subclasses, which would still be null here.
    val all get() = listOf(Instagram, TikTok)
    fun of(app: CharSequence?) = all.firstOrNull { it.app == app }
  }
}

/** All text on a page, such as a photo post's. Slow, so only once it has stopped. */
fun allText(page: AccessibilityNodeInfo): String {
  val found = LinkedHashSet<String>()
  val queue = ArrayDeque(listOf(page))
  var visited = 0
  while (queue.isNotEmpty() && visited++ < 200) {
    val n = queue.removeFirst()
    listOf(n.text, n.contentDescription).forEach { if (!it.isNullOrBlank()) found += it.toString() }
    for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
  }
  return found.joinToString("\n")
}

private val MORE = Regex("(\u2060+more)?[\\s\u2060|]*See translation\\s*$|\u2060+more\u2060*\\s*$")

/** TikTok ends a shortened caption with "…more | See translation", joined by invisible word joiners. Keeps the "…", which marks a cut word. */
internal fun tiktokClean(text: String) = MORE.replace(text, "")
