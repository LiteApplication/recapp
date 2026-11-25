package cz.recapp.search

/** Cuts a note into pieces the embedding model reads well: a few sentences each (about 200 tokens), overlapping a little. */
object Chunker {
    const val TARGET_CHARS = 800
    const val OVERLAP_CHARS = 120
    const val MAX_CHUNKS = 60

    /** The text to embed for each part of a note: the abstract first (it says what the note is about), then the transcript in windows. */
    fun forNote(summary: String?, transcript: String): List<String> {
        val chunks = ArrayList<String>()
        summary?.trim()?.takeIf { it.isNotEmpty() }?.let { chunks += it.take(TARGET_CHARS * 2) }
        chunks += windows(transcript)
        return chunks.take(MAX_CHUNKS)
    }

    fun windows(text: String): List<String> {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= TARGET_CHARS) return listOf(clean)
        val out = ArrayList<String>()
        var start = 0
        while (start < clean.length && out.size < MAX_CHUNKS) {
            var end = minOf(start + TARGET_CHARS, clean.length)
            if (end < clean.length) {
                // end at a sentence end if there is one in the second half of the window, otherwise at a space
                val from = start + TARGET_CHARS / 2
                val sentence = (end - 1 downTo from).firstOrNull { clean[it] == '.' || clean[it] == '!' || clean[it] == '?' || clean[it] == '…' }
                val space = (end - 1 downTo from).firstOrNull { clean[it] == ' ' }
                end = when {
                    sentence != null -> sentence + 1
                    space != null -> space
                    else -> end
                }
            }
            out += clean.substring(start, end).trim()
            if (end >= clean.length) break
            // the next window starts a little before this one ended, at a word start
            var next = maxOf(end - OVERLAP_CHARS, start + 1)
            while (next < end && clean[next - 1] != ' ') next++
            start = next
        }
        return out
    }
}
