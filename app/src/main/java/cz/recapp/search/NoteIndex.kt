package cz.recapp.search

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** A note that matches a search, [score] is the cosine similarity of its best part with the query. */
data class SearchHit(val noteId: Long, val score: Float)

/**
 * The vectors of the notes, one file per note in [dir] (the file name is the note id): for each part of the note
 * its scale and one signed byte per number (the vectors have unit length, so bytes are precise enough and a note
 * costs under 1 KB per part). A search loads all of them into memory once and compares the query with every part,
 * which is exact and takes a few milliseconds for thousands of parts.
 */
class NoteIndex(private val dir: File, private val dimension: Int = SemanticModel.DIMENSION) {
    private class Snapshot(val noteIds: LongArray, val scales: FloatArray, val bytes: ByteArray)

    @Volatile private var snapshot: Snapshot? = null

    init { dir.mkdirs() }

    private fun file(noteId: Long) = File(dir, "$noteId.vec")

    @Synchronized
    fun write(noteId: Long, vectors: List<FloatArray>) {
        val tmp = File(dir, "$noteId.tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(dimension)
            out.writeInt(vectors.size)
            for (v in vectors) {
                require(v.size == dimension) { "Expected $dimension numbers, got ${v.size}" }
                val max = v.maxOf { abs(it) }
                val scale = if (max > 0f) max / 127f else 1f
                out.writeFloat(scale)
                out.write(ByteArray(dimension) { (v[it] / scale).roundToInt().coerceIn(-127, 127).toByte() })
            }
        }
        if (!tmp.renameTo(file(noteId))) { file(noteId).delete(); check(tmp.renameTo(file(noteId))) { "Could not save the vectors" } }
        snapshot = null
    }

    @Synchronized
    fun remove(noteIds: Collection<Long>) {
        noteIds.forEach { file(it).delete() }
        snapshot = null
    }

    fun has(noteId: Long) = file(noteId).exists()

    fun noteIds(): Set<Long> = dir.listFiles { f -> f.name.endsWith(".vec") }.orEmpty().mapNotNull { it.name.removeSuffix(".vec").toLongOrNull() }.toSet()

    /** Deletes the vectors of notes that are not in [keep] any more (deleted notes, transcriptions that were undone). */
    fun prune(keep: Set<Long>) {
        val stale = noteIds() - keep
        if (stale.isNotEmpty()) remove(stale)
    }

    @Synchronized
    private fun load(): Snapshot {
        snapshot?.let { return it }
        val ids = ArrayList<Long>()
        val scales = ArrayList<Float>()
        val chunks = ArrayList<ByteArray>()
        for (f in dir.listFiles { f -> f.name.endsWith(".vec") }.orEmpty()) {
            val id = f.name.removeSuffix(".vec").toLongOrNull() ?: continue
            try {
                DataInputStream(f.inputStream().buffered()).use { input ->
                    if (input.readInt() != MAGIC || input.readInt() != dimension) { f.delete(); return@use }
                    repeat(input.readInt()) {
                        scales += input.readFloat()
                        chunks += ByteArray(dimension).also { input.readFully(it) }
                        ids += id
                    }
                }
            } catch (e: java.io.IOException) {
                f.delete() // damaged or half written, the note is indexed again when it is transcribed again
            }
        }
        val bytes = ByteArray(chunks.size * dimension)
        chunks.forEachIndexed { i, c -> c.copyInto(bytes, i * dimension) }
        return Snapshot(ids.toLongArray(), scales.toFloatArray(), bytes).also { snapshot = it }
    }

    /** The [limit] notes whose best part is closest to [query] (a unit vector), best first. */
    fun search(query: FloatArray, limit: Int): List<SearchHit> {
        require(query.size == dimension)
        val s = load()
        val best = HashMap<Long, Float>()
        for (i in s.noteIds.indices) {
            var sum = 0f
            val base = i * dimension
            for (d in 0 until dimension) sum += query[d] * s.bytes[base + d]
            val score = sum * s.scales[i]
            val id = s.noteIds[i]
            if (score > (best[id] ?: Float.NEGATIVE_INFINITY)) best[id] = score
        }
        return best.map { SearchHit(it.key, it.value) }.sortedByDescending { it.score }.take(limit)
    }

    private companion object {
        const val MAGIC = 0x52435631 // "RCV1"
    }
}
