package cz.recapp.data

import android.util.Log
import com.google.ai.edge.litertlm.Content
import cz.recapp.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
        private const val REMINDERS_TRIES = 3
        /** The plain way, used when smart dates are switched off: the model reads the dates off a calendar and writes ISO dates. */
        private const val SIMPLE_REMINDERS_PROMPT = "From the following voice recording transcript, extract the things to remember that have " +
            "a date or a time: appointments, meetings, deadlines, events, things to do by a certain moment. " +
            "Resolve relative dates (tomorrow, Monday, this Friday, next week) with the calendar given below. " +
            "Answer with ONLY a JSON array, no other text. Each item is " +
            "{\"what\": \"short description in the language of the transcript\", \"date\": \"YYYY-MM-DD\" or null, \"time\": \"HH:mm\" in 24 hour format or null}. " +
            "Leave out items that have neither a date nor a time. Answer [] if there is nothing.\n\n"
        private const val REMINDERS_PROMPT = "From the following voice recording transcript, extract the things to remember that have " +
            "a date or a time: appointments, meetings, deadlines, events, things to do by a certain moment. " +
            "You are told when the recording was made. Do not work out calendar dates yourself. Each item has \"what\" " +
            "(short description in the language of the transcript) and exactly ONE of these three, never more than one: " +
            "\"relative\" when \"this\" or \"next\" was said before a weekday, a month, a week or a year: " +
            "\"this friday\", \"next friday\", \"next March\", \"next week\", \"next month\", \"next year\", \"this week\" " +
            "(for \"in March\" use \"next March\"; for \"the 15th of next month\" also add \"day\": 15). " +
            "\"date\" for a date said with its day and month, written DD/MM/YYYY (the next time it happens after the recording). " +
            "\"days\" for anything else relative, the number of days between the day of the recording and the day meant: tomorrow is 1, in three days is 3. " +
            "Add \"time\" (HH:MM, 24 hour format) only when a time was said. Leave out every key you do not need, do not write null. " +
            "Answer with ONLY a JSON array, no other text. " +
            "Example for a recording made on Monday 02/03/2026 09:00: " +
            "[{\"what\": \"Dentist\", \"days\": 3, \"time\": \"15:00\"}, " +
            "{\"what\": \"Tax report\", \"date\": \"30/03/2026\"}, " +
            "{\"what\": \"Team lunch\", \"relative\": \"next friday\", \"time\": \"12:30\"}, " +
            "{\"what\": \"Holiday\", \"relative\": \"next July\"}]. " +
            "Leave out things that have neither a date nor a time. Answer [] if there is nothing.\n\n"
    }

    /** Calls [onStep] with how many of the [STEPS] passes are done. */
    suspend fun analyse(transcriptWithTimestamps: String, recordedAt: Long, smartDates: Boolean = true, onStep: (Int) -> Unit = {}): NoteAnalysis =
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
                if (transcript.length < REMINDERS_MIN_CHARS) RemindersResult(emptyList(), null)
                else if (smartDates) extractReminders(engine, transcript, recordedAt)
                else extractSimpleReminders(engine, transcript, recordedAt)
            } ?: RemindersResult(emptyList(), null)
            onStep(4)

            NoteAnalysis(brief, abstract, reminders.reminders, title, reminders.plainText)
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

    /**
     * Without the smart dates: one question per part of the transcript, the model reads the dates off the calendar of the
     * next two weeks and writes them as ISO dates. Whatever is not valid is dropped, there are no retries.
     */
    private suspend fun extractSimpleReminders(engine: com.google.ai.edge.litertlm.Engine, transcript: String, recordedAt: Long): RemindersResult {
        // Small models are bad at weekday arithmetic, so give them the next two weeks to look the dates up in
        val dayFormat = java.text.SimpleDateFormat("EEEE yyyy-MM-dd", Locale.ENGLISH)
        val calendar = (0 until 14).joinToString("\n") { offset ->
            val day = dayFormat.format(java.util.Date(recordedAt + offset * 24L * 60 * 60 * 1000))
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
            val question = SIMPLE_REMINDERS_PROMPT + "Calendar, use it to find the date of a weekday:\n" + calendar + "\n\nTranscript:\n" + part
            found += RemindersParser.parseSimple(engine.ask(Content.Text(question)))
        }
        val reminders = found
            .distinctBy { Triple(it.what.lowercase(), it.date, it.time) }
            .sortedWith(compareBy({ it.date ?: "9999" }, { it.time ?: "99:99" }))
        return RemindersResult(reminders, null)
    }

    /** Days from the recording to the end of its (Monday to Sunday) week. */
    private fun startOfWeekOffset(recordedAt: Long): Int {
        val day = java.util.Calendar.getInstance().apply { timeInMillis = recordedAt }.get(java.util.Calendar.DAY_OF_WEEK)
        return (day + 5) % 7 // Monday = 0 ... Sunday = 6
    }

    /** The reminders, or when the model kept answering in the wrong format, its answer as plain text. */
    private class RemindersResult(val reminders: List<Reminder>, val plainText: String?)

    /**
     * The model is told the date of the recording and answers with an absolute date or a number of days; the app
     * does the calendar arithmetic. An answer in the wrong format is sent back with the reason, [REMINDERS_TRIES] tries
     * per part of the transcript, then the last answer is kept as plain text.
     */
    private suspend fun extractReminders(engine: com.google.ai.edge.litertlm.Engine, transcript: String, recordedAt: Long): RemindersResult {
        val recorded = Instant.ofEpochMilli(recordedAt).atZone(ZoneId.systemDefault())
        val stamp = DateTimeFormatter.ofPattern("EEEE dd/MM/yyyy HH:mm", Locale.ENGLISH).format(recorded)
        val found = mutableListOf<Reminder>()
        val texts = mutableListOf<String>()
        for (part in split(transcript)) {
            val base = "${REMINDERS_PROMPT}The recording was made on: $stamp\n\nTranscript:\n$part"
            var prompt = base
            var answer = ""
            var parsed: RemindersParse = RemindersParse.Invalid("no answer")
            for (attempt in 1..REMINDERS_TRIES) {
                answer = engine.ask(Content.Text(prompt))
                parsed = RemindersParser.parse(answer, recorded.toLocalDate())
                if (parsed is RemindersParse.Valid) break
                val reason = (parsed as RemindersParse.Invalid).reason
                Log.w(TAG, "Reminders answer $attempt of $REMINDERS_TRIES rejected ($reason): $answer")
                prompt = "$base\n\nYour previous answer was not accepted because $reason. " +
                    "Answer again with ONLY the JSON array, in the exact format described above."
            }
            when (val result = parsed) {
                is RemindersParse.Valid -> found += result.reminders
                is RemindersParse.Invalid -> RemindersParser.plainText(answer)?.let { texts += it }
            }
        }
        val reminders = found
            .distinctBy { Triple(it.what.lowercase(), it.date, it.time) }
            .sortedWith(compareBy({ it.date ?: "9999" }, { it.time ?: "99:99" }))
        return RemindersResult(reminders, texts.joinToString("\n").ifBlank { null })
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
