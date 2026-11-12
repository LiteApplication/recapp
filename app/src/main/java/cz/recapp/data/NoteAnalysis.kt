package cz.recapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Something to remember from a note. [date] is ISO (yyyy-MM-dd), [time] is 24 h (HH:mm), at least one is set. */
data class Reminder(val what: String, val date: String?, val time: String?) {
    /** "Sat 14 Nov, 10:00 · Signing at the notary" */
    fun label(): String {
        val day = date?.let { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())) }
        val whenText = listOfNotNull(day, time).joinToString(", ")
        return if (whenText.isEmpty()) what else "$whenText · $what"
    }
}

/** What the model made from a transcript. Each part is null/empty when its pass was skipped or failed. */
data class NoteAnalysis(
    val brief: String?, // one sentence, for the notes list
    val abstract: String?, // a few paragraphs, only for longer recordings
    val reminders: List<Reminder>,
    val title: String? = null, // a few words, the name of the note
) {
    fun toJson(): String = JSONObject().apply {
        put("brief", brief ?: JSONObject.NULL)
        put("abstract", abstract ?: JSONObject.NULL)
        put("title", title ?: JSONObject.NULL)
        put("reminders", JSONArray(reminders.map {
            JSONObject().put("what", it.what).put("date", it.date ?: JSONObject.NULL).put("time", it.time ?: JSONObject.NULL)
        }))
    }.toString()

    companion object {
        fun fromJson(json: String): NoteAnalysis {
            val o = JSONObject(json)
            val reminders = o.optJSONArray("reminders") ?: JSONArray()
            return NoteAnalysis(
                brief = if (o.isNull("brief")) null else o.getString("brief"),
                abstract = if (o.isNull("abstract")) null else o.getString("abstract"),
                title = if (o.isNull("title")) null else o.optString("title").ifBlank { null },
                reminders = (0 until reminders.length()).map {
                    val r = reminders.getJSONObject(it)
                    Reminder(r.getString("what"), if (r.isNull("date")) null else r.getString("date"), if (r.isNull("time")) null else r.getString("time"))
                },
            )
        }
    }
}
