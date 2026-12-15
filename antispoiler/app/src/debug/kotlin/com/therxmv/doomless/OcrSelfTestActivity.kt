package com.therxmv.doomless

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.therxmv.doomless.match.Presets
import com.therxmv.doomless.match.Source
import com.therxmv.doomless.match.Strictness
import com.therxmv.doomless.match.TopicMatcher
import com.therxmv.doomless.ocr.CyrillicReader
import com.therxmv.doomless.ocr.gpuScaled
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Test builds only. Reads the pictures from ocr/eslav.py the way the service reads a video: ML Kit finds and reads
 * the lines, the Cyrillic reader reads again those that look misread. Logs under OcrSelfTest:
 * adb shell am start -n com.therxmv.doomless/.OcrSelfTestActivity
 */
class OcrSelfTestActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    thread { runOcrSelfTest(this, intent); runOnUiThread { finish() } }
  }
}

/**
 * The same test without a screen of its own, so the app stays in the background like the service, with Instagram or TikTok
 * playing in front: adb shell am broadcast -n com.therxmv.doomless/.OcrSelfTestReceiver --ei threads 2 --ei rounds 3
 */
class OcrSelfTestReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    thread { runOcrSelfTest(context, intent); pending.finish() }
  }
}

private const val TAG = "OcrSelfTest"

private fun runOcrSelfTest(context: Context, intent: Intent) = runCatching { test(context, intent) }.onFailure { Log.e(TAG, "failed", it) }

private fun test(context: Context, intent: Intent) {
  val expected = context.assets.open("ocr/selftest.tsv").bufferedReader().readLines().filter { it.isNotBlank() }.map { it.split('\t') }
  // --ei threads N tries another thread count; --ei rounds N reads the pictures N times.
  val threads = intent.getIntExtra("threads", 0)
  val reader = if (threads > 0) CyrillicReader(context, { Log.i(TAG, it) }, threads) else CyrillicReader(context, { Log.i(TAG, it) })
  reader.load()
  val latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  Tasks.await(latin.process(InputImage.fromBitmap(android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888), 0)))
  val matcher = TopicMatcher(listOf(Presets.marvel), Strictness.STRICT)
  var found = 0; var exact = 0; var wrong = 0; var chars = 0; var tried = 0; var read = 0
  val latinMs = ArrayList<Long>(); val cyrillicMs = ArrayList<Long>()
  val rounds = intent.getIntExtra("rounds", 1)
  for (round in 1..rounds) for ((file, rows) in expected.groupBy { it[0] }) {
    val full = context.assets.open("ocr/$file").use(BitmapFactory::decodeStream)
    val area = Rect(0, 0, full.width, full.height)
    val scale = 560f / full.width
    val small = gpuScaled(full, area, 560, (full.height * scale).toInt())
    val t0 = SystemClock.uptimeMillis()
    val r = Tasks.await(latin.process(InputImage.fromBitmap(small, 0)))
    val t1 = SystemClock.uptimeMillis()
    val lines = r.textBlocks.flatMap { it.lines }
    val again = reader.reread(lines, full, area, scale)
    val t2 = SystemClock.uptimeMillis()
    latinMs += t1 - t0; cyrillicMs += t2 - t1; tried += again.tried; read += again.lines.size
    for (l in lines) Log.i(TAG, "$file mlkit=${l.text} box=${l.boundingBox?.toShortString()} again=${again.lines[l]?.let { "${it.text} (%.2f)".format(Locale.ROOT, it.confidence) }}")
    val texts = lines.map { again.lines[it]?.text ?: it.text }
    for (row in rows) {
      val want = row[1]
      val best = texts.minByOrNull { edits(it, want) }
      val d = best?.let { edits(it, want) } ?: want.length
      if (d <= want.length / 2) found++
      if (d == 0) exact++
      wrong += d; chars += want.length
      Log.i(TAG, "$file want=$want got=$best edits=$d")
    }
    Log.i(TAG, "$file latin=${t1 - t0}ms cyrillic=${t2 - t1}ms (crop ${again.cropMs}, model ${again.modelMs}) ${again.lines.size}/${again.tried} lines " +
      "match=${matcher.find(r.text + "\n" + again.lines.values.joinToString("\n") { it.text }, Source.VIDEO)?.term} " +
      "matchLatinOnly=${matcher.find(r.text, Source.VIDEO)?.term}")
  }
  Log.i(TAG, String.format(Locale.ROOT, "DONE lines=%d found=%d exact=%d wrong=%d/%d chars (%.1f%%) reread=%d/%d latin=%s ms cyrillic=%s ms",
    expected.size, found, exact, wrong, chars, 100f * wrong / chars, read, tried, latinMs, cyrillicMs))
  latin.close(); reader.close()
}

private fun edits(a: String, b: String): Int {
    val row = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
      var prev = row[0]; row[0] = i
      for (j in 1..b.length) { val keep = row[j]; row[j] = minOf(row[j] + 1, row[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = keep }
    }
  return row[b.length]
}
