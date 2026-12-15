package com.therxmv.doomless.ocr

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OcrTest {
  /** One line the ONNX model read on the Mac: [probs] holds (step, class, probability) for probabilities of at least 0.001. */
  @Serializable private class Sample(val text: String, val confidence: Float, val steps: Int, val classes: Int, val probs: List<List<Double>>)

  private val alphabet = File("src/main/assets/ocr/eslav_dict.txt").readLines().filter { it.isNotEmpty() }

  /** ctc.jsonl comes from ocr/eslav.py, which also checked that the ONNX model gives Paddle's output. */
  @Test fun decodesLikePaddleOcr() {
    val samples = javaClass.getResourceAsStream("/ctc.jsonl")!!.bufferedReader().readLines().map { Json.decodeFromString<Sample>(it) }
    assertTrue(samples.size >= 10)
    assertEquals(517, alphabet.size)
    assertTrue(alphabet.all { it.codePointCount(0, it.length) == 1 })
    for (s in samples) {
      assertEquals(alphabet.size + 2, s.classes)
      val probs = FloatArray(s.steps * s.classes)
      for ((step, k, p) in s.probs) probs[step.toInt() * s.classes + k.toInt()] = p.toFloat()
      val read = Ocr.decode(probs, s.steps, s.classes, alphabet)
      assertEquals(s.text, read.text)
      assertEquals(s.text, s.confidence, read.confidence, 0.001f)
    }
  }

  @Test fun mergesRepeatsButNotAcrossBlanks() {
    // Classes: 0 blank, 1..3 = "абв", 4 = space.
    fun steps(vararg best: Int) = FloatArray(best.size * 5).also { p -> best.forEachIndexed { i, k -> p[i * 5 + k] = 0.9f } }
    val abc = listOf("а", "б", "в")
    assertEquals("аб", Ocr.decode(steps(1, 1, 2, 2, 0), 5, 5, abc).text)
    assertEquals("аа б", Ocr.decode(steps(1, 0, 1, 4, 2), 5, 5, abc).text)
    assertEquals("", Ocr.decode(steps(0, 0, 4), 3, 5, abc).text)
    assertEquals(0f, Ocr.decode(steps(0, 0), 2, 5, abc).confidence)
  }

  @Test fun inputIsBlueGreenRedFromMinusOneToOnePaddedWithZero() {
    val w = 2
    val pixels = IntArray(w * Ocr.HEIGHT) { if (it % w == 0) 0xFFFF0000.toInt() else 0xFF0000FF.toInt() }
    val (x, padded) = Ocr.input(pixels, w)
    assertEquals(Ocr.MIN_WIDTH, padded)
    val plane = Ocr.HEIGHT * padded
    assertEquals(-1f, x[0]); assertEquals(-1f, x[plane]); assertEquals(1f, x[2 * plane]) // red pixel
    assertEquals(1f, x[1]); assertEquals(-1f, x[2 * plane + 1]) // blue pixel
    assertEquals(0f, x[2]); assertEquals(0f, x[3 * plane - 1]) // padding
    assertEquals(Ocr.MIN_WIDTH + 2, Ocr.input(IntArray((Ocr.MIN_WIDTH + 2) * Ocr.HEIGHT), Ocr.MIN_WIDTH + 2).second)
  }

  @Test fun widthKeepsProportionUpToTheLimit() {
    assertEquals(96, Ocr.width(200, 100)); assertEquals(Ocr.MAX_WIDTH, Ocr.width(5000, 50)); assertEquals(1, Ocr.width(1, 500))
  }

  @Test fun tidiesLookAlikeLetters() {
    assertEquals("Marvel фанати", Ocr.tidy("Мarvel фанати")) // Cyrillic М in a Latin word
    assertEquals("СПОЙЛЕРИ", Ocr.tidy("CПОЙЛEРИ")) // Latin C and E in a Cyrillic word
    assertEquals("у кіно о 5", Ocr.tidy(" у  кіно о 5 ")) // nothing to go by: left alone
  }

  @Test fun picksLinesThatMayBeMisreadCyrillic() {
    listOf("Tbi npocTO OTABIXaewb", "3a6un TOT WegeBp 12 neT Hasag", "CNOЙЛEPN", "AYMCAEN BXE CKOPO", "HİXTO HikonM").forEach {
      assertTrue(it, Ocr.mayBeCyrillic(it))
    }
    listOf("Fridge of my dreams:", "when Im having agreat day but", "186K", "OK", "4,870").forEach { assertFalse(it, Ocr.mayBeCyrillic(it)) }
  }

  @Test fun knowsCyrillicResults() {
    assertTrue(Ocr.mostlyCyrillic("Спойлери до Думсдею")); assertTrue(Ocr.mostlyCyrillic("Marvel фанати, це для вас"))
    assertFalse(Ocr.mostlyCyrillic("WHEN YOU SEE IT")); assertFalse(Ocr.mostlyCyrillic("Ой")); assertFalse(Ocr.mostlyCyrillic("12 345"))
  }
}
