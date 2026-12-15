package com.therxmv.doomless.smart

import java.io.InputStream
import java.text.Normalizer

/**
 * Splits text into the word pieces the model was trained on. It must match the original tokenizer exactly:
 * different pieces raise no error, only wrong answers. UnigramTokenizerTest compares it on thousands of texts.
 */
class UnigramTokenizer(vocab: InputStream, chars: InputStream) {
  private val ids = HashMap<String, Int>(130_000)
  private val scores: DoubleArray
  private val longest: Int
  private val unknownScore: Double
  private val replaced: Map<Int, String>

  init {
    val lines = vocab.bufferedReader().readLines()
    scores = DoubleArray(lines.size)
    lines.forEachIndexed { i, line ->
      val tab = line.lastIndexOf('\t')
      scores[i] = line.substring(tab + 1).toDouble()
      ids[line.substring(0, tab)] = i
    }
    longest = ids.keys.maxOf { it.length }
    unknownScore = scores.min() - 10.0
    replaced = chars.bufferedReader().readLines().filter { it.isNotEmpty() }.associate { line ->
      val (from, to) = line.split('\t')
      from.toInt(16) to to.split(' ').filter { it.isNotEmpty() }.joinToString("") { String(Character.toChars(it.toInt(16))) }
    }
  }

  fun encode(raw: String): LongArray {
    val out = ArrayList<Int>()
    for (word in clean(raw).split(' ')) if (word.isNotEmpty()) pieces("▁$word", out)
    return longArrayOf(START) + out.take(MAX_LENGTH - 2).map { it.toLong() } + END
  }

  private fun clean(raw: String): String {
    val s = TAG.replace(Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase().replace('’', '\'').replace('ʼ', '\'').replace('`', '\''), " ")
    return buildString(s.length) {
      s.codePoints().forEach { c -> replaced[c]?.let { append(it) } ?: if (Character.isWhitespace(c)) append(' ') else appendCodePoint(c) }
    }
  }

  /** The most likely way to cut [word] into known pieces. */
  private fun pieces(word: String, out: MutableList<Int>) {
    val n = word.length
    val best = DoubleArray(n + 1)
    val from = IntArray(n + 1) { -1 }
    val piece = IntArray(n + 1)
    var start = 0
    while (start < n) {
      val one = Character.charCount(word.codePointAt(start))
      var known = false
      fun offer(end: Int, id: Int, score: Double) {
        val total = best[start] + score
        if (from[end] < 0 || total > best[end]) { best[end] = total; from[end] = start; piece[end] = id }
      }
      for (end in start + one..minOf(n, start + longest)) {
        val id = ids[word.substring(start, end)] ?: continue
        offer(end, id, scores[id])
        if (end == start + one) known = true
      }
      if (!known) offer(start + one, UNKNOWN, unknownScore)
      start += one
    }
    val found = ArrayList<Int>()
    var end = n
    while (end > 0) { found += piece[end]; end = from[end] }
    for (i in found.indices.reversed()) {
      // Unknown characters in a row count as one piece.
      if (found[i] == UNKNOWN && i < found.lastIndex && found[i + 1] == UNKNOWN) continue
      out += found[i]
    }
  }

  private companion object {
    const val START = 0L
    const val END = 2L
    const val UNKNOWN = 3
    const val MAX_LENGTH = 64
    val TAG = Regex("#[\\p{L}\\p{N}_]+")
  }
}
