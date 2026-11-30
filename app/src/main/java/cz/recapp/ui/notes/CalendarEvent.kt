package cz.recapp.ui.notes

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import cz.recapp.data.Reminder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Opens the calendar app with a new event filled in from the reminder, the user confirms it there.
 * Without a time it is an all-day event; without a date it is on the day of the recording.
 */
fun addToCalendar(context: Context, reminder: Reminder, recordedAt: Long) {
    val zone = ZoneId.systemDefault()
    val day = reminder.date?.let { LocalDate.parse(it) } ?: Instant.ofEpochMilli(recordedAt).atZone(zone).toLocalDate()
    val time = reminder.time?.let { LocalTime.parse(it) }
    val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, reminder.what)
    reminder.period?.let { intent.putExtra(CalendarContract.Events.DESCRIPTION, it.replaceFirstChar { c -> c.uppercase() }) }
    if (time == null) {
        val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() // all-day events are in UTC
        intent.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + DAY_MS)
    } else {
        val start = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
        intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + HOUR_MS)
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No calendar app found", Toast.LENGTH_SHORT).show()
    }
}

private const val HOUR_MS = 60 * 60 * 1000L
private const val DAY_MS = 24 * HOUR_MS
