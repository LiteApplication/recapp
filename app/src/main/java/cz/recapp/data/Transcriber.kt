package cz.recapp.data

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Content
import cz.recapp.TAG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Google's recommended prompt for Gemma 4 speech recognition. */
const val TRANSCRIBE_PROMPT = "Transcribe the following speech segment in its original language.\n" +
    "Follow these specific instructions for formatting the answer:\n" +
    "* Only output the transcription, with no newlines.\n" +
    "* When transcribing numbers, write the digits, i.e. write 1.7 and not one point seven, and write 3 instead of three."

/**
 * Gemma's audio encoder takes at most 30 s, so a recording is cut into chunks of at most [MAX_CHUNK_S]
 * seconds, each cut at the quietest moment of the last part of the window so no word is split. The chunks
 * are transcribed one after the other and the text is joined.
 * The tail of the text so far is given to the model as context, so names and terms stay the same between chunks.
 */
class Transcriber(private val context: Context, private val engines: ModelEngine) {

    /**
     * Calls [onProgress] with (chunks done, chunks total) as it goes. [cached] gives the text of a chunk that
     * an earlier, interrupted run already did (the model isn't even loaded if all of them are), and [onChunk]
     * is told the text of every new chunk so it can be saved.
     */
    suspend fun transcribe(
        source: AudioSource,
        cached: (Int) -> String? = { null },
        onChunk: (Int, String) -> Unit = { _, _ -> },
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): String =
        withContext(Dispatchers.Default) {
            val pcm = File.createTempFile("transcribe", ".pcm", context.cacheDir)
            try {
                val samples = AudioDecoder.decodeToPcm16(context, source, pcm)
                val chunks = splitAtSilences(pcm, samples)
                Log.i(TAG, "Transcribing ${samples / SAMPLE_RATE} s of audio in ${chunks.size} chunks")
                onProgress(0, chunks.size)
                var engine: com.google.ai.edge.litertlm.Engine? = null
                val text = StringBuilder()
                RandomAccessFile(pcm, "r").use { file ->
                    chunks.forEachIndexed { i, range ->
                        ensureActive() // stop between chunks when the work is cancelled
                        val piece = cached(i) ?: run {
                            val shorts = read(file, range.first, (range.last - range.first).toInt())
                            val done = if (isSilent(shorts)) "" else {
                                val e = engine ?: engines.get().also { engine = it }
                                val cleanContext = text.toString().replace(Regex("\\[[0-9.]+-[0-9.]+]\\s*"), "")
                                val rawTranscript = transcribeChunk(e, wavBytes(shorts), cleanContext.takeLast(CONTEXT_CHARS))
                                if (rawTranscript.isEmpty()) "" else {
                                    val startSec = range.first.toFloat() / SAMPLE_RATE
                                    val endSec = range.last.toFloat() / SAMPLE_RATE
                                    val startFmt = String.format(java.util.Locale.US, "%.1f", startSec)
                                    val endFmt = String.format(java.util.Locale.US, "%.1f", endSec)
                                    "[$startFmt-$endFmt] $rawTranscript"
                                }
                            }
                            onChunk(i, done)
                            done
                        }
                        if (piece.isNotEmpty()) text.append(if (text.isEmpty()) "" else "\n").append(piece)
                        onProgress(i + 1, chunks.size)
                    }
                }
                text.toString()
            } finally {
                pcm.delete()
            }
        }

    private suspend fun transcribeChunk(engine: com.google.ai.edge.litertlm.Engine, wav: ByteArray, context: String): String =
        // Gemma labels non-speech sound with tags like [music] or [noise], that's not a transcript
        engine.ask(Content.AudioBytes(wav), Content.Text(TRANSCRIBE_PROMPT + contextNote(context)))
            .replace(NON_SPEECH_TAG, "").replace(Regex("\\s+"), " ").trim()

    /** What the previous chunk said, only for spelling names and terms the same way, not to be repeated. */
    private fun contextNote(context: String): String =
        if (context.isBlank()) "" else
            "\n* The speech continues from the text below. It is only context for spelling names and terms, " +
                "do not transcribe it again, output only what is said in the audio.\nPrevious text: \"…$context\""

    private fun read(file: RandomAccessFile, start: Long, count: Int): ShortArray {
        val bytes = ByteArray(count * 2)
        file.seek(start * 2)
        file.readFully(bytes)
        val shorts = ShortArray(count)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return shorts
    }

    /** Silence makes Gemma invent text, so near-silent chunks are skipped. */
    private fun isSilent(pcm: ShortArray): Boolean = rms(pcm, 0, pcm.size) < SILENCE_RMS

    private fun rms(pcm: ShortArray, from: Int, to: Int): Double {
        if (to <= from) return 0.0
        var sum = 0.0
        for (i in from until to) sum += (pcm[i] / 32768.0).let { it * it }
        return sqrt(sum / (to - from))
    }

    /** Sample ranges [start, end) of at most [MAX_CHUNK_S] seconds, cut where the audio is quietest. */
    private fun splitAtSilences(pcm: File, total: Long): List<LongRange> {
        val max = MAX_CHUNK_S.toLong() * SAMPLE_RATE
        val minCut = MIN_CHUNK_S.toLong() * SAMPLE_RATE
        val frame = SAMPLE_RATE / 10 // 100 ms
        val ranges = mutableListOf<LongRange>()
        RandomAccessFile(pcm, "r").use { file ->
            var start = 0L
            while (start < total) {
                if (total - start <= max) {
                    ranges += start until total
                    break
                }
                val from = start + minCut
                val window = read(file, from, (start + max - from).toInt())
                var best = 0
                var bestRms = Double.MAX_VALUE
                var f = 0
                while (f + frame <= window.size) {
                    val r = rms(window, f, f + frame)
                    if (r < bestRms) { bestRms = r; best = f }
                    f += frame
                }
                val cut = from + best + frame / 2
                ranges += start until cut
                start = cut
            }
        }
        return ranges.filter { it.last - it.first >= SAMPLE_RATE / 3 } // drop sub-0.3 s leftovers
    }

    private companion object {
        const val MAX_CHUNK_S = 28 // the model takes 30 s, keep a margin
        const val MIN_CHUNK_S = 18
        const val CONTEXT_CHARS = 200
        const val SILENCE_RMS = 0.003
        val NON_SPEECH_TAG = Regex("""\[[^\]]*]""")
    }
}
