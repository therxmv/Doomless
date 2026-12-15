package com.therxmv.doomless.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.therxmv.doomless.ocr.CyrillicReader
import com.therxmv.doomless.ocr.gpuScaled
import java.util.concurrent.Executors

/**
 * [text] is what ML Kit read, and [cyrillic] the lines it misread that the Cyrillic reader could read again.
 * [forModel] is [text] with those lines replaced, for the Smart check.
 */
class VideoText(val text: String, val cyrillic: String, val forModel: String, val readable: Boolean, val timing: String)

/** Captures the feed app's window, without our cover in it, and reads its text on the device: Latin, then Cyrillic. */
class VideoTextReader(private val service: AccessibilityService, log: (String) -> Unit) {
  // Its own thread, so the cover keeps following the Reel while a capture is processed.
  private val executor = Executors.newSingleThreadExecutor()
  private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  private val cyrillic = CyrillicReader(service, log)

  /** The first recognition loads the model, and the first blurred picture is slow too, so do both before it matters. */
  fun warmUp() {
    recognizer.process(InputImage.fromBitmap(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), 0))
    executor.execute { blur(scaled(Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888), Rect(0, 0, 1080, 2400), 67, 150)) }
    executor.execute { cyrillic.load() }
  }

  fun close() { recognizer.close(); executor.execute { cyrillic.close() }; executor.shutdown() }

  /** [done] is called on this reader's own thread. */
  fun read(windowId: Int, page: Rect, crop: Crop, now: () -> Long, done: (VideoText?) -> Unit) {
    val start = now()
    service.takeScreenshotOfWindow(windowId, executor, object : AccessibilityService.TakeScreenshotCallback {
      override fun onFailure(errorCode: Int) = done(null)

      override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
        val captured = now()
        // The full picture stays open until the Cyrillic lines are cut out of it.
        val buffer = shot.hardwareBuffer
        val full = runCatching { Bitmap.wrapHardwareBuffer(buffer, shot.colorSpace) }.getOrNull()
        val area = full?.let { area(it, page, crop) }
        val small = area?.let { runCatching { scaled(full, it, (it.width() * scale(it)).toInt(), (it.height() * scale(it)).toInt()) }.getOrNull() }
        if (full == null || area == null || small == null) { buffer.close(); return done(null) }
        val shrunk = now()
        recognizer.process(InputImage.fromBitmap(small, 0)).addOnCompleteListener(executor) { task ->
          val latin = now()
          val r = if (task.isSuccessful) task.result else null
          // The header ("Reels / Friends", "For You") and the counters on the right are always readable, so they prove nothing.
          val inVideo = r?.textBlocks.orEmpty().flatMap { it.lines }.filter { line ->
            val box = line.boundingBox ?: return@filter false
            box.centerY() > small.height * crop.header && box.left < small.width * 0.85f
          }
          val again = try { cyrillic.reread(inVideo, full, area, scale(area)) } finally { buffer.close() }
          done(r?.let {
            VideoText(
              r.text, again.lines.values.joinToString("\n") { it.text }, again.replace(r),
              inVideo.sumOf { l -> l.text.count(Char::isLetter) } >= 6,
              "capture=${captured - start} shrink=${shrunk - captured} read=${latin - shrunk} " +
                "cyrillic=${now() - latin}ms (crop ${again.cropMs}, model ${again.modelMs}) ${again.lines.size}/${again.tried} lines [${again.notes}]",
            )
          })
        }
      }
    })
  }

  /** A small, strongly blurred picture of the whole window, without our cover. [done] gets null if Android refuses. */
  fun blurred(windowId: Int, done: (Bitmap?) -> Unit) {
    service.takeScreenshotOfWindow(windowId, executor, object : AccessibilityService.TakeScreenshotCallback {
      override fun onFailure(errorCode: Int) = done(null)
      override fun onSuccess(shot: AccessibilityService.ScreenshotResult) = done(runCatching {
        shot.hardwareBuffer.use { b ->
          Bitmap.wrapHardwareBuffer(b, shot.colorSpace)?.let { full ->
            scaled(full, Rect(0, 0, full.width, full.height), full.width / SHRINK, full.height / SHRINK).also(::blur)
          }
        }
      }.getOrNull())
    })
  }

  /** Three passes of averaging neighbours look like a real blur. On this small picture that takes a few milliseconds. */
  private fun blur(b: Bitmap) {
    val w = b.width
    val h = b.height
    var from = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
    var to = IntArray(w * h)
    fun pass(lines: Int, length: Int, line: Int, step: Int) {
      for (l in 0 until lines) for (i in 0 until length) {
        var red = 0; var green = 0; var blue = 0
        for (o in -BLUR..BLUR) {
          val p = from[l * line + (i + o).coerceIn(0, length - 1) * step]
          red += p shr 16 and 255; green += p shr 8 and 255; blue += p and 255
        }
        val n = 2 * BLUR + 1
        to[l * line + i * step] = (255 shl 24) or (red / n shl 16) or (green / n shl 8) or (blue / n)
      }
      from = to.also { to = from }
    }
    repeat(3) { pass(h, w, w, 1); pass(w, h, 1, w) }
    b.setPixels(from, 0, w, 0, 0, w, h)
  }

  /**
   * Leaves out the status bar, the app's tabs and the caption. Android runs this service on the slower CPU cores,
   * and each extra line of text costs time. Keeps the full width: memes often fill it edge to edge.
   */
  private fun area(full: Bitmap, page: Rect, crop: Crop): Rect? {
    val area = Rect(
      page.left, page.top + (page.height() * crop.top).toInt(),
      page.right, page.bottom - (page.height() * crop.bottom).toInt(),
    )
    return area.takeIf { it.intersect(0, 0, full.width, full.height) }
  }

  /** ML Kit reads a copy at most [TARGET_WIDTH] wide. */
  private fun scale(area: Rect) = minOf(1f, TARGET_WIDTH / area.width())

  private fun scaled(full: Bitmap, area: Rect, w: Int, h: Int) = gpuScaled(full, area, w, h, mutable = true)

  private companion object {
    const val TARGET_WIDTH = 560f
    /** Together these look like the cover's own blur; see Cover.BLUR_RADIUS. */
    const val SHRINK = 16
    const val BLUR = 4
  }
}
