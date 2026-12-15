package com.therxmv.doomless.smart

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.os.SystemClock
import java.nio.LongBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors

/**
 * Scores how much a text sounds like a spoiler, from 0 to 1, with a small model inside the app.
 * The model takes tens of megabytes of memory, so it is loaded only while the switch is on.
 */
class SmartCheck(private val context: Context, private val log: (String) -> Unit) {
  private class Model(val tokenizer: UnigramTokenizer, val session: OrtSession)

  // Its own thread: the cover must keep following the Reel while the model works.
  private val executor = Executors.newSingleThreadExecutor()
  private var model: Model? = null // executor thread only

  fun load() = executor.execute {
    if (model != null) return@execute
    model = runCatching {
      val start = SystemClock.uptimeMillis()
      val assets = context.assets
      val tokenizer = assets.open("smart/vocab.txt").use { v -> assets.open("smart/chars.txt").use { c -> UnigramTokenizer(v, c) } }
      // Stored uncompressed in the APK, so it can be read in place instead of copied through Java memory.
      val bytes = assets.openFd("smart/model.onnx").use { fd ->
        fd.createInputStream().channel.use { it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
      }
      val session = OrtSession.SessionOptions().use { o ->
        o.setIntraOpNumThreads(THREADS)
        OrtEnvironment.getEnvironment().createSession(bytes, o)
      }
      Model(tokenizer, session).also { run(it, "warm up the model"); log("smart loaded in ${SystemClock.uptimeMillis() - start} ms") }
    }.onFailure { log("smart failed to load: $it") }.getOrNull()
  }

  fun unload() = executor.execute { model?.session?.close(); model = null }

  /** [done] gets null when the model isn't available, and is called on this class's own thread. */
  fun score(text: String, done: (Float?) -> Unit) = executor.execute {
    val start = SystemClock.uptimeMillis()
    val p = model?.let { m -> runCatching { run(m, text) }.onFailure { log("smart failed: $it") }.getOrNull() }
    log("smart ${p?.let { "%.4f".format(java.util.Locale.ROOT, it) }} in ${SystemClock.uptimeMillis() - start} ms text=${text.replace('\n', ' ').take(160)}")
    done(p)
  }

  fun close() { unload(); executor.shutdown() }

  private fun run(m: Model, text: String): Float {
    val env = OrtEnvironment.getEnvironment()
    val ids = m.tokenizer.encode(text)
    val shape = longArrayOf(1, ids.size.toLong())
    return OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { input ->
      OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1 }), shape).use { mask ->
        m.session.run(mapOf("input_ids" to input, "attention_mask" to mask)).use { r -> (r[0] as OnnxTensor).floatBuffer.get(0) }
      }
    }
  }

  companion object {
    /** Chosen on training patterns the model hadn't seen; see FINDINGS.md. */
    const val CUTOFF = 0.891f
    private const val THREADS = 2
  }
}
