package cz.recapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.format.TextStyle
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

internal sealed interface RemindersParse {
    data class Valid(val reminders: List<Reminder>) : RemindersParse
    /** [reason] is told to the model for its next try. */
    data class Invalid(val reason: String) : RemindersParse
}

/**
 * Reads what the model answered for the reminders. The model never has to compute a calendar date: it gives either
 * the date it heard as DD/MM/YYYY ("date"), the number of days after the recording ("days"), or the words it heard
 * after "this" or "next" ("relative": "next friday", "next week", "next month", "next year"), and the app
 * works out the exact day from the date of the recording. Anything that does not follow the format is [RemindersParse.Invalid].
 */
internal object RemindersParser {
    private const val MAX_OFFSET_DAYS = 3650
    private val DATE_FORMAT = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT)
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("H:mm").withResolverStyle(ResolverStyle.STRICT)
    private val OUT_TIME = DateTimeFormatter.ofPattern("HH:mm")

    /** ISO date for a "DD/MM/YYYY" text, or null when it is not a real date. */
    fun parseDate(text: String): String? =
        runCatching { LocalDate.parse(text.trim(), DATE_FORMAT).toString() }.getOrNull()

    /** ISO date of the day [days] after [recordedOn]. */
    fun offsetDate(recordedOn: LocalDate, days: Int): String = recordedOn.plusDays(days.toLong()).toString()

    /** [date] is ISO; [period] is "this week", "next month"... when the words did not point at one day, null for a day. */
    data class RelativeDate(val date: String, val period: String?)

    /**
     * Date for "this friday", "next friday", "next week", "next month", "this year"..., counted from [recordedOn].
     * - this/next <weekday>: this is the first such day from the day of the recording on (the recording day itself
     *   counts), next is that day in the following week, a week being Monday to Sunday.
     * - this week / month / year: no day was meant, the date is the day of the recording and [RelativeDate.period] says it.
     * - next week / month / year: the date is the Monday / the 1st / 1 January that starts it, with the period set.
     * - this/next month with a [day]: that day of the month, it is a plain date then.
     * Null when the words are none of these.
     */
    fun resolveRelative(text: String, day: Int?, recordedOn: LocalDate): RelativeDate? {
        val words = text.trim().lowercase(Locale.ENGLISH).split(Regex("\\s+"))
        if (words.size != 2) return null
        val (which, unit) = words
        val next = when (which) { "this" -> false; "next" -> true; else -> return null }
        val period = "$which $unit"
        val weekday = DayOfWeek.entries.firstOrNull { it.name.equals(unit, ignoreCase = true) }
        val month = Month.entries.firstOrNull { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).equals(unit, ignoreCase = true) }
        if (month != null) {
            // this: the month that is current or the next time it comes; next: the next time it comes after the current month
            val year = if (month > recordedOn.month || (!next && month == recordedOn.month)) recordedOn.year else recordedOn.year + 1
            val first = if (year == recordedOn.year && month == recordedOn.month) recordedOn else LocalDate.of(year, month, 1)
            val name = "$which ${month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"
            return if (day != null) RelativeDate(first.withDayOfMonth(day.coerceIn(1, first.lengthOfMonth())).toString(), null)
            else RelativeDate(first.toString(), name)
        }
        if (weekday != null) {
            val date = if (next) recordedOn.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(weekday.ordinal.toLong())
            else recordedOn.with(TemporalAdjusters.nextOrSame(weekday))
            return RelativeDate(date.toString(), null)
        }
        return when (unit) {
            "week" -> RelativeDate((if (next) recordedOn.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) else recordedOn).toString(), period)
            "month" -> {
                val first = if (next) recordedOn.plusMonths(1).withDayOfMonth(1) else recordedOn
                if (day != null) RelativeDate(first.withDayOfMonth(day.coerceIn(1, first.lengthOfMonth())).toString(), null)
                else RelativeDate(first.toString(), period)
            }
            "year" -> RelativeDate((if (next) LocalDate.of(recordedOn.year + 1, 1, 1) else recordedOn).toString(), period)
            else -> null
        }
    }

    /**
     * The answer as lines a person can read, for when it could not be used: "Next January · Trip to Rishikesh"
     * for the items of a JSON array, otherwise the answer itself without code fences.
     */
    fun plainText(answer: String): String? {
        val cleaned = answer.lines().filterNot { it.trim().startsWith("```") }.joinToString("\n").trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        val lines = if (start < 0 || end < start) null else try {
            val array = JSONArray(cleaned.substring(start, end + 1))
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val what = o.text("what") ?: return@mapNotNull null
                val whenText = listOfNotNull(
                    o.text("relative"), o.text("date"), o.text("days")?.let { "in $it days" }, o.text("time"),
                ).joinToString(", ")
                if (whenText.isEmpty()) what else "$whenText · $what"
            }.takeIf { it.isNotEmpty() }
        } catch (e: Exception) { null }
        return (lines?.joinToString("\n") ?: cleaned).ifBlank { null }
    }

    /** The plain format (ISO "date", "time", no checks of the answer as a whole): keeps the valid items of the first JSON array. */
    fun parseSimple(answer: String): List<Reminder> {
        val start = answer.indexOf('[')
        val end = answer.lastIndexOf(']')
        if (start < 0 || end < start) return emptyList()
        val array = try { JSONArray(answer.substring(start, end + 1)) } catch (e: Exception) { return emptyList() }
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val what = o.text("what") ?: return@mapNotNull null
            val date = o.text("date")?.let { d -> runCatching { LocalDate.parse(d).toString() }.getOrNull() }
            val time = o.text("time")?.let { parseTime(it) }
            if (date == null && time == null) null else Reminder(what, date, time)
        }
    }

    fun parseTime(text: String): String? =
        runCatching { LocalTime.parse(text.trim(), TIME_FORMAT).format(OUT_TIME) }.getOrNull()

    fun parse(answer: String, recordedOn: LocalDate): RemindersParse {
        val start = answer.indexOf('[')
        val end = answer.lastIndexOf(']')
        if (start < 0 || end < start) return RemindersParse.Invalid("there is no JSON array in it")
        val array = try { JSONArray(answer.substring(start, end + 1)) } catch (e: Exception) {
            return RemindersParse.Invalid("it is not valid JSON")
        }
        val found = mutableListOf<Reminder>()
        for (i in 0 until array.length()) {
            val n = i + 1
            val o = array.optJSONObject(i) ?: return RemindersParse.Invalid("item $n is not a JSON object")
            val what = o.text("what") ?: return RemindersParse.Invalid("item $n has no \"what\"")
            val dateText = o.text("date")
            val daysText = o.text("days")
            val timeText = o.text("time")
            val relativeText = o.text("relative")
            if (listOfNotNull(dateText, daysText, relativeText).size > 1) {
                return RemindersParse.Invalid("item $n has more than one of \"date\", \"days\" and \"relative\", give only one")
            }
            var period: String? = null
            val date = when {
                relativeText != null -> {
                    val dayOfMonth = o.text("day")?.let { d ->
                        d.toIntOrNull()?.takeIf { it in 1..31 } ?: return RemindersParse.Invalid("item $n: \"day\" must be a number from 1 to 31, not \"$d\"")
                    }
                    val relative = resolveRelative(relativeText, dayOfMonth, recordedOn)
                        ?: return RemindersParse.Invalid("item $n: \"$relativeText\" is not one of: this or next + a weekday, a month name, week, month or year")
                    period = relative.period
                    relative.date
                }
                dateText != null -> parseDate(dateText)
                    ?: return RemindersParse.Invalid("item $n: \"$dateText\" is not a date in the format DD/MM/YYYY")
                daysText != null -> {
                    val days = daysText.toIntOrNull()?.takeIf { it in -MAX_OFFSET_DAYS..MAX_OFFSET_DAYS }
                        ?: return RemindersParse.Invalid("item $n: \"days\" must be a whole number, not \"$daysText\"")
                    offsetDate(recordedOn, days)
                }
                else -> null
            }
            val time = timeText?.let {
                parseTime(it) ?: return RemindersParse.Invalid("item $n: \"$it\" is not a time in the format HH:MM")
            }
            if (date != null || time != null) found += Reminder(what, date, time, period) // nothing to place in time: left out
        }
        return RemindersParse.Valid(found)
    }

    /** The text of a field, null when it is missing, null, or empty. */
    private fun JSONObject.text(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)?.toString()?.trim().orEmpty()
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }
}
