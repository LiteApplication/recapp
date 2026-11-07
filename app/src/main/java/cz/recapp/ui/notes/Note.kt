package cz.recapp.ui.notes

//temporary note format, can be changed
data class Note(
    val id: Long, //id of the note
    val title: String?, //title, can be null before app processed recording
    val createdAt: Long, //when is it created
    val durationSeconds: Int, //how long is it
    val audioPath: String, //where the audio is stored
    val transcript: String?, //transcript, can be null before app processed recording
    val summary: String?, //summary
    //TODO: Not implemented yet - key points and unread are not generated / stored yet, only the mock notes have them
    val keyPoints: List<String> = emptyList(), //short bullet points of the note
    val unread: Boolean = false, //not opened yet
)