package com.therxmv.doomless.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

class VideoText(val text: String, val readable: Boolean, val timing: String)

/** Captures the feed app's window, without our cover in it, and reads Latin text on the device. */
class VideoTextReader(private val service: AccessibilityService) {
  // Its own thread, so the cover keeps following the Reel while a capture is processed.
  private val executor = Executors.newSingleThreadExecutor()
  private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

  /** The first recognition loads the model, and the first blurred picture is slow too, so do both before it matters. */
  fun warmUp() {
    recognizer.process(InputImage.fromBitmap(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), 0))
    executor.execute { blur(scaled(Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888), Rect(0, 0, 1080, 2400), 67, 150)) }
  }

  fun close() { recognizer.close(); executor.shutdown() }

  /** [done] is called on this reader's own thread. */
  fun read(windowId: Int, page: Rect, crop: Crop, now: () -> Long, done: (VideoText?) -> Unit) {
    val start = now()
    service.takeScreenshotOfWindow(windowId, executor, object : AccessibilityService.TakeScreenshotCallback {
      override fun onFailure(errorCode: Int) = done(null)

      override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
        val captured = now()
        val small = runCatching { shot.hardwareBuffer.use { b -> Bitmap.wrapHardwareBuffer(b, shot.colorSpace)?.let { shrink(it, page, crop) } } }
          .getOrNull() ?: return done(null)
        val shrunk = now()
        recognizer.process(InputImage.fromBitmap(small, 0)).addOnCompleteListener(executor) { task ->
          val result = if (task.isSuccessful) task.result else null
          done(result?.let { r ->
            // The header ("Reels / Friends", "For You") and the counters on the right are always readable, so they prove nothing.
            val inVideo = r.textBlocks.flatMap { it.lines }.filter { line ->
              val box = line.boundingBox ?: return@filter false
              box.centerY() > small.height * crop.header && box.left < small.width * 0.85f
            }
            VideoText(r.text, inVideo.sumOf { l -> l.text.count(Char::isLetter) } >= 6,
              "capture=${captured - start} shrink=${shrunk - captured} read=${now() - shrunk}")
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

  private fun shrink(full: Bitmap, page: Rect, crop: Crop): Bitmap? {
    // Leave out the status bar, the app's tabs and the caption. Android runs this service on the slower CPU cores,
    // and each extra line of text costs time. Keep the full width: memes often fill it edge to edge.
    val area = Rect(
      page.left, page.top + (page.height() * crop.top).toInt(),
      page.right, page.bottom - (page.height() * crop.bottom).toInt(),
    )
    if (!area.intersect(0, 0, full.width, full.height)) return null
    val scale = minOf(1f, TARGET_WIDTH / area.width())
    return scaled(full, area, (area.width() * scale).toInt(), (area.height() * scale).toInt())
  }

  private fun scaled(full: Bitmap, area: Rect, w: Int, h: Int): Bitmap {
    // Let the GPU scale it, then copy only the small result into normal memory.
    val picture = Picture()
    picture.beginRecording(w, h).drawBitmap(full, area, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
    picture.endRecording()
    return Bitmap.createBitmap(picture, w, h, Bitmap.Config.HARDWARE).copy(Bitmap.Config.ARGB_8888, true)
  }

  private companion object {
    const val TARGET_WIDTH = 560f
    /** Together these look like the cover's own blur; see Cover.BLUR_RADIUS. */
    const val SHRINK = 16
    const val BLUR = 4
  }
}
