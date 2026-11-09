package cz.recapp.ui.notes

import cz.recapp.data.Reminder

//temporary note format, can be changed
data class Note(
    val id: Long, //id of the note
    val title: String?, //title, can be null before app processed recording
    val createdAt: Long, //when is it created
    val durationSeconds: Int, //how long is it
    val audioPath: String, //where the audio is stored
    val transcript: String?, //transcript, can be null before app processed recording
    val summary: String?, //abstract, a few paragraphs for longer recordings (shown in the opened note)
    //TODO: Not implemented yet - key points and unread are not generated / stored yet, only the mock notes have them
    val keyPoints: List<String> = emptyList(), //short bullet points of the note
    val unread: Boolean = false, //not opened yet
    val brief: String? = null, //one sentence, the only text shown in the notes list
    val reminders: List<Reminder> = emptyList(), //things to remember with their date and time
)

/** The things to remember as lines: the extracted ones, or the key points of the demo notes. */
fun Note.reminderLines(): List<String> =
    if (reminders.isNotEmpty()) reminders.map { it.label() } else keyPoints
