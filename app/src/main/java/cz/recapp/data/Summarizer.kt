package cz.recapp.data

import android.util.Log
import com.google.ai.edge.litertlm.Content
import cz.recapp.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * Makes four things from a transcript with the local model, each in its own pass (so one failing keeps the others):
 * 1. one sentence for the notes list,
 * 2. a short title,
 * 3. a few paragraphs, only when the recording is long enough to need them,
 * 4. the things to remember, with their date and time, as JSON that is parsed and validated.
 * A transcript that doesn't fit in one prompt is condensed part by part for the text passes, and the
 * reminders are extracted from each part separately so no date is lost in a summary.
 */
class Summarizer(private val engines: ModelEngine) {
    companion object {
        const val STEPS = 4
        private const val SHORT_CHARS = 160 // short enough to be its own one-sentence summary
        private const val ABSTRACT_MIN_CHARS = 1_500 // about a minute of speech
        private const val REMINDERS_MIN_CHARS = 20
        private const val MAX_PROMPT_CHARS = 8_000 // about 2000 tokens, well inside the context

        private const val STYLE = "Write it as if the person who recorded it were summarizing their own note: " +
            "state the content directly. Never describe the recording itself, so never write phrases like " +
            "\"The note\", \"The recording\", \"The transcript\", \"The speaker\" or \"This is about\". " +
            "Write it in the same language as the transcript. "
        private const val BRIEF_PROMPT = "Summarize the following voice note in exactly one sentence of at most 25 words. " + STYLE +
            "Example of the style: \"Dentist tomorrow at 3 pm, tax report due on the 30th and a call to Marc about his flight.\" " +
            "Only output the sentence, with no preamble and no formatting.\n\nTranscript:\n"
        private const val TITLE_PROMPT = "Write a title for the following voice note: at most 6 words, no quotes, no trailing period, " +
            "naming the subject (for example \"Dentist appointment and tax report\"). Write it in the same language as the transcript. " +
            "Only output the title, with no preamble and no formatting.\n\nTranscript:\n"
        private const val ABSTRACT_PROMPT = "Summarize the following voice note in 2 to 4 short paragraphs separated by a blank line: " +
            "the main points, decisions and anything to remember. " + STYLE +
            "Only output the summary, with no title, no preamble and no formatting.\n\nTranscript:\n"
        private const val PART_PROMPT = "Summarize this part of a longer voice recording transcript in 2 or 3 plain sentences, " +
            "keeping names, numbers, dates and times. Write it in the same language as the transcript. Only output the summary.\n\nTranscript:\n"
        private const val REMINDERS_PROMPT = "From the following voice recording transcript, extract the things to remember that have " +
            "a date or a time: appointments, meetings, deadlines, events, things to do by a certain moment. " +
            "Resolve relative dates (tomorrow, Monday, this Friday, next week) with the calendar given below. " +
            "Answer with ONLY a JSON array, no other text. Each item is " +
            "{\"what\": \"short description in the language of the transcript\", \"date\": \"YYYY-MM-DD\" or null, \"time\": \"HH:mm\" in 24 hour format or null}. " +
            "Leave out items that have neither a date nor a time. Answer [] if there is nothing.\n\n"
    }

    /** Calls [onStep] with how many of the [STEPS] passes are done. */
    suspend fun analyse(transcriptWithTimestamps: String, recordedAt: Long, onStep: (Int) -> Unit = {}): NoteAnalysis =
        withContext(Dispatchers.Default) {
            val transcript = transcriptWithTimestamps.replace(Regex("\\[[0-9.]+-[0-9.]+]\\s*"), "").trim()
            val engine = engines.get()
            var condensedText: String? = null
            suspend fun condensed() = condensedText ?: condense(engine, transcript).also { condensedText = it }

            val brief = pass("brief") {
                if (transcript.length <= SHORT_CHARS) transcript.trim()
                else clean(engine.ask(Content.Text(BRIEF_PROMPT + condensed()))).ifBlank { null }
            }
            onStep(1)

            val title = pass("title") {
                clean(engine.ask(Content.Text(TITLE_PROMPT + condensed()))).cleanTitle().ifBlank { null }
            }
            onStep(2)

            val abstract = pass("abstract") {
                if (transcript.length < ABSTRACT_MIN_CHARS) null
                else clean(engine.ask(Content.Text(ABSTRACT_PROMPT + condensed()))).ifBlank { null }
            }
            onStep(3)

            val reminders = pass("reminders") {
                if (transcript.length < REMINDERS_MIN_CHARS) emptyList()
                else extractReminders(engine, transcript, recordedAt)
            } ?: emptyList()
            onStep(4)

            NoteAnalysis(brief, abstract, reminders, title)
        }

