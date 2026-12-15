package com.therxmv.doomless.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.Rect
import android.os.SystemClock
import com.google.mlkit.vision.text.Text
import java.nio.FloatBuffer
import java.nio.channels.FileChannel

/**
 * Reads lines of Cyrillic text that ML Kit's Latin reader found but misread, with PaddleOCR's eslav model
 * (Russian, Ukrainian, Belarusian; see ocr/eslav.py). ML Kit still finds the lines: this only reads them again.
 * Not thread-safe: the caller's single thread (the video text reader's) does all the work.
 */
class CyrillicReader(
  private val context: Context,
  private val log: (String) -> Unit,
  private val threads: Int = THREADS,
  private val modelAsset: String = MODEL,
) {
  private class Model(val session: OrtSession, val alphabet: List<String>)

  private var model: Model? = null
  private var failed = false
  private var cropMs = 0L
  private var modelMs = 0L

  /** About 8 MB, read in place from the APK. Loading takes a moment, so do it before the first video. */
  fun load() {
    if (model != null || failed) return
    model = runCatching {
      val start = SystemClock.uptimeMillis()
      val assets = context.assets
      val alphabet = assets.open("ocr/eslav_dict.txt").bufferedReader().readLines().filter { it.isNotEmpty() }
      val bytes = assets.openFd(modelAsset).use { fd ->
        fd.createInputStream().channel.use { it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
      }
      val session = OrtSession.SessionOptions().use { o ->
        o.setIntraOpNumThreads(threads)
        OrtEnvironment.getEnvironment().createSession(bytes, o)
      }
      Model(session, alphabet).also { m ->
        run(m, Bitmap.createBitmap(Ocr.MIN_WIDTH, Ocr.HEIGHT, Bitmap.Config.ARGB_8888))
        log("cyrillic reader loaded in ${SystemClock.uptimeMillis() - start} ms")
      }
    }.onFailure { failed = true; log("cyrillic reader failed to load: $it") }.getOrNull()
  }

  fun close() { model?.session?.close(); model = null }

  /** [lines] read again as Cyrillic, out of [tried] that looked like misread Cyrillic; time spent cutting lines out and in the model. */
  class Reread(val lines: Map<Text.Line, Ocr.Read>, val tried: Int, val cropMs: Long, val modelMs: Long, val notes: String = "") {
    /** ML Kit's text with the lines read again replaced. */
    fun replace(r: Text): String = r.textBlocks.joinToString("\n") { b -> b.lines.joinToString("\n") { l -> lines[l]?.text ?: l.text } }
  }

  /**
   * Reads again those of ML Kit's [lines] that may be misread Cyrillic ([Ocr.mayBeCyrillic]), at most [MAX_LINES].
   * ML Kit read a copy of [area] of [full] scaled by [scale], so its boxes are mapped back to [full] for a sharper picture.
   */
  fun reread(lines: List<Text.Line>, full: Bitmap, area: Rect, scale: Float): Reread {
    val tried = lines.filter { Ocr.mayBeCyrillic(it.text) }.take(MAX_LINES)
    val read = HashMap<Text.Line, Ocr.Read>()
    cropMs = 0; modelMs = 0
    for (line in tried) {
      val b = line.boundingBox ?: continue
      val box = Rect(
        area.left + (b.left / scale).toInt(), area.top + (b.top / scale).toInt(),
        area.left + (b.right / scale).toInt(), area.top + (b.bottom / scale).toInt(),
      )
      read(full, box)?.let { read[line] = it }
    }
    // For the debug log: ML Kit's confidence for each line tried, and whether it turned out to be Cyrillic.
    val notes = tried.joinToString(" ") { l -> String.format(java.util.Locale.ROOT, "%.2f%s%s", l.confidence, l.recognizedLanguage, if (l in read) "+" else "-") }
    return Reread(read, tried.size, cropMs, modelMs, notes)
  }

  /**
   * Reads [box] of [full] again. [full] may be a hardware bitmap: the line is cut out and scaled on the GPU.
   * Returns null when the model isn't available or reads no Cyrillic.
   */
  fun read(full: Bitmap, box: Rect): Ocr.Read? {
    val m = model ?: return null
    // Room around the box: ML Kit's boxes hug the letters and sometimes miss the first one; Paddle's detector leaves a margin.
    val padX = box.height() * PAD_X
    val padY = box.height() * PAD_Y
    val area = Rect((box.left - padX).toInt(), (box.top - padY).toInt(), (box.right + padX).toInt(), (box.bottom + padY).toInt())
    if (!area.intersect(0, 0, full.width, full.height) || area.height() < MIN_LINE_HEIGHT) return null
    return runCatching {
      val t0 = SystemClock.uptimeMillis()
      val line = gpuScaled(full, area, Ocr.width(area.width(), area.height()), Ocr.HEIGHT)
      val t1 = SystemClock.uptimeMillis()
      run(m, line).also { cropMs += t1 - t0; modelMs += SystemClock.uptimeMillis() - t1 }
    }.onFailure { log("cyrillic reader failed: $it") }.getOrNull()
      ?.takeIf { Ocr.mostlyCyrillic(it.text) && it.confidence >= MIN_CONFIDENCE }
  }

  private fun run(m: Model, line: Bitmap): Ocr.Read {
    val w = line.width
    val pixels = IntArray(w * Ocr.HEIGHT).also { line.getPixels(it, 0, w, 0, 0, w, Ocr.HEIGHT) }
    val (x, padded) = Ocr.input(pixels, w)
    val env = OrtEnvironment.getEnvironment()
    return OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, 3, Ocr.HEIGHT.toLong(), padded.toLong())).use { input ->
      m.session.run(mapOf(m.session.inputNames.first() to input)).use { r ->
        val out = r[0] as OnnxTensor
        val (_, steps, classes) = out.info.shape.map { it.toInt() }
        val probs = FloatArray(steps * classes).also { out.floatBuffer.get(it) }
        Ocr.decode(probs, steps, classes, m.alphabet).let { Ocr.Read(Ocr.tidy(it.text), it.confidence) }
      }
    }
  }

  companion object {
    /**
     * Pixel 8, ms per line in the background with Instagram playing, as the service runs: 1 thread 149-153, 2: 77-86,
     * 3: 65-93, 4: 69-99, 6: 116-135. In front, 4 threads were twice as fast (34 ms), but the service never is in front.
     * ORT's XNNPACK was no faster.
     */
    private const val THREADS = 2
    private const val MODEL = "ocr/eslav_rec.onnx"
    /** Each line takes tens of milliseconds on the slower cores. */
    const val MAX_LINES = 6
    /** Below this the line is too small to read; ML Kit's tiny boxes are mostly icons and counters. */
    private const val MIN_LINE_HEIGHT = 12
    /** Margins as a share of the line's height; chosen on the self-test pictures (OcrSelfTestActivity). */
    private const val PAD_X = 0.6f
    private const val PAD_Y = 0.2f
    /** Mean letter probability. Lines read right on the Mac scored 0.83-0.99. */
    const val MIN_CONFIDENCE = 0.6f
  }
}

/** Lets the GPU cut out and scale [area] of [full], then copies only the small result into normal memory. */
internal fun gpuScaled(full: Bitmap, area: Rect, w: Int, h: Int, mutable: Boolean = false): Bitmap {
  val picture = Picture()
  picture.beginRecording(w, h).drawBitmap(full, area, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
  picture.endRecording()
  return Bitmap.createBitmap(picture, w, h, Bitmap.Config.HARDWARE).copy(Bitmap.Config.ARGB_8888, mutable)
}
