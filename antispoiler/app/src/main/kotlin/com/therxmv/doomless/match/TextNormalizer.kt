package com.therxmv.doomless.match

import java.text.Normalizer

/** Text split for matching. [tags] are whole hashtags and handles with separators removed. */
data class PreparedText(val tokens: List<String>, val tags: List<String>, val cutOffToken: String?) {
  val isBlank get() = tokens.isEmpty()
}

object TextNormalizer {
  private val TAG = Regex("[#@][\\p{L}\\p{N}_.]+")
  private val WORD = Regex("[\\p{L}\\p{N}]+")
  private val IGNORED = Regex("[\\u200B-\\u200F\\u2060\\uFE0F\\u00AD'’ʼ`´]")
  private val DOOM_SCROLL = Regex("doom[\\s-]+scroll") // nothing to do with Doctor Doom
  private val LATIN_WITH_MARK = Regex("([a-z])\\p{Mn}+")

  fun normalize(raw: String): String {
    // NFKC also turns "fancy font" letters such as 𝐀𝐯𝐞𝐧𝐠𝐞𝐫𝐬 into plain ones and keeps й and ї whole.
    var s = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase()
    s = IGNORED.replace(s, "")
    if (s.any { it in 'ß'..'ɏ' }) {
      s = LATIN_WITH_MARK.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "$1")
      s = Normalizer.normalize(s, Normalizer.Form.NFC)
    }
    return DOOM_SCROLL.replace(s, "doomscroll").replace('ё', 'е').replace('ґ', 'г')
  }

  fun words(raw: String): List<String> = WORD.findAll(normalize(raw)).map { it.value }.toList()

  fun prepare(raw: String): PreparedText {
    // Instagram ends a shortened caption with "…", sometimes in the middle of a word.
    val cut = raw.trimEnd().let { it.endsWith("…") || it.endsWith("...") }
    val s = normalize(raw)
    val tokens = WORD.findAll(s).map { it.value }.toList()
    val tags = TAG.findAll(s).map { t -> t.value.filter { it.isLetterOrDigit() } }.filter { it.isNotEmpty() }.toList()
    return PreparedText(tokens, tags, if (cut) tokens.lastOrNull() else null)
  }
}
