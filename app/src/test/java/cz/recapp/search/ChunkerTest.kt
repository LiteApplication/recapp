package cz.recapp.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkerTest {
    @Test
    fun shortTextIsOneChunkAndBlankIsNone() {
        assertEquals(listOf("Hello there."), Chunker.windows("  Hello   there. "))
        assertTrue(Chunker.windows("   ").isEmpty())
    }

    @Test
    fun longTextIsCutAtSentencesWithOverlapAndNothingIsLost() {
        val sentence = "We talked about the budget for the kitchen works today. "
        val text = sentence.repeat(60)
        val chunks = Chunker.windows(text)
        assertTrue(chunks.size > 3)
        chunks.forEach { assertTrue(it.length <= Chunker.TARGET_CHARS) }
        chunks.dropLast(1).forEach { assertTrue("ends at a sentence: $it", it.endsWith(".")) }
        // consecutive chunks share some words
        for (i in 0 until chunks.size - 1) assertTrue("overlap", chunks[i + 1].take(30) in chunks[i])
        assertTrue(chunks.last().endsWith("today."))
    }

    @Test
    fun textWithoutSpacesStillMakesProgress() {
        val chunks = Chunker.windows("x".repeat(3000))
        assertTrue(chunks.size in 3..6)
        chunks.forEach { assertTrue(it.length <= Chunker.TARGET_CHARS) }
        assertTrue(chunks.sumOf { it.length } >= 3000) // overlap means more characters than the text, never fewer
    }

    @Test
    fun noteChunksStartWithTheSummaryAndAreCapped() {
        val chunks = Chunker.forNote("About a budget.", "word ".repeat(40_000))
        assertEquals("About a budget.", chunks.first())
        assertEquals(Chunker.MAX_CHUNKS, chunks.size)
        assertEquals(Chunker.forNote(null, "Just text.").single(), "Just text.")
    }
}
