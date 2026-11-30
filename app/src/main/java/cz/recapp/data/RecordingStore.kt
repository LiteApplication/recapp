package cz.recapp.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import cz.recapp.TAG
import cz.recapp.ui.notes.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/**
 * On-disk storage for recordings, this class also handles the pormotion from a .part (partial
 * recording) to ogg file when it's done recording. for the id of the recording we pick the
 * millisecond since epoch to ensure it's unique and represents somethin even without a database.
 */
class RecordingStore(context: Context) {
    private val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private val transcriptDir = File(context.filesDir, "transcripts").apply { mkdirs() }

    private val analysisDir = File(context.filesDir, "analysis").apply { mkdirs() }

    private val titleDir = File(context.filesDir, "titles").apply { mkdirs() }

    private val unreadDir = File(context.filesDir, "unread").apply { mkdirs() }

    /** Length in seconds of the notes whose audio was deleted, so the list can still show it. */
    private val durationDir = File(context.filesDir, "durations").apply { mkdirs() }

    private val partialDir = File(context.filesDir, "partial").apply { mkdirs() }

    /** The text of one audio chunk of a note that is still being transcribed, null if it wasn't done yet. */
    fun loadChunk(id: Long, index: Int): String? = File(partialDir, "$id/$index.txt").takeIf { it.exists() }?.readText()

    /** Saved right after each chunk so an interrupted transcription continues instead of starting over. */
    fun saveChunk(id: Long, index: Int, text: String) {
        File(partialDir, "$id").apply { mkdirs() }.let { File(it, "$index.txt").writeText(text) }
    }

    fun clearChunks(id: Long) {
        File(partialDir, "$id").deleteRecursively()
    }

    /** Recordings with no transcript yet, oldest first. */
    fun pendingNotes(): List<Note> = notes.value.filter { it.hasAudio && it.id !in transcripts.value }.sortedBy { it.createdAt }

    private val _count = MutableStateFlow(0)
    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    private val _transcripts = MutableStateFlow(loadTranscripts())
    private val durations = HashMap<String, Int>() // file name + size -> seconds, reading it is slow

    /** Saved recordings, newest first. Their transcripts are in [transcripts] (null in the notes themselves). */
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    /** Transcript text by note id, for recordings and for the demo notes. */
    val transcripts: StateFlow<Map<Long, String>> = _transcripts.asStateFlow()

    fun saveTranscript(id: Long, text: String) {
        File(transcriptDir, "$id.txt").writeText(text)
        _transcripts.update { it + (id to text) }
        setUnread(id, true) // a finished transcription is news until the note is opened
    }

    private val _unread = MutableStateFlow(
        unreadDir.listFiles().orEmpty().mapNotNull { it.name.toLongOrNull() }.toSet()
    )

    /** Ids of the notes that were transcribed but not opened yet. */
    val unread: StateFlow<Set<Long>> = _unread.asStateFlow()

    fun setUnread(id: Long, unread: Boolean) {
        if (unread) File(unreadDir, "$id").createNewFile() else File(unreadDir, "$id").delete()
        _unread.update { if (unread) it + id else it - id }
    }

    private val _titles = MutableStateFlow(loadTexts(titleDir))

    /** Titles typed by the user by note id, they win over the one the model made. */
    val titles: StateFlow<Map<Long, String>> = _titles.asStateFlow()

    /** A blank [title] removes the user's title, the model's one shows again. */
    fun saveTitle(id: Long, title: String) {
        val text = title.trim()
        if (text.isEmpty()) {
            File(titleDir, "$id.txt").delete()
            _titles.update { it - id }
        } else {
            File(titleDir, "$id.txt").writeText(text)
            _titles.update { it + (id to text) }
        }
    }

    private val _analyses = MutableStateFlow(loadAnalyses())

    /** The one-sentence summary, abstract and reminders by note id. */
    val analyses: StateFlow<Map<Long, NoteAnalysis>> = _analyses.asStateFlow()

    fun saveAnalysis(id: Long, analysis: NoteAnalysis) {
        File(analysisDir, "$id.json").writeText(analysis.toJson())
        _analyses.update { it + (id to analysis) }
    }

