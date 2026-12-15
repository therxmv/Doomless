package com.therxmv.doomless.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.TextView
import com.therxmv.doomless.R
import com.therxmv.doomless.settings.CoverStyle
import java.util.function.Consumer

/** One covered strip of the screen. [title] and [detail] are shown once a Reel has been judged. */
data class Strip(val top: Int, val bottom: Int, val title: String? = null, val detail: String? = null)

/**
 * The windows drawn over Instagram. All calls on the main thread.
 *
 * The cover is one transparent full-screen window that ignores touches, so swipes still reach Instagram.
 * Following a Reel only redraws it, which is faster than moving a window.
 *
 * Blur is Android's own window blur, so the video keeps moving underneath. Android can switch it off at any
 * time, for example in battery saver. The cover is then solid black, never see-through.
 */
class Cover(private val context: Context, private val onTouch: () -> Unit, private val onReveal: () -> Unit) {
  private val wm = context.getSystemService(WindowManager::class.java)
  private val canvasView = CanvasView(context)
  // Only a Dialog's window offers background blur; a plain view added to the window manager doesn't.
  private val dialog = Dialog(context, R.style.CoverWindow).apply {
    setCancelable(false)
    setContentView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    window!!.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    window!!.setDecorFitsSystemWindows(false)
  }
  private val window = dialog.window!!
  private val onBlurAvailable = Consumer<Boolean> { refresh() }
  private val soon = Handler.createAsync(Looper.getMainLooper())
  private var background: Background? = null
  private var restackAttempts = 0
  private var style = CoverStyle.BLUR
  private val touchSentinel = @SuppressLint("ClickableViewAccessibility") object : View(context) {
    override fun onTouchEvent(e: MotionEvent): Boolean {
      if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
        canvasView.hurryDust()
        onTouch()
      }
      return false
    }
  }
  private val revealButton = TextView(context).apply {
    setText(R.string.show_anyway)
    textSize = 16f
    setTextColor(Color.BLACK)
    gravity = Gravity.CENTER
    val d = resources.displayMetrics.density
    setPadding((28 * d).toInt(), (14 * d).toInt(), (28 * d).toInt(), (14 * d).toInt())
    minHeight = (48 * d).toInt()
    background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 28 * d }
    setOnClickListener { if (!asked) { asked = true; onReveal() } }
  }
  private var attached = false
  private var buttonShown = false
  private var buttonAdded = false
  private var asked = false // the button was tapped and the Reel is about to be shown
  private val removeButton = Runnable {
    if (buttonAdded) { buttonAdded = false; wm.removeViewImmediate(revealButton) }
  }

  init {
    // Asked for now, the blur is ready when the window opens. Asked for later, it would first show at full size.
    window.setBackgroundBlurRadius(BLUR_RADIUS)
    window.decorView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
      override fun onViewAttachedToWindow(v: View) { restack(); refresh() }
      override fun onViewDetachedFromWindow(v: View) {}
    })
    window.decorView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> refresh() }
  }

  fun attach() {
    if (attached) return
    attached = true
    window.attributes = params(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.FLAG_NOT_TOUCHABLE)
    restackAttempts = 0
    dialog.show()
    wm.addCrossWindowBlurEnabledListener(context.mainExecutor, onBlurAvailable)
    // Hears that a finger went down somewhere, not where. It can't see or block the touch itself.
    wm.addView(touchSentinel, params(1, 1, LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH))
  }

  fun detach() {
    canvasView.dust = null
    showButton(false)
    if (!attached) return
    attached = false
    canvasView.strips = emptyList()
    wm.removeCrossWindowBlurEnabledListener(onBlurAvailable)
    dialog.dismiss()
    wm.removeViewImmediate(touchSentinel)
  }

  fun draw(strips: List<Strip>, button: Boolean) {
    if (!attached) return
    if (canvasView.strips != strips) {
      canvasView.strips = strips
      if (strips.isNotEmpty()) canvasView.dust = null // the next Reel needs its own cover
      refresh()
    }
    showButton(button)
  }

  /**
   * Turns the cover and its button to dust, starting at the button. The live blur can't have holes, so a still
   * blurred picture takes its place: [still] shows the whole screen without the cover. Call this before the
   * covered strips are taken away. Without a picture, or with animations switched off, the cover just disappears.
   */
  fun dissolve(still: Bitmap?) {
    if (!attached || !buttonAdded || !ValueAnimator.areAnimatorsEnabled()) return
    if (canvasView.blurred && still == null) return
    canvasView.startDust(if (canvasView.blurred) still else null, revealButton)
    refresh()
  }

  fun setStyle(next: CoverStyle) {
    if (next == style) return
    style = next
    restackAttempts = 0
    window.setBackgroundBlurRadius(if (next == CoverStyle.BLUR) BLUR_RADIUS else 0)
    refresh()
  }

  /** Blurs exactly the covered part. With nothing covered the blur area is empty and costs nothing. */
  private fun refresh() {
    val decor = window.decorView
    val wanted = style == CoverStyle.BLUR && wm.isCrossWindowBlurEnabled
    if (wanted && background?.layers == null && restackAttempts++ < 20) restack()
    val layers = background?.layers
    val strips = canvasView.strips
    if (layers != null) {
      val area = if (strips.isEmpty() || canvasView.dust != null) Rect() else Rect(0, strips.minOf { it.top }, decor.width, strips.maxOf { it.bottom })
      layers.setLayerInset(0, 0, area.top, 0, decor.height - area.bottom) // survives a new layout
      layers.getDrawable(0).bounds = area
      decor.invalidate()
    }
    canvasView.blurred = wanted && layers != null
    canvasView.invalidate()
  }

  /**
   * Android stacks its blur under the window's background, over the whole window. The window won't hand out that
   * stack, and it cuts the link to the background it already had. A new background set afterwards keeps the link,
   * so the blur can be sized through it.
   */
  private fun restack() {
    if (style != CoverStyle.BLUR || !window.decorView.isAttachedToWindow) return
    background = Background { soon.post { if (background?.layers == null) { restack(); refresh() } } }
    window.setBackgroundDrawable(background)
  }

  /** Keeps frames flowing for a moment after a touch, so the first covered frame isn't a cold start. */
  fun keepAwake() { canvasView.awakeUntil = SystemClock.uptimeMillis() + 500; canvasView.invalidate() }

  private fun showButton(show: Boolean) {
    if (show == buttonShown) return
    buttonShown = show
    canvasView.removeCallbacks(removeButton)
    if (show) {
      removeButton.run()
      asked = false
      buttonAdded = true
      val p = params(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.FLAG_NOT_TOUCH_MODAL)
      p.gravity = Gravity.CENTER
      p.y = (96 * context.resources.displayMetrics.density).toInt()
      wm.addView(revealButton, p)
    }
    // Its picture is in the dust. Keep the real one until that is on screen, or it would blink.
    else if (canvasView.dust != null) canvasView.postDelayed(removeButton, 40)
    else removeButton.run()
  }

  private fun params(w: Int, h: Int, flags: Int) = LayoutParams(
    w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or flags,
    PixelFormat.TRANSLUCENT,
  ).apply {
    gravity = Gravity.TOP or Gravity.START
    layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    fitInsetsTypes = 0
    windowAnimations = 0
    title = "Doomless"
  }

  private companion object { const val BLUR_RADIUS = 150 }

  private class Background(private val onRestacked: () -> Unit) : ColorDrawable(Color.TRANSPARENT) {
    val layers get() = (callback as? LayerDrawable)?.takeIf { it.numberOfLayers == 2 }

    // Called whenever Android rebuilds the stack, for example when blur comes back after battery saver.
    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
      if (visible) onRestacked()
      return super.setVisible(visible, restart)
    }
  }

  private class CanvasView(context: Context) : View(context) {
    var strips: List<Strip> = emptyList()
    var blurred = false
    var awakeUntil = 0L
    var dust: Dust? = null
    private var dustStart = 0L
    private var hurriedAt = 0L
    private val d = resources.displayMetrics.density
    private val solid = Paint().apply { color = Color.rgb(17, 19, 24) }
    private val tint = Paint().apply { color = Color.argb(110, 17, 19, 24) } // keeps the white text readable
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 22 * d; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val detail = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(214, 218, 226); textSize = 15 * d; textAlign = Paint.Align.CENTER }

    fun startDust(still: Bitmap?, button: View) {
      val here = IntArray(2).also(::getLocationOnScreen)
      val at = IntArray(2).also(button::getLocationOnScreen)
      val x = (at[0] - here[0]).toFloat()
      val y = (at[1] - here[1]).toFloat()
      dustStart = 0L
      hurriedAt = 0L
      dust = Dust(width, height, PointF(x + button.width / 2f, y + button.height / 2f), d) { c ->
        for (s in strips) {
          if (still == null) continue
          c.save()
          c.clipRect(0, s.top, width, s.bottom)
          c.drawBitmap(still, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
          c.restore()
        }
        drawStrips(c)
        c.translate(x, y)
        button.background.draw(c) // a view on screen keeps its background to itself, so draw() leaves it out
        button.draw(c)
      }
    }

    /** The user moved on: let the dust fade at once, so it doesn't hang over the next Reel. */
    fun hurryDust() { if (dust != null && hurriedAt == 0L) hurriedAt = SystemClock.uptimeMillis() }

    override fun onDraw(canvas: Canvas) {
      val now = SystemClock.uptimeMillis()
      if (now < awakeUntil) postInvalidateOnAnimation()
      val dust = dust ?: return drawStrips(canvas)
      if (dustStart == 0L) dustStart = now // counts from the first frame, so a slow start skips nothing
      val seconds = (now - dustStart) / 1000f
      val opacity = if (hurriedAt == 0L) 1f else 1f - (now - hurriedAt) / 150f
      if (seconds < Dust.DURATION && opacity > 0f) dust.draw(canvas, seconds, opacity) else this.dust = null
      postInvalidateOnAnimation()
    }

    private fun drawStrips(canvas: Canvas) {
      // Two hidden Reels overlap while swiping. A see-through tint must be drawn once, or the overlap gets darker.
      if (blurred && strips.isNotEmpty()) canvas.drawRect(0f, strips.minOf { it.top }.toFloat(), width.toFloat(), strips.maxOf { it.bottom }.toFloat(), tint)
      for (s in strips) {
        if (!blurred) canvas.drawRect(0f, s.top.toFloat(), width.toFloat(), s.bottom.toFloat(), solid)
        else if (strips.size > 1) continue // the label comes back when the swipe ends
        val y = s.top + height / 2f
        s.title?.let { canvas.drawText(fit(it, title), width / 2f, y - 40 * d, title) }
        s.detail?.let { canvas.drawText(fit(it, detail), width / 2f, y - 10 * d, detail) }
      }
    }

    private fun fit(s: String, p: Paint): String {
      val max = width - 48 * d
      if (p.measureText(s) <= max) return s
      return s.take(p.breakText(s, true, max - p.measureText("…"), null)) + "…"
    }
  }
}
