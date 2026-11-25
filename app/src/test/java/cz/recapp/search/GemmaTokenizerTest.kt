package cz.recapp.search

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Base64

/**
 * Compares the tokenizer with ids made by the reference SentencePiece (src/test/resources/gemma_tokenizer_golden.txt).
 * The model file is not part of the repository: set RECAPP_TOKENIZER_MODEL to the path of EmbeddingGemma's sentencepiece.model.
 */
class GemmaTokenizerTest {
    private val modelPath = System.getenv("RECAPP_TOKENIZER_MODEL")

    private fun tokenizer(): GemmaTokenizer {
        assumeTrue("RECAPP_TOKENIZER_MODEL is not set", modelPath != null && File(modelPath).exists())
        return GemmaTokenizer(File(modelPath!!).readBytes())
    }

    @Test
    fun matchesReferenceIds() {
        val tokenizer = tokenizer()
        val lines = javaClass.getResourceAsStream("/gemma_tokenizer_golden.txt")!!.bufferedReader().readLines().filter { it.isNotEmpty() || true }
        var checked = 0
        for (line in lines) {
            val (encoded, ids) = line.split("\t").let { it[0] to it.getOrElse(1) { "" } }
            val text = String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
            val expected = if (ids.isEmpty()) IntArray(0) else ids.split(",").map { it.toInt() }.toIntArray()
            assertArrayEquals("Text: " + text.replace("\n", "\\n"), expected, tokenizer.encode(text))
            checked++
        }
        assertEquals(lines.size, checked)
    }

    @Test
    fun modelInputIsPaddedAndKeepsTheEndToken() {
        val tokenizer = tokenizer()
        val short = tokenizer.encodeForModel("Hello world", 8)
        assertEquals(8, short.size)
        assertEquals(tokenizer.bosId, short[0])
        assertEquals(tokenizer.eosId, short[3])
        assertEquals(tokenizer.padId, short[4])
        val long = tokenizer.encodeForModel("word ".repeat(100), 16)
        assertEquals(tokenizer.eosId, long[15])
    }
}
