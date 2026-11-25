package cz.recapp.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.sqrt
import kotlin.random.Random

class NoteIndexTest {
    @get:Rule val folder = TemporaryFolder()

    private fun unit(random: Random, dim: Int): FloatArray {
        val v = FloatArray(dim) { random.nextFloat() * 2 - 1 }
        val norm = sqrt(v.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(dim) { v[it] / norm }
    }

    @Test
    fun findsTheNoteWithTheClosestPartAndSurvivesRestart() {
        val dim = 64
        val random = Random(1)
        val index = NoteIndex(folder.newFolder(), dim)
        val vectors = (1L..50L).associateWith { List(3) { unit(random, dim) } }
        vectors.forEach { (id, v) -> index.write(id, v) }
        // the query is a slightly disturbed copy of the second part of note 17
        val target = vectors.getValue(17)[1]
        val query = FloatArray(dim) { target[it] + (random.nextFloat() - 0.5f) * 0.02f }
        val hits = index.search(query, 5)
        assertEquals(17L, hits.first().noteId)
        assertTrue("score " + hits.first().score, hits.first().score > 0.95f)
        assertEquals(5, hits.size)
        // a new index object over the same folder reads the files again
        val again = NoteIndex(File(folder.root, folder.root.list()!!.first()), dim)
        assertEquals(17L, again.search(query, 1).first().noteId)
    }

    @Test
    fun removeAndPruneForgetNotes() {
        val dim = 16
        val random = Random(2)
        val index = NoteIndex(folder.newFolder(), dim)
        (1L..5L).forEach { index.write(it, listOf(unit(random, dim))) }
        index.remove(listOf(2L))
        index.prune(setOf(1L, 3L))
        assertEquals(setOf(1L, 3L), index.noteIds())
        assertEquals(2, index.search(unit(random, dim), 10).size)
    }

    @Test
    fun damagedFilesAreDropped() {
        val dim = 16
        val dir = folder.newFolder()
        val index = NoteIndex(dir, dim)
        index.write(1L, listOf(unit(Random(3), dim)))
        java.io.File(dir, "2.vec").writeBytes(byteArrayOf(1, 2, 3))
        assertEquals(1, index.search(unit(Random(4), dim), 10).size)
        assertTrue(!java.io.File(dir, "2.vec").exists())
    }
}
