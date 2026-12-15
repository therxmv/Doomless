package com.therxmv.doomless.smart

/** Prepares what was read from the screen for the model, or returns null when there is nothing it could judge. */
object SmartText {
  private val APP_WORDS = setOf("reels", "friends", "likes", "follow", "following", "community", "for", "you")
  private val WORD = Regex("[\\p{L}\\p{N}']+")
  private val TAG = Regex("[#@][\\p{L}\\p{N}_.]+")

  fun caption(raw: String): String? = raw.trimEnd('…', '.', ' ', '\n').takeIf(::enoughWords)

  /** The Latin text reader turns Cyrillic into nonsense; lines read again as Cyrillic (see ocr/Ocr.kt) are kept. */
  fun video(raw: String): String? {
    val lines = raw.lines().filter { line ->
      val words = WORD.findAll(line).map { it.value }.filter { w -> w.count(Char::isLetter) >= 2 }.toList()
      words.isNotEmpty() && words.any { it.lowercase() !in APP_WORDS }
    }
    val text = lines.joinToString(" ")
    val long = WORD.findAll(text).map { it.value }.filter { it.length >= 3 && it.any(Char::isLetter) }.toList()
    if (long.isNotEmpty() && long.count(::garbled) >= long.size * 0.25f) return null
    return text.takeIf(::enoughWords)
  }

  private fun enoughWords(s: String) = WORD.findAll(TAG.replace(s, " ")).count { w -> w.value.count(Char::isLetter) >= 2 } >= 3

  /**
   * "OTABIXaeWb": a capital after a small letter, a digit inside, or a letter that is neither English nor
   * Cyrillic, or both scripts in one word. A word in Cyrillic only came from the Cyrillic reader.
   */
  fun garbled(w: String): Boolean {
    val cyrillic = w.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
    return w.zipWithNext().any { (a, b) -> a.isLowerCase() && b.isUpperCase() } ||
      w.zipWithNext().any { (a, b) -> a.isDigit() && b.isUpperCase() || a.isLowerCase() && b.isDigit() } ||
      w.any { it.isLetter() && it.lowercaseChar() !in 'a'..'z' && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.CYRILLIC } ||
      cyrillic > 0 && cyrillic < w.count(Char::isLetter)
  }
}
