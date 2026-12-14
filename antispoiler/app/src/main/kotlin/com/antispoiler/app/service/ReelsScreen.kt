package com.antispoiler.app.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

const val INSTAGRAM = "com.instagram.android"

class Page(val node: AccessibilityNodeInfo, val label: String, val bounds: Rect)

/**
 * Reads Instagram's Reels viewer. Looks views up by ID instead of walking the tree: a walk takes up to
 * half a second during a swipe, and a lookup about 5 ms. See FINDINGS.md.
 */
object ReelsScreen {
  private const val ID = "$INSTAGRAM:id/"
  private const val PAGE = ID + "clips_media_component"
  private const val PAGER = ID + "clips_viewer_view_pager"
  private const val COMMENT_BOX = ID + "layout_comment_thread_edittext_multiline"
  private const val CAPTION = ID + "clips_caption_component"

  /** Null means "ask again": mid-swipe Instagram briefly reports pages with empty bounds. */
  fun pages(root: AccessibilityNodeInfo): List<Page>? {
    val nodes = root.findAccessibilityNodeInfosByViewId(PAGE)
    val pages = nodes.map { n -> Page(n, n.contentDescription?.toString().orEmpty(), Rect().also(n::getBoundsInScreen)) }
      .filter { !it.bounds.isEmpty }
    return if (pages.isEmpty() && nodes.isNotEmpty()) null else pages
  }

  /**
   * Whatever fills the pager, including photo posts and "Suggested for you", which lack the usual Reel
   * view. Empty while comments are open, because the Reel underneath is then only resized.
   */
  fun anyPages(root: AccessibilityNodeInfo): List<Page> {
    if (root.findAccessibilityNodeInfosByViewId(COMMENT_BOX).isNotEmpty()) return emptyList()
    val list = root.findAccessibilityNodeInfosByViewId(PAGER).firstOrNull()?.getChild(0) ?: return emptyList()
    return (0 until list.childCount).mapNotNull { list.getChild(it) }
      .map { n -> Page(n, "", Rect().also(n::getBoundsInScreen)) }.filter { !it.bounds.isEmpty }
  }

  /** Caption text per page. A caption belongs to the page whose area contains its top edge. */
  fun captions(root: AccessibilityNodeInfo): List<Pair<Int, String>> =
    root.findAccessibilityNodeInfosByViewId(CAPTION).mapNotNull { n ->
      val text = text(n).trim()
      if (text.isEmpty()) null else Rect().also(n::getBoundsInScreen).top to text
    }

  /** All text on a page without the usual caption view, such as a photo post. Slow, so only once it has stopped. */
  fun allText(page: AccessibilityNodeInfo): String {
    val found = LinkedHashSet<String>()
    val queue = ArrayDeque(listOf(page))
    var visited = 0
    while (queue.isNotEmpty() && visited++ < 150) {
      val n = queue.removeFirst()
      listOf(n.text, n.contentDescription).forEach { if (!it.isNullOrBlank()) found += it.toString() }
      for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
    }
    return found.joinToString("\n")
  }

  private fun text(n: AccessibilityNodeInfo): String {
    val own = (n.contentDescription ?: n.text)?.toString().orEmpty()
    if (own.isNotBlank()) return own
    return (0 until n.childCount).mapNotNull { n.getChild(it) }.map(::text).filter { it.isNotBlank() }.joinToString(" ")
  }
}
