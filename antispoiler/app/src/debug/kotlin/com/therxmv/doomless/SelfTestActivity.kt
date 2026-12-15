package com.therxmv.doomless

import android.app.Activity
import android.os.Bundle
import android.util.Log
import com.therxmv.doomless.smart.SmartCheck
import java.util.Locale
import kotlin.math.abs

/** Scores the test texts on the phone and compares them with the Mac's scores from classifier/export_app.py. */
class SelfTestActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val rows = assets.open("smart/selftest.tsv").bufferedReader().readLines().map { it.split('\t', limit = 2) }
    val smart = SmartCheck(this) { if ("loaded" in it || "failed" in it) Log.i(TAG, it) }
    smart.load()
    var worst = 0f
    var flipped = 0
    var missing = 0
    val times = ArrayList<Double>()
    var last = 0L
    rows.forEachIndexed { i, (want, text) ->
      smart.score(text) { p ->
        val now = System.nanoTime()
        if (i > 0) times += (now - last) / 1e6
        last = now
        if (p == null) missing++ else {
          val diff = abs(p - want.toFloat())
          if (diff > 0.02f) Log.i(TAG, "differs want=$want got=$p ${text.take(70)}")
          worst = maxOf(worst, diff)
          if ((p >= SmartCheck.CUTOFF) != (want.toFloat() >= SmartCheck.CUTOFF)) flipped++
        }
        if (i == rows.lastIndex) {
          times.sort()
          Log.i(TAG, String.format(Locale.ROOT, "DONE texts=%d missing=%d flipped=%d worst=%.4f median=%.1fms p95=%.1fms max=%.1fms",
            rows.size, missing, flipped, worst, times[times.size / 2], times[times.size * 95 / 100], times.last()))
          smart.close()
          runOnUiThread { finish() }
        }
      }
    }
  }

  private companion object { const val TAG = "SmartSelfTest" }
}