    private fun loadAnalyses(): Map<Long, NoteAnalysis> =
        analysisDir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            val id = f.name.removeSuffix(".json").toLongOrNull() ?: return@mapNotNull null
            runCatching { id to NoteAnalysis.fromJson(f.readText()) }.getOrNull()
        }.toMap()

    /** Deletes the recordings with these ids together with their transcripts, analyses and partial transcriptions. */
    @Synchronized
    fun deleteNotes(ids: Set<Long>) {
        ids.forEach { id ->
            File(dir, "$id$FINAL_SUFFIX").delete()
            File(transcriptDir, "$id.txt").delete()
            File(analysisDir, "$id.json").delete()
            File(titleDir, "$id.txt").delete()
            File(unreadDir, "$id").delete()
            File(durationDir, "$id.txt").delete()
            clearChunks(id)
        }
        _titles.update { it - ids }
        _unread.update { it - ids }
        _transcripts.update { it - ids }
        _analyses.update { it - ids }
        refreshCount()
    }

    /**
     * Deletes the audio of these notes but keeps their text. Only notes that are already transcribed count,
     * the audio of a waiting note is all there is of it.
     */
    @Synchronized
    fun deleteAudio(ids: Set<Long>) {
        ids.forEach { id ->
            val file = File(dir, "$id$FINAL_SUFFIX")
            if (id !in _transcripts.value || !file.exists()) return@forEach
            File(durationDir, "$id.txt").writeText(durationSeconds(file).toString())
            file.delete()
        }
        refreshCount()
    }

    /** Deletes every transcript and everything made from it, the notes go back to waiting for transcription. */
    fun clearTranscripts() {
        listOf(transcriptDir, analysisDir, partialDir).forEach { dir -> dir.listFiles().orEmpty().forEach { it.deleteRecursively() } }
        unreadDir.listFiles().orEmpty().forEach { it.delete() }
        _transcripts.value = emptyMap()
        _analyses.value = emptyMap()
        _unread.value = emptySet()
        refreshCount() // notes that only had text are gone
    }

    private fun loadTranscripts(): Map<Long, String> = loadTexts(transcriptDir)

    private fun loadTexts(dir: File): Map<Long, String> =
        dir.listFiles { f -> f.name.endsWith(".txt") }.orEmpty()
            .mapNotNull { f -> f.name.removeSuffix(".txt").toLongOrNull()?.let { it to f.readText() } }
            .toMap()

    /** Number of saved recordings (not including one in progress). */
    val count: StateFlow<Int> = _count.asStateFlow()

    init {
        refreshCount()
    }

    fun newPartFile(id: Long): File = File(dir, "$id$PART_SUFFIX")

    fun hasEnoughSpace(): Boolean = dir.usableSpace > MIN_FREE_BYTES

    /**
     * Promotes [part] to a finished recording. Recordings with no audio data are discarded.
     * @return the final file, or null if nothing was kept.
     */
    @Synchronized
    fun finalize(part: File): File? {
        if (!part.exists()) return null
        if (part.length() < MIN_VALID_BYTES) {
            part.delete()
            refreshCount()
            return null
        }
        val final = File(dir, part.name.removeSuffix(".part"))
        val kept = if (part.renameTo(final)) final else null
        if (kept == null) Log.e(TAG, "Could not finalize ${part.name}")
        refreshCount()
        return kept
    }

    /**
     * Creates an empty part file with an id nobody uses yet, so imports running at the same time (or in the
     * same millisecond) can't pick the same one. Taking the file is what reserves the id.
     */
    @Synchronized
    private fun reservePartFile(): File {
        var id = System.currentTimeMillis()
        while (File(dir, "$id$FINAL_SUFFIX").exists() || !newPartFile(id).createNewFile()) id++
        return newPartFile(id)
    }

    /**
     * Copies an audio file shared by another app into a new note. Android sniffs the content rather than the
     * extension, so any format it can play is kept as is under the usual file name.
     * @return true if a note was created, false if the file isn't readable audio.
     */
    fun importAudio(context: Context, uri: Uri): Boolean {
        if (!hasEnoughSpace()) return false
        val part = reservePartFile()
        try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input -> part.outputStream().use { input.copyTo(it) } }
            if (copied == null || readDuration(part) <= 0) { // not audio, or empty
                part.delete()
                return false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not import shared audio", e)
            part.delete()
            return false
        }
        return finalize(part) != null
    }

    /** Finalizes every leftover `.part` file. Call once at process start, before any recording. */
    @Synchronized
    fun recoverOrphans(): Int {
        val orphans = dir.listFiles { f -> f.name.endsWith(PART_SUFFIX) }.orEmpty()
        orphans.forEach {
            Log.w(TAG, "Recovering interrupted recording ${it.name}")
            finalize(it)
        }
        return orphans.size
    }

    /**
     * Saved recordings, newest first, in the shared [Note] format (transcript/summary pending), plus the notes
     * that have a transcript but no audio any more (deleted on purpose, or a restored backup without the audio).
     */
    fun loadNotes(): List<Note> {
        val withAudio = loadRecordings()
        val ids = withAudio.mapTo(HashSet()) { it.id }
        val textOnly = _transcripts.value.keys.filter { it !in ids }.map { id ->
            Note(
                id = id,
                title = null,
                createdAt = id,
                durationSeconds = File(durationDir, "$id.txt").takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull() ?: 0,
                audioPath = "",
                transcript = null,
                summary = null,
                hasAudio = false,
            )
        }
        return (withAudio + textOnly).sortedByDescending { it.createdAt }
    }

    private fun loadRecordings(): List<Note> =
        dir.listFiles { f -> f.name.endsWith(FINAL_SUFFIX) }.orEmpty()
            .mapNotNull { file ->
                val id = file.name.removeSuffix(FINAL_SUFFIX).toLongOrNull() ?: return@mapNotNull null
                Note(
                    id = id,
                    title = null,
                    createdAt = id,
                    durationSeconds = durationSeconds(file),
                    audioPath = file.absolutePath,
                    transcript = null,
                    summary = null,
                )
            }
            .sortedByDescending { it.createdAt }

    private fun durationSeconds(file: File): Int = durations.getOrPut("${file.name}:${file.length()}") { readDuration(file) }

    private fun readDuration(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ((ms?.toLongOrNull() ?: 0L) / 1000).toInt()
        } catch (e: Exception) {
            0
        } finally {
            retriever.release()
        }
    }

    private fun refreshCount() {
        _count.value = dir.listFiles { f -> f.name.endsWith(FINAL_SUFFIX) }?.size ?: 0
        _notes.value = loadNotes()
    }

    private companion object {
        const val DIR_NAME = "recordings"
        const val FINAL_SUFFIX = ".ogg"
        const val PART_SUFFIX = ".ogg.part"
        const val MIN_VALID_BYTES = 200L
        const val MIN_FREE_BYTES = 50L * 1024 * 1024
    }
}