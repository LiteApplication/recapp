package cz.recapp.search

import java.util.PriorityQueue

/**
 * The SentencePiece tokenizer of Gemma (BPE, byte fallback, no normalization, spaces written as "▁", digits split),
 * read from its sentencepiece.model so no native library is needed. Only what Gemma's model uses is implemented;
 * the unit test compares it with the reference implementation.
 */
class GemmaTokenizer(modelBytes: ByteArray) {
    private val pieceIds = HashMap<String, Int>(300_000)
    private val scores: FloatArray
    private val normal: BooleanArray
    private val byteIds = IntArray(256) { UNK }
    /** User defined symbols (like "<table>") are matched first and are never split or merged, grouped by first character. */
    private val userDefined = HashMap<Int, MutableList<String>>()

    val padId: Int
    val eosId: Int
    val bosId: Int

    init {
        val pieces = ArrayList<String>(262_144)
        val scoreList = ArrayList<Float>(262_144)
        val typeList = ArrayList<Int>(262_144)
        var pos = 0
        fun varint(buf: ByteArray, from: Int, into: LongArray): Int {
            var p = from
            var result = 0L
            var shift = 0
            while (true) {
                val b = buf[p++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b < 0x80) break
                shift += 7
            }
            into[0] = result
            return p
        }
        val v = LongArray(1)
        while (pos < modelBytes.size) {
            pos = varint(modelBytes, pos, v)
            val tag = v[0]
            val field = (tag shr 3).toInt()
            when ((tag and 7).toInt()) {
                0 -> pos = varint(modelBytes, pos, v)
                1 -> pos += 8
                5 -> pos += 4
                2 -> {
                    pos = varint(modelBytes, pos, v)
                    val len = v[0].toInt()
                    if (field == 1) { // ModelProto.pieces: 1 = piece, 2 = score, 3 = type
                        var p = pos
                        val end = pos + len
                        var piece = ""
                        var score = 0f
                        var type = NORMAL
                        while (p < end) {
                            p = varint(modelBytes, p, v)
                            val t = v[0]
                            when ((t and 7).toInt()) {
                                0 -> { p = varint(modelBytes, p, v); if ((t shr 3).toInt() == 3) type = v[0].toInt() }
                                5 -> {
                                    if ((t shr 3).toInt() == 2) score = java.lang.Float.intBitsToFloat(
                                        (modelBytes[p].toInt() and 0xFF) or ((modelBytes[p + 1].toInt() and 0xFF) shl 8) or
                                            ((modelBytes[p + 2].toInt() and 0xFF) shl 16) or ((modelBytes[p + 3].toInt() and 0xFF) shl 24)
                                    )
                                    p += 4
                                }
                                1 -> p += 8
                                else -> {
                                    p = varint(modelBytes, p, v)
                                    val l = v[0].toInt()
                                    if ((t shr 3).toInt() == 1) piece = String(modelBytes, p, l, Charsets.UTF_8)
                                    p += l
                                }
                            }
                        }
                        pieces += piece; scoreList += score; typeList += type
                    }
                    pos += len
                }
                else -> error("Unsupported protobuf wire type in the tokenizer model")
            }
        }
        scores = FloatArray(pieces.size) { scoreList[it] }
        normal = BooleanArray(pieces.size) { typeList[it] == NORMAL }
        var pad = 0; var eos = 1; var bos = 2
        pieces.forEachIndexed { id, piece ->
            pieceIds.putIfAbsent(piece, id)
            when (typeList[id]) {
                USER_DEFINED -> userDefined.getOrPut(piece.codePointAt(0)) { ArrayList() }.add(piece)
                BYTE -> byteIds[piece.substring(3, 5).toInt(16)] = id
                CONTROL -> when (piece) { "<pad>" -> pad = id; "<eos>" -> eos = id; "<bos>" -> bos = id }
            }
        }
        userDefined.values.forEach { list -> list.sortByDescending { it.length } } // the longest match wins
        padId = pad; eosId = eos; bosId = bos
    }

    /** The ids of [text] without the begin and end tokens. */
    fun encode(text: String): IntArray {
        val out = ArrayList<Int>(text.length / 3 + 4)
        val s = text.replace(' ', SPACE)
        var runStart = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val match = userDefined[cp]?.firstOrNull { s.startsWith(it, i) }
            if (match != null) {
                if (i > runStart) bpe(s.substring(runStart, i), out)
                out += pieceIds.getValue(match)
                i += match.length
                runStart = i
            } else i += Character.charCount(cp)
        }
        if (runStart < s.length) bpe(s.substring(runStart), out)
        return out.toIntArray()
    }

    /** [bosId] + the ids + [eosId], cut to [maxLength] with the end token kept, padded with the pad id to exactly [maxLength]. */
    fun encodeForModel(text: String, maxLength: Int): IntArray {
        val ids = encode(text)
        val body = if (ids.size > maxLength - 2) ids.copyOf(maxLength - 2) else ids
        val result = IntArray(maxLength) { padId }
        result[0] = bosId
        body.copyInto(result, 1)
        result[body.size + 1] = eosId
        return result
    }

    private class Candidate(val left: Int, val right: Int, val score: Float, val leftEnd: Int, val rightEnd: Int)

    /** Merges the best scoring adjacent pair of symbols that makes a known piece until none is left. */
    private fun bpe(text: String, out: MutableList<Int>) {
        val n = text.codePointCount(0, text.length)
        val start = IntArray(n)
        var o = 0
        for (k in 0 until n) { start[k] = o; o += Character.charCount(text.codePointAt(o)) }
        val end = IntArray(n) { if (it + 1 < n) start[it + 1] else text.length }
        val prev = IntArray(n) { it - 1 }
        val next = IntArray(n) { if (it + 1 < n) it + 1 else -1 }
        val alive = BooleanArray(n) { true }
        val queue = PriorityQueue<Candidate>(compareByDescending<Candidate> { it.score }.thenBy { it.left })
        fun offer(l: Int, r: Int) {
            if (l < 0 || r < 0) return
            val id = pieceIds[text.substring(start[l], end[r])] ?: return
            if (!normal[id]) return
            queue.add(Candidate(l, r, scores[id], end[l], end[r]))
        }
        for (k in 0 until n - 1) offer(k, k + 1)
        while (queue.isNotEmpty()) {
            val c = queue.poll()!!
            if (!alive[c.left] || !alive[c.right] || end[c.left] != c.leftEnd || end[c.right] != c.rightEnd || next[c.left] != c.right) continue
            end[c.left] = end[c.right]
            alive[c.right] = false
            next[c.left] = next[c.right]
            if (next[c.right] >= 0) prev[next[c.right]] = c.left
            offer(prev[c.left], c.left)
            offer(c.left, next[c.left])
        }
        var k = 0
        while (k >= 0 && k < n) {
            val piece = text.substring(start[k], end[k])
            val id = pieceIds[piece]
            if (id != null) out += id else piece.toByteArray(Charsets.UTF_8).forEach { out += byteIds[it.toInt() and 0xFF] }
            k = next[k]
        }
    }

    private companion object {
        const val SPACE = '▁'
        const val NORMAL = 1
        const val CONTROL = 3
        const val USER_DEFINED = 4
        const val BYTE = 6
        const val UNK = 3
    }
}
