package com.therxmv.doomless.ocr

import com.therxmv.doomless.smart.SmartText
import kotlin.math.ceil

/**
 * The parts of the Cyrillic line reader that need no Android, so unit tests cover them.
 * The model is PaddleOCR's eslav recognizer; the numbers must match ocr/eslav.py.
 */
object Ocr {
  const val HEIGHT = 48
  /** PaddleOCR pads short lines to this width; the model reads them worse without it. */
  const val MIN_WIDTH = 320
  /** Longer lines are squeezed: more width costs time and full-width meme lines fit. */
  const val MAX_WIDTH = 1280

  /** Width of a [w] x [h] line once it is [HEIGHT] pixels high. */
  fun width(w: Int, h: Int): Int = minOf(MAX_WIDTH, ceil(HEIGHT * w.toDouble() / h).toInt()).coerceAtLeast(1)

  /** Model input for [pixels] (ARGB, [w] x [HEIGHT]): blue, green and red planes from -1 to 1, padded with 0 on the right. */
  fun input(pixels: IntArray, w: Int): Pair<FloatArray, Int> {
    val padded = maxOf(MIN_WIDTH, w)
    val plane = HEIGHT * padded
    val x = FloatArray(3 * plane)
    for (y in 0 until HEIGHT) for (i in 0 until w) {
      val p = pixels[y * w + i]
      val at = y * padded + i
      x[at] = (p and 255) / 127.5f - 1f
      x[plane + at] = (p shr 8 and 255) / 127.5f - 1f
      x[2 * plane + at] = (p shr 16 and 255) / 127.5f - 1f
    }
    return x to padded
  }

  class Read(val text: String, val confidence: Float)

  /**
   * CTC: the likeliest class at each step, repeats merged, blanks (class 0) dropped. Class n is [alphabet] at n - 1
   * (one character each, some outside the BMP), and the class after the alphabet is a space. [confidence] is the mean probability of the kept steps.
   */
  fun decode(probs: FloatArray, steps: Int, classes: Int, alphabet: List<String>): Read {
    val text = StringBuilder()
    var sum = 0f
    var kept = 0
    var previous = -1
    for (s in 0 until steps) {
      var best = 0
      for (k in 1 until classes) if (probs[s * classes + k] > probs[s * classes + best]) best = k
      if (best != 0 && best != previous) {
        text.append(if (best - 1 < alphabet.size) alphabet[best - 1] else " ")
        sum += probs[s * classes + best]
        kept++
      }
      previous = best
    }
    return Read(text.toString().trim(), if (kept == 0) 0f else sum / kept)
  }

  private const val CYRILLIC_TWINS = "АВЕКМНОРСТХаеорсухіІјЅѕ"
  private const val LATIN_TWINS = "ABEKMHOPCTXaeopcyxiIjSs"

  /** The model sometimes mixes look-alike letters ("Мarvel" with a Cyrillic М): each word gets its main script's letters. */
  fun tidy(text: String): String = text.trim().split(' ').filter { it.isNotEmpty() }.joinToString(" ") { word ->
    val cyrillic = word.count { it.isLetter() && it !in CYRILLIC_TWINS && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
    val latin = word.count { (it in 'a'..'z' || it in 'A'..'Z') && it !in LATIN_TWINS }
    when {
      cyrillic > 0 && latin == 0 -> word.map { c -> LATIN_TWINS.indexOf(c).let { if (it < 0) c else CYRILLIC_TWINS[it] } }.joinToString("")
      latin > 0 && cyrillic == 0 -> word.map { c -> CYRILLIC_TWINS.indexOf(c).let { if (it < 0) c else LATIN_TWINS[it] } }.joinToString("")
      else -> word
    }
  }

  /** Whether the model read Cyrillic: most letters are Cyrillic. */
  fun mostlyCyrillic(text: String): Boolean {
    val letters = text.filter(Char::isLetter)
    return letters.length >= 3 && letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC } * 2 > letters.length
  }

  private val WORD = Regex("[\\p{L}\\p{N}']+")

  /**
   * Whether a line from the Latin reader may be misread Cyrillic and is worth reading again: a word that
   * looks garbled (see [SmartText.garbled]), or capitals only, which Cyrillic in capitals often turns into ("CNOЙЛEPИ" -> "CNONAEPN").
   */
  fun mayBeCyrillic(line: String): Boolean {
    val words = WORD.findAll(line).map { it.value }.filter { w -> w.count(Char::isLetter) >= 2 }.toList()
    if (words.sumOf { w -> w.count(Char::isLetter) } < 4) return false
    return words.any(SmartText::garbled) || words.none { w -> w.any(Char::isLowerCase) }
  }
}
