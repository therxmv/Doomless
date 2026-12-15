package com.therxmv.doomless.smart

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UnigramTokenizerTest {
  @Serializable private class Sample(val text: String, val ids: List<Long>)

  /** tokens.jsonl holds what the original tokenizer produced; see classifier/export_app.py. */
  @Test fun matchesTheOriginalTokenizer() {
    val assets = File("src/main/assets/smart")
    val t = UnigramTokenizer(File(assets, "vocab.txt").inputStream(), File(assets, "chars.txt").inputStream())
    val samples = javaClass.getResourceAsStream("/tokens.jsonl")!!.bufferedReader().readLines().map { Json.decodeFromString<Sample>(it) }
    assertTrue(samples.size > 6000)
    val wrong = samples.filter { t.encode(it.text).toList() != it.ids }
    assertEquals(wrong.take(8).joinToString("\n") { "${it.text.take(60)}\n  want ${it.ids.take(20)}\n  got  ${t.encode(it.text).take(20)}" }, 0, wrong.size)
  }
}
