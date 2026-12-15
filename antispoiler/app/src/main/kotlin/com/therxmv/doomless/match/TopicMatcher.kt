package com.therxmv.doomless.match

/** [smart] means the model found it, not a word from the list. */
data class Match(val topic: Topic, val term: String, val smart: Boolean = false)

/** Where the text came from; text read off a video can contain single-letter mistakes. */
enum class Source { CAPTION, VIDEO }

class TopicMatcher(topics: List<Topic>, strictness: Strictness) {
  private val terms: List<Pair<Topic, Term>> = topics.filter { it.enabled }.flatMap { topic ->
    val obvious = topic.obvious.flatMap { if (topic.builtIn) listOf(it) else expandUserTerm(it) }
    obvious.mapNotNull { Term.parse(it, obvious = true) }.map { topic to it } +
      if (strictness == Strictness.RELAXED) emptyList()
      else topic.broad.mapNotNull { Term.parse(it, obvious = false) }.map { topic to it }
  }

  private val pairs: List<Pair<Topic, List<List<Term>>>> =
    if (strictness == Strictness.RELAXED) emptyList()
    else topics.filter { it.enabled && it.pairs.isNotEmpty() }.map { topic ->
      topic.pairs.map { entry -> entry.split("|").mapNotNull { Term.parse(it, obvious = false) } }.let { topic to it }
    }

  fun find(raw: String, source: Source): Match? = find(TextNormalizer.prepare(raw), source)

  fun find(text: PreparedText, source: Source): Match? =
    terms.firstOrNull { (_, term) -> term.matches(text, source) }?.let { (topic, term) -> Match(topic, term.raw) }
      ?: findPair(text)

  private fun findPair(text: PreparedText): Match? = pairs.firstNotNullOfOrNull { (topic, names) ->
    names.mapNotNull { forms -> forms.firstOrNull { it.inWords(text) } }.take(2)
      .takeIf { it.size == 2 }?.let { (a, b) -> Match(topic, "${a.raw} + ${b.raw}") }
  }

  companion object {
    private val CYRILLIC_ENDING = Regex("[аеиоуыэюяіїєйь]{1,2}$")

    /** People type one form of a word, so a longer Cyrillic word is reduced to its stem. */
    internal fun expandUserTerm(term: String): List<String> {
      if (term.trim().endsWith("*")) return listOf(term)
      val words = TextNormalizer.words(term)
      val stemmed = words.joinToString(" ") { w ->
        val stem = CYRILLIC_ENDING.replace(w, "")
        if (w.length >= 5 && w.all { it in 'а'..'я' || it in "іїє" } && stem.length >= 4) "$stem*" else w
      }
      return listOf(stemmed)
    }
  }
}

private class Term(val raw: String, private val words: List<Word>, private val obvious: Boolean) {
  class Word(val text: String, val prefix: Boolean) {
    fun matches(token: String): Boolean = when {
      token == text -> true
      prefix -> token.startsWith(text) && token.length - text.length <= 3
      else -> text.length >= 4 && text.last() in 'a'..'z' && token.length == text.length + 1 && token == text + "s"
    }
  }

  private val joined = words.joinToString("") { it.text }

  fun matches(t: PreparedText, source: Source): Boolean =
    phraseIn(t.tokens) ||
      (words.size > 1 && joined in t.tokens) ||
      t.tags.any { it == joined || (joined.length >= 5 && obvious || joined.length >= 6) && it.contains(joined) } ||
      (obvious && cutOff(t)) ||
      (obvious && source == Source.VIDEO && words.size == 1 && joined.length >= 7 && t.tokens.any { oneEditApart(it, joined) })

  fun inWords(t: PreparedText): Boolean = phraseIn(t.tokens)

  private fun phraseIn(tokens: List<String>): Boolean {
    for (start in 0..tokens.size - words.size) {
      if (words.indices.all { words[it].matches(tokens[start + it]) }) return true
    }
    return false
  }

  private fun cutOff(t: PreparedText): Boolean {
    val last = t.cutOffToken ?: return false
    return words.size == 1 && last.length >= 5 && joined.startsWith(last)
  }

  companion object {
    fun parse(raw: String, obvious: Boolean): Term? {
      val words = raw.trim().split(Regex("\\s+")).flatMap { part ->
        val w = TextNormalizer.words(part)
        w.mapIndexed { i, text -> Word(text, prefix = part.endsWith("*") && i == w.lastIndex) }
      }
      return if (words.isEmpty()) null else Term(raw, words, obvious)
    }

    fun oneEditApart(a: String, b: String): Boolean {
      if (kotlin.math.abs(a.length - b.length) > 1) return false
      val (s, l) = if (a.length <= b.length) a to b else b to a
      var i = 0
      while (i < s.length && s[i] == l[i]) i++
      return if (s.length == l.length) s.substring(minOf(i + 1, s.length)) == l.substring(minOf(i + 1, l.length))
      else s.substring(i) == l.substring(i + 1)
    }
  }
}
