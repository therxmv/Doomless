package com.therxmv.doomless.smart

/** Prepares what was read from the screen for the model, or returns null when there is nothing it could judge. */
object SmartText {
  private val APP_WORDS = setOf("reels", "friends", "likes", "follow", "following", "community", "for", "you")
  private val WORD = Regex("[\\p{L}\\p{N}']+")
  private val TAG = Regex("[#@][\\p{L}\\p{N}_.]+")

  fun caption(raw: String): String? = raw.trimEnd('…', '.', ' ', '\n').takeIf(::enoughWords)

  /** The text reader only knows Latin letters and turns Cyrillic text into nonsense. */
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

  /** "OTABIXaeWb": a capital after a small letter, a digit inside, or an accent English doesn't use. */
  private fun garbled(w: String) = w.zipWithNext().any { (a, b) -> a.isLowerCase() && b.isUpperCase() } ||
    w.zipWithNext().any { (a, b) -> a.isDigit() && b.isUpperCase() || a.isLowerCase() && b.isDigit() } ||
    w.any { it.isLetter() && it.lowercaseChar() !in 'a'..'z' }
}