    /** A failing pass is logged and gives null, the other passes still run. */
    private suspend fun <T> pass(name: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Log.e(TAG, "The $name pass failed", e)
        null
    }

    /** The transcript, or when it's too long a summary of it that fits in a prompt. */
    private suspend fun condense(engine: com.google.ai.edge.litertlm.Engine, transcript: String): String {
        var text = transcript
        while (text.length > MAX_PROMPT_CHARS) {
            val summaries = mutableListOf<String>()
            for (part in split(text)) summaries += clean(engine.ask(Content.Text(PART_PROMPT + part)))
            text = summaries.joinToString("\n\n")
        }
        return text
    }

    private suspend fun extractReminders(engine: com.google.ai.edge.litertlm.Engine, transcript: String, recordedAt: Long): List<Reminder> {
        // Small models are bad at weekday arithmetic, so give them the next two weeks to look the dates up in
        val dayFormat = SimpleDateFormat("EEEE yyyy-MM-dd", Locale.ENGLISH)
        val calendar = (0 until 14).joinToString("\n") { offset ->
            val day = dayFormat.format(Date(recordedAt + offset * 24L * 60 * 60 * 1000))
            val tag = when (offset) {
                0 -> "today, the day of the recording"
                1 -> "tomorrow"
                2 -> "the day after tomorrow"
                else -> if (offset < 7 - startOfWeekOffset(recordedAt)) "this week" else "next week"
            }
            "$day ($tag)"
        }
        val found = mutableListOf<Reminder>()
        for (part in split(transcript)) {
            found += parseReminders(engine.ask(Content.Text("${REMINDERS_PROMPT}Calendar, use it to find the date of a weekday:\n$calendar\n\nTranscript:\n$part")))
        }
        return found
            .distinctBy { Triple(it.what.lowercase(), it.date, it.time) }
            .sortedWith(compareBy({ it.date ?: "9999" }, { it.time ?: "99:99" }))
    }

    /** Days from the recording to the end of its (Monday to Sunday) week. */
    private fun startOfWeekOffset(recordedAt: Long): Int {
        val day = java.util.Calendar.getInstance().apply { timeInMillis = recordedAt }.get(java.util.Calendar.DAY_OF_WEEK)
        return (day + 5) % 7 // Monday = 0 ... Sunday = 6
    }

    /** Takes the first JSON array of the answer and keeps only the valid items. */
    private fun parseReminders(answer: String): List<Reminder> {
        val start = answer.indexOf('[')
        val end = answer.lastIndexOf(']')
        if (start < 0 || end < start) return emptyList()
        val array = try { JSONArray(answer.substring(start, end + 1)) } catch (e: Exception) {
            Log.w(TAG, "Reminders answer isn't JSON: $answer"); return emptyList()
        }
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val what = o.optString("what").trim()
            val date = o.optString("date").trim().takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
            val time = o.optString("time").trim().takeIf { Regex("""\d{1,2}:\d{2}""").matches(it) }
                ?.let { runCatching { LocalTime.parse(it, DateTimeFormatter.ofPattern("H:mm")).format(DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull() }
            if (what.isEmpty() || (date == null && time == null)) null else Reminder(what, date, time)
        }
    }

    /** Parts of at most [MAX_PROMPT_CHARS], cut at the end of a sentence when there's one. */
    private fun split(text: String): List<String> {
        val parts = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + MAX_PROMPT_CHARS, text.length)
            if (end < text.length) {
                val sentenceEnd = text.lastIndexOfAny(charArrayOf('.', '?', '!'), end - 1)
                if (sentenceEnd > start + MAX_PROMPT_CHARS / 2) end = sentenceEnd + 1
            }
            parts += text.substring(start, end).trim()
            start = end
        }
        return parts
    }

    /** First line only, without quotes, a leading "Title:" or a final period. */
    private fun String.cleanTitle() = lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        .removePrefix("Title:").trim().trim('"', '\'', '«', '»', '“', '”').trimEnd('.').trim().take(80)

    private fun clean(answer: String) = answer.trim()
        .removePrefix("Abstract:").removePrefix("**Abstract:**").trim()
        .replace("**", "")
}
