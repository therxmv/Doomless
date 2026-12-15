package com.therxmv.doomless.service

import android.graphics.Canvas
import android.graphics.PointF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import kotlin.math.hypot
import kotlin.math.max

/**
 * Turns a picture to dust. The edge starts at [origin] and runs outwards in all directions; behind it, grains
 * of the picture drift away and shrink to nothing. The graphics chip does all the work, because Android runs
 * this service on the slower CPU cores.
 *
 * Two layers: what still stands, sharp and cheap, and the flying grains, which are expensive and therefore
 * calculated at half size.
 */
class Dust(private val fullWidth: Int, private val fullHeight: Int, private val origin: PointF, private val density: Float, picture: (Canvas) -> Unit) {
  private inner class Layer(code: String, private val scale: Float, picture: RenderNode) {
    private val node = RenderNode("dust").apply {
      setPosition(0, 0, (fullWidth * scale).toInt(), (fullHeight * scale).toInt())
      val c = beginRecording()
      c.scale(scale, scale)
      c.drawRenderNode(picture)
      endRecording()
    }
    private val shader = RuntimeShader(COMMON + code).apply {
      val farthest = hypot(max(origin.x, fullWidth - origin.x), max(origin.y, fullHeight - origin.y))
      setFloatUniform("origin", origin.x * scale, origin.y * scale)
      setFloatUniform("speed", farthest * scale / SPREAD)
      setFloatUniform("life", LIFE)
      setFloatUniform("grain", GRAIN_DP * density * scale)
      setFloatUniform("reach", REACH_DP * density * scale)
      setFloatUniform("dp", density * scale)
    }

    fun draw(canvas: Canvas, seconds: Float, opacity: Float) {
      shader.setFloatUniform("time", seconds)
      // An effect copies the shader's values, so each frame needs a new one.
      node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "picture"))
      node.setAlpha(opacity)
      canvas.save()
      canvas.scale(1 / scale, 1 / scale)
      canvas.drawRenderNode(node)
      canvas.restore()
    }
  }

  private val whole = RenderNode("cover").apply {
    setPosition(0, 0, fullWidth, fullHeight)
    picture(beginRecording())
    endRecording()
  }
  private val standing = Layer(STANDING, 1f, whole)
  private val flying = Layer(FLYING, 0.5f, whole)

  /** [seconds] since the start. [opacity] lets it fade early when the user moves on. */
  fun draw(canvas: Canvas, seconds: Float, opacity: Float = 1f) {
    if (seconds < SPREAD + 0.2f) standing.draw(canvas, seconds, opacity)
    flying.draw(canvas, seconds, opacity)
  }

  companion object {
    private const val SPREAD = 0.75f // seconds until the edge reaches the farthest corner
    private const val LIFE = 0.75f // seconds one grain lives
    private const val GRAIN_DP = 2.6f
    private const val REACH_DP = 120f
    const val DURATION = SPREAD + LIFE + 0.2f

    private const val COMMON = """
      uniform shader picture;
      uniform float2 origin;
      uniform float speed, life, grain, reach, dp, time;
      const int LAYERS = 4;
      const float UNEVEN = 0.06; // seconds; how ragged the edge is

      float hash(float2 p) {
        float3 q = fract(p.xyx * 0.1031);
        q += dot(q, q.yzx + 33.33);
        return fract((q.x + q.y) * q.z);
      }
      float wave(float2 p) {
        p /= dp;
        return (sin(p.x * 0.031 + p.y * 0.047) + sin(p.y * 0.039 - p.x * 0.067 + 1.7) + sin(p.x * 0.013 + p.y * 0.091 + 4.0)) / 3.0;
      }
      // 0 when the edge arrives, 1 at the end of the grain's life
      float age(float2 s, float layer) {
        return (time - length(s - origin) / speed - UNEVEN * (1.0 + wave(s) + layer * 0.33)) / life;
      }
    """

    private const val STANDING = """
      half4 main(float2 p) {
        float behind = time - length(p - origin) / speed;
        if (behind <= -0.02) return picture.eval(p);
        if (behind > UNEVEN * 3.2) return half4(0.0);
        float2 cell = floor(p / grain);
        float layer = floor(hash(cell) * float(LAYERS));
        return age((cell + 0.5) * grain, layer) <= 0.0 ? picture.eval(p) : half4(0.0);
      }
    """

    /*
     * Works backwards: for each pixel, which grain is here now? Grains are split over a few layers that fly
     * differently, and each layer's movement is smooth, so a few rounds of "where did this come from" find the
     * answer. That only works while grains are slower than the edge: reach * 2 < speed * life.
     */
    private const val FLYING = """
      float2 flight(float2 s, float layer) {
        float a = clamp(age(s, layer), 0.0, 1.0);
        float2 out_ = normalize(s - origin + 0.01);
        float turn = 0.8 * wave(s * 0.45 + layer * 170.0) + (layer - 1.5) * 0.28;
        float2 dir = normalize(out_ + float2(-out_.y, out_.x) * turn);
        return dir * reach * (0.45 + 0.17 * layer) * a * (2.0 - a) - float2(0.0, reach * 0.35 * a * a);
      }

      half4 main(float2 p) {
        float behind = time - length(p - origin) / speed;
        if (behind <= 0.0 || behind - reach * 1.4 / speed > life + UNEVEN * 3.0) return half4(0.0);

        half4 result = half4(0.0);
        for (int i = 0; i < LAYERS; i++) {
          float layer = float(i);
          float2 s = p;
          for (int n = 0; n < 3; n++) s = p - flight(s, layer);
          float2 cell = floor(s / grain);
          float h = hash(cell);
          if (int(h * float(LAYERS)) != i) continue;
          // Move the whole grain by one amount, so it stays round instead of smearing along the flow.
          float2 middle = (cell + 0.5) * grain;
          float a = age(middle, layer);
          float own = fract(h * 91.7); // some grains last longer than others
          float t = a / mix(0.4, 1.0, own);
          if (t <= 0.0 || t >= 1.0) continue;
          float size = mix(0.72, 0.16, t);
          float far = length(p - middle - flight(middle, layer)) / grain;
          float there = 1.0 - smoothstep(size - 0.25, size, far);
          half4 color = picture.eval(middle);
          // A short warm glow as a grain breaks off, so dust from a dark cover shows over a dark video.
          float glow = smoothstep(0.0, 0.08, t) * (1.0 - smoothstep(0.1, 0.75, t)) * (0.25 + 0.75 * own);
          color.rgb += half3(0.95, 0.5, 0.2) * half(glow * 0.5) * color.a;
          color = min(color, half4(color.a)) * half(there * (1.0 - smoothstep(0.55, 1.0, t)));
          result = color + result * (1.0 - color.a);
        }
        return result;
      }
    """
  }
}
