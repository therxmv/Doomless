package com.therxmv.doomless

import android.app.Activity
import android.graphics.*
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import com.therxmv.doomless.service.Dust

/** Test builds only. Shows the reveal effect over a sample picture: `--ef at 0.4` freezes it at that second, without it loops. */
class DustPreviewActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.setDecorFitsSystemWindows(false)
    val at = intent.getFloatExtra("at", -1f)
    val black = intent.getBooleanExtra("black", false)
    setContentView(object : View(this) {
      val d = resources.displayMetrics.density
      val start = SystemClock.uptimeMillis()
      var dust: Dust? = null
      val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
      fun scene(c: Canvas, soft: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG); if (soft) p.maskFilter = BlurMaskFilter(60 * d, BlurMaskFilter.Blur.NORMAL)
        c.drawColor(Color.rgb(96, 92, 88))
        for ((i, col) in listOf(0xFFB5532D, 0xFF2F6E9E, 0xFFD9B44A, 0xFF3E7D4F, 0xFFE8E3DA, 0xFF7A2F5B).withIndex()) {
          p.color = col.toInt(); c.drawCircle(width * (0.15f + 0.35f * (i % 3)), height * (0.18f + 0.14f * i), width * 0.24f, p)
        }
        if (!soft) { text.color = Color.WHITE; text.textSize = 30 * d; c.drawText("The Reel underneath", width / 2f, height * 0.3f, text) }
      }
      override fun onDraw(c: Canvas) {
        scene(c, false)
        val origin = PointF(width / 2f, height / 2f + 96 * d)
        val cover = dust ?: Dust(width, height, origin, d) { k ->
          k.save(); k.clipRect(0f, 0f, width.toFloat(), height * 0.92f)
          if (black) k.drawColor(Color.rgb(17, 19, 24)) else { scene(k, true); k.drawColor(Color.argb(110, 17, 19, 24)) }
          text.color = Color.WHITE; text.textSize = 22 * d; k.drawText("Possible spoiler", width / 2f, height / 2f - 40 * d, text)
          k.drawRoundRect(origin.x - 74 * d, origin.y - 24 * d, origin.x + 74 * d, origin.y + 24 * d, 28 * d, 28 * d, Paint().apply { color = Color.WHITE })
          text.color = Color.BLACK; text.textSize = 16 * d; k.drawText("Show anyway", origin.x, origin.y + 6 * d, text)
          k.restore()
        }.also { dust = it }
        cover.draw(c, if (at >= 0) at else (SystemClock.uptimeMillis() - start) % 2600 / 1000f)
        if (at < 0) postInvalidateOnAnimation()
      }
    })
  }
}
